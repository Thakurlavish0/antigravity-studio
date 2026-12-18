package com.antigravity.studio.runtime

import android.content.Context
import android.system.Os
import java.net.URI
import androidx.core.content.ContextCompat
import com.antigravity.studio.R
import com.antigravity.studio.model.AgentKind
import com.antigravity.studio.model.ChangeItem
import com.antigravity.studio.model.ChatMessage
import com.antigravity.studio.model.ProjectKind
import com.antigravity.studio.model.ProviderKind
import com.antigravity.studio.model.ProviderProfile
import com.antigravity.studio.model.RiskLevel
import com.antigravity.studio.model.RuntimeEvent
import com.antigravity.studio.model.ToolRequest
import com.antigravity.studio.ui.AppStrings
import java.io.File
import java.io.RandomAccessFile
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

internal data class LarpCodeReleaseAsset(
    val version: String,
    val url: String,
    val sha256: String,
)

/**
 * Parses `Tazmyan/LarpCode`'s `cli.json` release manifest to resolve the verified
 * Linux ARM64 binary URL and SHA-256 digest.
 */
internal object LarpCodeManifestParser {
    private val VERSION_PATTERN = Regex("[0-9]+\\.[0-9]+\\.[0-9]+(?:[-+][0-9A-Za-z.-]+)?")
    private val SHA256_PATTERN = Regex("[0-9a-fA-F]{64}")
    private val SAFE_ASSET_NAME = Regex("[A-Za-z0-9._-]+")
    private val ALLOWED_RELEASE_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
    )

    fun parseLinuxArm64(manifestJson: String): LarpCodeReleaseAsset {
        val root = JSONObject(manifestJson)
        val version = root.optString("version").trim().removePrefix("v")
        require(version.matches(VERSION_PATTERN) && !version.contains("..")) {
            "Unexpected LarpCode release version: '$version'"
        }

        val platforms = root.optJSONObject("assets") ?: root.optJSONObject("platforms") ?: root.optJSONObject("targets") ?: root
        val arm64 = platforms.optJSONObject("linux-arm64")
            ?: platforms.optJSONObject("linux_arm64")
            ?: platforms.optJSONObject("aarch64-linux")
            ?: error("LarpCode cli.json does not include a linux-arm64 target")

        val rawUrl = arm64.optString("url").trim()
        val url = if (rawUrl.isNotBlank()) {
            validateReleaseUrl(rawUrl)
        } else {
            val file = arm64.optString("file").ifBlank { arm64.optString("asset").ifBlank { "larpcode-linux-arm64" } }.trim()
            require(file.matches(SAFE_ASSET_NAME) && !file.contains("..")) {
                "Unsafe LarpCode release asset name: '$file'"
            }
            "https://github.com/Tazmyan/LarpCode/releases/download/v$version/$file"
        }
        val sha256 = arm64.optString("sha256").ifBlank { arm64.optString("checksum") }.trim().lowercase()
        require(sha256.matches(SHA256_PATTERN)) { "LarpCode cli.json linux-arm64 sha256 is invalid" }
        return LarpCodeReleaseAsset(version = version, url = url, sha256 = sha256)
    }

    private fun validateReleaseUrl(url: String): String {
        val uri = runCatching { URI(url) }.getOrNull()
            ?: throw IllegalArgumentException("Invalid LarpCode release URL")
        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.lowercase()
        val path = uri.rawPath.orEmpty()
        require(scheme == "https") { "LarpCode release URL must use HTTPS" }
        require(host in ALLOWED_RELEASE_HOSTS) { "Untrusted LarpCode release host: '$host'" }
        if (host == "github.com") {
            require(path.startsWith("/Tazmyan/LarpCode/releases/")) {
                "Unexpected GitHub release path for LarpCode: '$path'"
            }
        }
        require(!path.contains("..")) { "LarpCode release URL path must not contain traversal segments" }
        return url
    }
}

/**
 * Builds isolated environment variables for `larpcode acp` inside PRoot so it keeps
 * a single shared `opencode.db` and receives the user's selected provider credentials.
 */
/**
 * Parses `larpcode models` and `larpcode auth list --format json` outputs so the Android UI
 * can show OpenCode's native model catalog and connected providers directly.
 */
/**
 * Persistent LarpCode switches stored directly in PRoot's `/root/.local/share/opencode/`
 * (`larpcode-settings.json` and `larpcode-abliterated.json`) so changes take effect immediately.
 */
data class LarpCodeSettingsState(
    val autoRotate: Boolean = true,
    val freeFallback: Boolean = true,
    val forceTor: Boolean = false,
    val egress: String = "warp",
    val autoJbEnabled: Boolean = false,
    val autoJbProfile: String = "auto",
)

internal object LarpCodeSettingsStore {
    private val VALID_EGRESS = setOf("warp", "tor")
    private val VALID_JB_PROFILES = setOf("auto", "universal", "bigpickle", "deepseek")

    fun readFrom(opencodeDataDir: File): LarpCodeSettingsState {
        val settingsObj = readJsonObject(File(opencodeDataDir, "larpcode-settings.json"))
        val abliteratedObj = readJsonObject(File(opencodeDataDir, "larpcode-abliterated.json"))
        val rawEgress = settingsObj.optString("egress", "warp").trim().lowercase()
        val rawProfile = abliteratedObj.optString("profile", "auto").trim().lowercase()
        return LarpCodeSettingsState(
            autoRotate = if (settingsObj.has("autoRotate")) settingsObj.optBoolean("autoRotate", true) else true,
            freeFallback = if (settingsObj.has("freeFallback")) settingsObj.optBoolean("freeFallback", true) else true,
            forceTor = if (settingsObj.has("forceTor")) settingsObj.optBoolean("forceTor", false) else false,
            egress = if (rawEgress in VALID_EGRESS) rawEgress else "warp",
            autoJbEnabled = abliteratedObj.optBoolean("enabled", false),
            autoJbProfile = if (rawProfile in VALID_JB_PROFILES) rawProfile else "auto",
        )
    }

    fun writeTo(opencodeDataDir: File, state: LarpCodeSettingsState): LarpCodeSettingsState {
        val normalized = state.copy(
            egress = if (state.egress in VALID_EGRESS) state.egress else "warp",
            autoJbProfile = if (state.autoJbProfile in VALID_JB_PROFILES) state.autoJbProfile else "auto",
        )
        opencodeDataDir.mkdirs()

        val settingsFile = File(opencodeDataDir, "larpcode-settings.json")
        val settingsObj = readJsonObject(settingsFile)
        settingsObj.put("autoRotate", normalized.autoRotate)
        settingsObj.put("freeFallback", normalized.freeFallback)
        settingsObj.put("forceTor", normalized.forceTor)
        settingsObj.put("egress", normalized.egress)
        writeJsonAtomic(settingsFile, settingsObj)

        val abliteratedFile = File(opencodeDataDir, "larpcode-abliterated.json")
        val abliteratedObj = readJsonObject(abliteratedFile)
        abliteratedObj.put("enabled", normalized.autoJbEnabled)
        abliteratedObj.put("profile", normalized.autoJbProfile)
        writeJsonAtomic(abliteratedFile, abliteratedObj)

        return normalized
    }

    private fun readJsonObject(file: File): JSONObject {
        if (!file.isFile) return JSONObject()
        return runCatching { JSONObject(file.readText()) }.getOrDefault(JSONObject())
    }

    private fun writeJsonAtomic(target: File, json: JSONObject) {
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(json.toString(2))
        runCatching { Os.chmod(tmp.absolutePath, 0b110000000) }
        if (!tmp.renameTo(target)) {
            target.writeText(json.toString(2))
            tmp.delete()
        }
        runCatching { Os.chmod(target.absolutePath, 0b110000000) }
    }
}

internal object LarpCodeModelParser {
    private val ANSI_ESCAPE = Regex("\u001B\\[[0-9;?]*[ -/]*[@-~]")
    private val MODEL_LINE = Regex("^[A-Za-z0-9._-]+/[A-Za-z0-9._:@/-]+$")

    fun parseModelsOutput(lines: Sequence<String>): List<String> = lines
        .map { ANSI_ESCAPE.replace(it, "").trim() }
        .filter { it.isNotEmpty() && MODEL_LINE.matches(it) }
        .distinct()
        .toList()

    fun parseConnectedProviders(rawOutput: String): List<String> {
        val cleaned = ANSI_ESCAPE.replace(rawOutput, "").trim()
        val start = cleaned.indexOf('[')
        val end = cleaned.lastIndexOf(']')
        if (start < 0 || end <= start) return emptyList()
        val array = runCatching { JSONArray(cleaned.substring(start, end + 1)) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val name = obj.optString("name").ifBlank { obj.optString("id") }.trim()
                if (name.isNotEmpty() && name !in this) add(name)
            }
        }
    }
}

internal object LarpCodeEnvironmentBuilder {
    fun baseEnv(): LinkedHashMap<String, String> = linkedMapOf(
        "OPENCODE_CLIENT" to "acp",
        "OPENCODE_DISABLE_CHANNEL_DB" to "1",
        "OPENCODE_CONFIG_DIR" to "/root/.config/opencode",
        "XDG_CONFIG_HOME" to "/root/.config",
        "XDG_DATA_HOME" to "/root/.local/share",
        "XDG_CACHE_HOME" to "/root/.cache",
    )

    fun build(profile: ProviderProfile, secret: String): Map<String, String> {
        val env = baseEnv()
        if (secret.isNotBlank()) {
            when (profile.kind) {
                ProviderKind.ANTHROPIC -> env["ANTHROPIC_API_KEY"] = secret
                ProviderKind.LLM_ROUTER -> env["OPENROUTER_API_KEY"] = secret
                ProviderKind.DEEPSEEK -> env["DEEPSEEK_API_KEY"] = secret
                ProviderKind.KIMI -> env["MOONSHOT_API_KEY"] = secret
                ProviderKind.NVIDIA_NIM -> env["NVIDIA_API_KEY"] = secret
                ProviderKind.OPENCODE_ZEN, ProviderKind.OPENCODE_GO -> env["OPENCODE_API_KEY"] = secret
                ProviderKind.CUSTOM -> {
                    if (profile.dshApi == "anthropic-messages") {
                        env["ANTHROPIC_API_KEY"] = secret
                    } else {
                        env["OPENAI_API_KEY"] = secret
                    }
                }
                else -> Unit
            }
        }
        val baseUrl = profile.resolvedBaseUrl.trim()
        if (baseUrl.isNotBlank() && profile.kind == ProviderKind.CUSTOM) {
            val lower = baseUrl.lowercase()
            require(lower.startsWith("https://") || com.antigravity.studio.network.LocalNetwork.isPlainHttpAllowed(baseUrl)) {
                "Custom provider URL must use HTTPS unless targeting a local/private network address"
            }
            if (profile.dshApi == "anthropic-messages") {
                env["ANTHROPIC_BASE_URL"] = baseUrl
            } else {
                env["OPENAI_BASE_URL"] = baseUrl
            }
        }
        return env
    }
}

/**
 * [RuntimeBridge] driving `larpcode acp` (LarpCode / OpenCode fork) over NDJSON JSON-RPC
 * inside Antigravity Studio's PRoot Linux runtime, supporting streaming responses, tool events,
 * session resume, and interactive tool permission approvals.
 */
class LarpCodeRuntimeBridge(
    private val context: Context,
    private val secretFor: (ProviderProfile) -> String?,
    private val selectedModel: () -> String = { "" },
    private val conversationId: (String) -> String?,
    private val saveConversationId: (String, String) -> Unit,
) : RuntimeBridge {
    private val installer = RuntimeInstaller(context)
    private val checkpoints = WorkspaceCheckpoints(context.filesDir, context)
    private val eventBus = MutableSharedFlow<RuntimeEvent>(extraBufferCapacity = 64)
    override val events: Flow<RuntimeEvent> = eventBus
    private val finishedSessions = ConcurrentHashMap.newKeySet<String>()
    private val pendingApprovals = ConcurrentHashMap<String, PendingPermission>()
    private val rpcIdCounter = AtomicInteger(1)
    private val writeLock = Any()

    @Volatile private var activeProcess: Process? = null
    @Volatile private var activeSessionId: String? = null
    @Volatile private var activeAcpSessionId: String? = null
    @Volatile private var userStopRequested: Boolean = false

    private data class PendingPermission(
        val rpcId: Any,
        val allowOptionId: String?,
        val rejectOptionId: String?,
        val process: Process,
    )

    fun configureProjectRoot(projectId: String, rootPath: String) = checkpoints.configureProjectRoot(projectId, rootPath)

    suspend fun readSettings(): LarpCodeSettingsState = withContext(Dispatchers.IO) {
        val installed = runCatching { installer.installedRuntime() }.getOrNull() ?: return@withContext LarpCodeSettingsState()
        LarpCodeSettingsStore.readFrom(File(installed.rootfs, "root/.local/share/opencode"))
    }

    suspend fun saveSettings(state: LarpCodeSettingsState): LarpCodeSettingsState = withContext(Dispatchers.IO) {
        val installed = installer.installedRuntime()
        LarpCodeSettingsStore.writeTo(File(installed.rootfs, "root/.local/share/opencode"), state)
    }

    /** Queries `larpcode models` inside PRoot to list all available OpenCode/LarpCode models. */
    suspend fun listModels(): List<String> = withContext(Dispatchers.IO) {
        val installed = installer.installedRuntime()
        check(installer.isAgentInstalled(AgentKind.LARPCODE)) {
            "LarpCode (OpenCode) is not installed."
        }
        val workspace = File(context.filesDir, "workspaces/larpcode-models").apply { mkdirs() }
        val outputFile = File(context.cacheDir, "larpcode-models-${System.nanoTime()}.log").apply {
            createNewFile()
            runCatching { Os.chmod(absolutePath, 0b110000000) }
        }
        val process = installer.process(
            proot = installed.proot,
            rootfs = installed.rootfs,
            workspace = workspace,
            environment = LarpCodeEnvironmentBuilder.baseEnv(),
            guestCommand = listOf(RuntimeInstaller.LARPCODE_GUEST_PATH, "--standalone", "models"),
            guestWorkspacePath = "/workspace/larpcode-models",
            emulateHardLinks = false,
            outputFile = outputFile,
        )
        try {
            val finished = withTimeoutOrNull(60_000L) {
                while (process.isAlive) delay(60)
                true
            } ?: false
            check(finished) { "Timed out loading LarpCode models." }
            val exitCode = process.waitFor()
            val output = outputFile.readTailText(256 * 1024)
            val parsed = LarpCodeModelParser.parseModelsOutput(output.lineSequence())
            check(exitCode == 0 || parsed.isNotEmpty()) {
                output.trim().takeLast(240).ifBlank { "Failed to load LarpCode models (exit $exitCode)." }
            }
            parsed
        } finally {
            if (process.isAlive) process.destroyForcibly()
            runCatching { outputFile.delete() }
        }
    }

    /** Queries `larpcode auth list --format json` inside PRoot to inspect connected providers. */
    suspend fun listConnectedProviders(): List<String> = withContext(Dispatchers.IO) {
        if (!installer.isAgentInstalled(AgentKind.LARPCODE)) return@withContext emptyList()
        val installed = runCatching { installer.installedRuntime() }.getOrNull() ?: return@withContext emptyList()
        val workspace = File(context.filesDir, "workspaces/larpcode-models").apply { mkdirs() }
        val outputFile = File(context.cacheDir, "larpcode-auth-${System.nanoTime()}.log").apply {
            createNewFile()
            runCatching { Os.chmod(absolutePath, 0b110000000) }
        }
        val process = installer.process(
            proot = installed.proot,
            rootfs = installed.rootfs,
            workspace = workspace,
            environment = LarpCodeEnvironmentBuilder.baseEnv(),
            guestCommand = listOf(RuntimeInstaller.LARPCODE_GUEST_PATH, "--standalone", "auth", "list", "--format", "json"),
            guestWorkspacePath = "/workspace/larpcode-models",
            emulateHardLinks = false,
            outputFile = outputFile,
        )
        try {
            val finished = withTimeoutOrNull(30_000L) {
                while (process.isAlive) delay(60)
                true
            } ?: false
            if (!finished) return@withContext emptyList()
            process.waitFor()
            val output = outputFile.readTailText(64 * 1024)
            LarpCodeModelParser.parseConnectedProviders(output)
        } finally {
            if (process.isAlive) process.destroyForcibly()
            runCatching { outputFile.delete() }
        }
    }

    override suspend fun startSession(
        projectId: String,
        projectSlug: String,
        projectKind: ProjectKind,
        prompt: String,
        conversationHistory: List<ChatMessage>,
        provider: ProviderProfile,
        selectedSkill: String?,
    ): String = withContext(Dispatchers.IO + NonCancellable) {
        val sessionId = UUID.randomUUID().toString()
        finishedSessions.remove(sessionId)
        activeSessionId = sessionId
        activeAcpSessionId = null
        userStopRequested = false
        eventBus.emit(RuntimeEvent.SessionStarted(sessionId))
        pushForegroundProgress(R.string.rt_bridge_starting, "LarpCode")

        var skillSession: AgentSkillSession? = null
        runCatching {
            RuntimeTaskController.stopAction = {
                userStopRequested = true
                val running = activeProcess
                val acpId = activeAcpSessionId
                if (running != null) {
                    Thread {
                        if (acpId != null) {
                            runCatching {
                                writeJsonLine(running, AcpJsonRpcCodec.sessionCancelNotification(acpId))
                            }
                        }
                        running.destroy()
                        Thread.sleep(500)
                        if (running.isAlive) running.destroyForcibly()
                    }.start()
                }
            }
            startForegroundRuntime(projectSlug)
            val installed = installer.installedRuntime()
            check(installer.isAgentInstalled(AgentKind.LARPCODE)) {
                "LarpCode (OpenCode) is not installed. Open Settings → Coding agent to install it."
            }
            val workspace = checkpoints.ensureWorkspace(projectId)
            checkpoints.createCheckpoint(projectId, workspace)
            val before = checkpoints.snapshot(workspace)
            val safeSlug = projectSlug.replace(Regex("[^A-Za-z0-9._-]"), "_").trim('.')
                .ifBlank { "project" }
            val guestWorkspace = "/workspace/$safeSlug"
            skillSession = AgentSkillSession.prepare(
                context = context,
                runtime = installed,
                kind = AgentKind.LARPCODE,
                projectId = projectId,
                workspace = workspace,
                guestWorkspace = guestWorkspace,
                selected = selectedSkill,
            )

            val secret = secretFor(provider).orEmpty().ifBlank { localServerPlaceholderKey(provider) }
            val env = LarpCodeEnvironmentBuilder.build(provider, secret)
            val outputFile = File(context.cacheDir, "larpcode-acp-${System.nanoTime()}.log").apply {
                createNewFile()
                runCatching { Os.chmod(absolutePath, 0b110000000) }
            }
            val process = installer.process(
                proot = installed.proot,
                rootfs = installed.rootfs,
                workspace = workspace,
                environment = env,
                guestCommand = listOf(RuntimeInstaller.LARPCODE_GUEST_PATH, "acp"),
                guestWorkspacePath = guestWorkspace,
                emulateHardLinks = false,
                extraBinds = skillSession?.binds.orEmpty(),
                outputFile = outputFile,
            )
            activeProcess = process

            try {
                // 1. Initialize ACP session
                val initId = rpcIdCounter.getAndIncrement()
                writeJsonLine(process, AcpJsonRpcCodec.initializeRequest(initId))

                val savedConversation = conversationId(projectId)
                val desiredModel = selectedModel().trim()
                var createOrLoadId: Int? = null
                var setModelId: Int? = null
                var pendingModelSessionId: String? = null
                var promptId: Int? = null
                var acpSessionId: String? = null
                var triedLoad = false
                var thinkingBlockId = 0L
                val thinkingBuffer = StringBuilder()
                var offset = 0L
                val pending = StringBuilder()
                var completed = false

                fun sendPrompt(targetAcpSessionId: String) {
                    acpSessionId = targetAcpSessionId
                    activeAcpSessionId = targetAcpSessionId
                    saveConversationId(projectId, targetAcpSessionId)
                    val id = rpcIdCounter.getAndIncrement()
                    promptId = id
                    writeJsonLine(process, AcpJsonRpcCodec.sessionPromptRequest(id, targetAcpSessionId, prompt))
                }

                suspend fun handleLine(line: String) {
                    val message = AcpJsonRpcCodec.parseLine(line) ?: return
                    when (message) {
                        is AcpIncomingMessage.Response -> {
                            when (message.id) {
                                initId.toString() -> {
                                    if (message.errorMessage != null) error("LarpCode ACP init failed: ${message.errorMessage}")
                                    val nextId = rpcIdCounter.getAndIncrement()
                                    createOrLoadId = nextId
                                    if (!savedConversation.isNullOrBlank()) {
                                        triedLoad = true
                                        writeJsonLine(process, AcpJsonRpcCodec.sessionLoadRequest(nextId, savedConversation, guestWorkspace))
                                    } else {
                                        writeJsonLine(process, AcpJsonRpcCodec.sessionNewRequest(nextId, guestWorkspace))
                                    }
                                }
                                createOrLoadId?.toString() -> {
                                    if (message.errorMessage != null) {
                                        if (triedLoad) {
                                            triedLoad = false
                                            val fallbackId = rpcIdCounter.getAndIncrement()
                                            createOrLoadId = fallbackId
                                            writeJsonLine(process, AcpJsonRpcCodec.sessionNewRequest(fallbackId, guestWorkspace))
                                        } else {
                                            error("LarpCode session start failed: ${message.errorMessage}")
                                        }
                                    } else {
                                        val resolvedId = message.result?.optString("sessionId")?.takeIf(String::isNotBlank)
                                            ?: savedConversation
                                            ?: error("LarpCode ACP did not return a sessionId")
                                        if (desiredModel.contains('/')) {
                                            val modelReqId = rpcIdCounter.getAndIncrement()
                                            setModelId = modelReqId
                                            pendingModelSessionId = resolvedId
                                            writeJsonLine(
                                                process,
                                                AcpJsonRpcCodec.sessionSetConfigOptionRequest(
                                                    id = modelReqId,
                                                    sessionId = resolvedId,
                                                    configId = "model",
                                                    value = desiredModel,
                                                ),
                                            )
                                        } else {
                                            sendPrompt(resolvedId)
                                        }
                                    }
                                }
                                setModelId?.toString() -> {
                                    val targetId = pendingModelSessionId ?: savedConversation
                                        ?: error("LarpCode ACP session id missing after model selection")
                                    pendingModelSessionId = null
                                    setModelId = null
                                    sendPrompt(targetId)
                                }
                                promptId?.toString() -> {
                                    if (thinkingBuffer.isNotEmpty()) {
                                        eventBus.emit(
                                            RuntimeEvent.ReasoningSummary(
                                                sessionId = sessionId,
                                                summary = thinkingBuffer.toString(),
                                                blockId = thinkingBlockId,
                                                isFinal = true,
                                            ),
                                        )
                                        thinkingBuffer.clear()
                                    }
                                    if (message.errorMessage != null) {
                                        error(message.errorMessage)
                                    }
                                    completed = true
                                }
                            }
                        }
                        is AcpIncomingMessage.TextChunk -> {
                            eventBus.emit(RuntimeEvent.AssistantDelta(sessionId, message.text))
                        }
                        is AcpIncomingMessage.ThoughtChunk -> {
                            val startsNew = thinkingBuffer.isEmpty()
                            if (startsNew) thinkingBlockId++
                            thinkingBuffer.append(message.text)
                            eventBus.emit(
                                RuntimeEvent.ReasoningSummary(
                                    sessionId = sessionId,
                                    summary = thinkingBuffer.toString(),
                                    blockId = thinkingBlockId,
                                    startsNewBlock = startsNew,
                                    isFinal = false,
                                ),
                            )
                        }
                        is AcpIncomingMessage.ToolStarted -> {
                            eventBus.emit(RuntimeEvent.ToolStarted(sessionId, message.title, message.detail))
                        }
                        is AcpIncomingMessage.ToolCompleted -> {
                            eventBus.emit(RuntimeEvent.ToolCompleted(sessionId, message.title, message.summary))
                        }
                        is AcpIncomingMessage.PermissionRequest -> {
                            val approvalId = UUID.randomUUID().toString()
                            pendingApprovals[approvalId] = PendingPermission(
                                rpcId = message.rpcId,
                                allowOptionId = message.allowOptionId,
                                rejectOptionId = message.rejectOptionId,
                                process = process,
                            )
                            val risk = if (message.commandPreview != null) RiskLevel.HIGH else RiskLevel.REVIEW
                            eventBus.emit(
                                RuntimeEvent.ToolRequested(
                                    sessionId,
                                    ToolRequest(
                                        approvalId = approvalId,
                                        sessionId = sessionId,
                                        toolName = message.toolName,
                                        explanation = message.explanation,
                                        affectedPaths = message.affectedPaths,
                                        commandPreview = message.commandPreview,
                                        risk = risk,
                                    ),
                                ),
                            )
                        }
                    }
                }

                while (!completed && (process.isAlive || outputFile.length() > offset)) {
                    val available = outputFile.length() - offset
                    if (available <= 0) {
                        delay(80)
                        continue
                    }
                    val bytes = ByteArray(minOf(available, 16L * 1024).toInt())
                    val count = RandomAccessFile(outputFile, "r").use { file ->
                        file.seek(offset)
                        file.read(bytes)
                    }
                    if (count <= 0) continue
                    offset += count
                    pending.append(bytes.decodeToString(0, count))
                    if (pending.length > MAX_PENDING_LINE_BYTES) {
                        val drop = pending.length - MAX_PENDING_LINE_BYTES
                        pending.delete(0, drop)
                    }
                    var newline = pending.indexOf("\n")
                    while (newline >= 0) {
                        val line = pending.substring(0, newline).trimEnd('\r')
                        pending.delete(0, newline + 1)
                        handleLine(line)
                        if (completed) break
                        newline = pending.indexOf("\n")
                    }
                }
                pending.toString().trim().takeIf(String::isNotEmpty)?.let { if (!completed) handleLine(it) }

                if (userStopRequested) {
                    emitFailure(sessionId, "Stopped by user")
                } else {
                    check(completed) {
                        pending.toString().takeLast(500).ifBlank { "LarpCode ACP exited before finishing the turn" }
                    }
                    val paths = checkpoints.changedFiles(workspace, before)
                    checkpoints.saveChangedPaths(projectId, paths)
                    if (paths.isNotEmpty()) {
                        eventBus.emit(RuntimeEvent.FilesChanged(sessionId, checkpoints.buildChangeDetails(projectId, workspace, paths)))
                    }
                    if (finishedSessions.add(sessionId)) {
                        eventBus.emit(RuntimeEvent.SessionCompleted(sessionId))
                    }
                }
            } finally {
                pendingApprovals.clear()
                runCatching { process.outputStream.close() }
                runCatching { process.destroy() }
                runCatching { if (process.isAlive) process.destroyForcibly() }
                runCatching { outputFile.delete() }
                activeProcess = null
                activeAcpSessionId = null
                skillSession?.close()
                stopForegroundRuntime()
            }
        }.onFailure { failure ->
            skillSession?.close()
            stopForegroundRuntime()
            val secretToRedact = secretFor(provider).orEmpty()
            val rawMsg = failure.message ?: "LarpCode failed unexpectedly"
            val safeMsg = if (secretToRedact.length >= 6) rawMsg.replace(secretToRedact, "[REDACTED]") else rawMsg
            emitFailure(sessionId, safeMsg)
        }
        sessionId
    }

    override suspend fun respondToApproval(request: ToolRequest, approved: Boolean) = withContext(Dispatchers.IO) {
        val pending = pendingApprovals.remove(request.approvalId) ?: return@withContext
        val payload = AcpJsonRpcCodec.permissionResponse(
            rpcId = pending.rpcId,
            approved = approved,
            allowOptionId = pending.allowOptionId,
            rejectOptionId = pending.rejectOptionId,
        )
        runCatching { writeJsonLine(pending.process, payload) }
        if (approved) {
            eventBus.emit(RuntimeEvent.ToolApproved(request.sessionId, request.approvalId))
        } else {
            eventBus.emit(RuntimeEvent.ToolRejected(request.sessionId, request.approvalId))
        }
    }

    override suspend fun stopSession(sessionId: String) {
        if (activeSessionId == sessionId) stopActiveSession()
    }

    override suspend fun stopActiveSession(): Unit = withContext(Dispatchers.IO) {
        userStopRequested = true
        val running = activeProcess ?: return@withContext
        activeAcpSessionId?.let { id ->
            runCatching { writeJsonLine(running, AcpJsonRpcCodec.sessionCancelNotification(id)) }
        }
        runCatching { running.destroy() }
        delay(200)
        runCatching { if (running.isAlive) running.destroyForcibly() }
        Unit
    }

    override suspend fun undoLastChanges(projectId: String): Boolean = withContext(Dispatchers.IO) {
        val checkpoint = checkpoints.checkpointDir(projectId)
        val backup = File(checkpoint, "project")
        val paths = checkpoints.readChangedPaths(projectId)
        if (!backup.exists() || paths.isEmpty()) return@withContext false
        val workspace = checkpoints.ensureWorkspace(projectId)
        paths.forEach { path -> restoreFile(workspace, backup, path) }
        checkpoint.deleteRecursively()
        true
    }

    override suspend fun acceptLastChanges(projectId: String) = withContext(Dispatchers.IO) {
        checkpoints.checkpointDir(projectId).deleteRecursively()
        Unit
    }

    override suspend fun loadPendingChanges(projectId: String): List<ChangeItem> = withContext(Dispatchers.IO) {
        val paths = checkpoints.readChangedPaths(projectId)
        if (paths.isEmpty()) emptyList() else checkpoints.buildChangeDetails(projectId, checkpoints.ensureWorkspace(projectId), paths)
    }

    override suspend fun undoFileChange(projectId: String, path: String): Boolean = withContext(Dispatchers.IO) {
        if (path !in checkpoints.readChangedPaths(projectId)) return@withContext false
        restoreFile(checkpoints.ensureWorkspace(projectId), File(checkpoints.checkpointDir(projectId), "project"), path)
        checkpoints.removeChangedPath(projectId, path)
        true
    }

    override suspend fun acceptFileChange(projectId: String, path: String): Boolean = withContext(Dispatchers.IO) {
        if (path !in checkpoints.readChangedPaths(projectId)) return@withContext false
        val workspace = checkpoints.ensureWorkspace(projectId)
        val backup = File(checkpoints.checkpointDir(projectId), "project")
        val current = checkpoints.safeWorkspaceFile(workspace, path)
        val baseline = checkpoints.safeWorkspaceFile(backup, path)
        if (current.isFile) {
            baseline.parentFile?.mkdirs()
            current.copyTo(baseline, overwrite = true)
        } else {
            baseline.delete()
        }
        checkpoints.removeChangedPath(projectId, path)
        true
    }

    private fun restoreFile(workspace: File, backup: File, path: String) {
        val target = checkpoints.safeWorkspaceFile(workspace, path)
        val original = checkpoints.safeWorkspaceFile(backup, path)
        if (original.isFile) {
            target.parentFile?.mkdirs()
            original.copyTo(target, overwrite = true)
        } else {
            target.delete()
        }
    }

    private fun writeJsonLine(process: Process, json: String) {
        synchronized(writeLock) {
            process.outputStream.write((json + "\n").toByteArray(Charsets.UTF_8))
            process.outputStream.flush()
        }
    }

    private suspend fun emitFailure(sessionId: String, reason: String) {
        if (finishedSessions.add(sessionId)) {
            eventBus.emit(RuntimeEvent.SessionFailed(sessionId, reason))
        }
    }

    private fun startForegroundRuntime(projectSlug: String) {
        runCatching {
            ContextCompat.startForegroundService(
                context,
                android.content.Intent(context, RuntimeExecutionService::class.java)
                    .setAction(RuntimeExecutionService.ACTION_START)
                    .putExtra(RuntimeExecutionService.EXTRA_PROJECT_NAME, projectSlug),
            )
        }
    }

    private fun pushForegroundProgress(@androidx.annotation.StringRes resId: Int, vararg args: Any) {
        val detail = runCatching { AppStrings.get(context, resId, *args) }.getOrNull() ?: return
        runCatching {
            ContextCompat.startForegroundService(
                context,
                android.content.Intent(context, RuntimeExecutionService::class.java)
                    .setAction(RuntimeExecutionService.ACTION_PROGRESS)
                    .putExtra(RuntimeExecutionService.EXTRA_DETAIL, detail),
            )
        }
    }

    private fun stopForegroundRuntime() {
        runCatching {
            context.stopService(android.content.Intent(context, RuntimeExecutionService::class.java))
        }
    }

    companion object {
        private const val MAX_PENDING_LINE_BYTES = 2 * 1024 * 1024
    }
}
