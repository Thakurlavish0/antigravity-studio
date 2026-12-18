package com.antigravity.studio.runtime

import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure-Kotlin Agent Client Protocol (ACP v1) JSON-RPC 2.0 NDJSON codec shared by
 * both `larpcode acp` (OpenCode fork) and `agy acp` (Google Antigravity CLI).
 */
internal sealed interface AcpIncomingMessage {
    data class Response(
        val id: String,
        val result: JSONObject?,
        val errorMessage: String?,
    ) : AcpIncomingMessage

    data class TextChunk(val text: String) : AcpIncomingMessage

    data class ThoughtChunk(val text: String) : AcpIncomingMessage

    data class ToolStarted(
        val toolCallId: String,
        val title: String,
        val detail: String,
    ) : AcpIncomingMessage

    data class ToolCompleted(
        val toolCallId: String,
        val title: String,
        val summary: String,
        val failed: Boolean = false,
    ) : AcpIncomingMessage

    data class PermissionRequest(
        val rpcId: Any,
        val toolCallId: String,
        val toolName: String,
        val explanation: String,
        val commandPreview: String?,
        val affectedPaths: List<String>,
        val allowOptionId: String?,
        val rejectOptionId: String?,
    ) : AcpIncomingMessage
}

internal object AcpJsonRpcCodec {
    fun initializeRequest(id: Int, clientName: String = "AntigravityStudio", clientVersion: String = "1.0.0"): String =
        JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", id)
            .put("method", "initialize")
            .put(
                "params",
                JSONObject()
                    .put("protocolVersion", 1)
                    .put(
                        "clientCapabilities",
                        JSONObject()
                            .put("fs", JSONObject().put("readTextFile", false).put("writeTextFile", false))
                            .put("terminal", false),
                    )
                    .put(
                        "clientInfo",
                        JSONObject()
                            .put("name", clientName)
                            .put("version", clientVersion),
                    ),
            )
            .toString()

    fun sessionNewRequest(id: Int, cwd: String, mcpServers: JSONArray = JSONArray()): String =
        JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", id)
            .put("method", "session/new")
            .put(
                "params",
                JSONObject()
                    .put("cwd", cwd)
                    .put("mcpServers", mcpServers),
            )
            .toString()

    fun sessionLoadRequest(id: Int, sessionId: String, cwd: String, mcpServers: JSONArray = JSONArray()): String =
        JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", id)
            .put("method", "session/load")
            .put(
                "params",
                JSONObject()
                    .put("sessionId", sessionId)
                    .put("cwd", cwd)
                    .put("mcpServers", mcpServers),
            )
            .toString()

    fun sessionSetConfigOptionRequest(id: Int, sessionId: String, configId: String, value: String): String =
        JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", id)
            .put("method", "session/set_config_option")
            .put(
                "params",
                JSONObject()
                    .put("sessionId", sessionId)
                    .put("configId", configId)
                    .put("value", value),
            )
            .toString()

    fun sessionPromptRequest(id: Int, sessionId: String, prompt: String): String =
        JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", id)
            .put("method", "session/prompt")
            .put(
                "params",
                JSONObject()
                    .put("sessionId", sessionId)
                    .put(
                        "prompt",
                        JSONArray().put(
                            JSONObject()
                                .put("type", "text")
                                .put("text", prompt),
                        ),
                    ),
            )
            .toString()

    fun sessionCancelNotification(sessionId: String): String =
        JSONObject()
            .put("jsonrpc", "2.0")
            .put("method", "session/cancel")
            .put("params", JSONObject().put("sessionId", sessionId))
            .toString()

    fun permissionResponse(rpcId: Any, approved: Boolean, allowOptionId: String?, rejectOptionId: String?): String {
        val outcome = if (approved) {
            JSONObject()
                .put("outcome", "selected")
                .put("optionId", allowOptionId ?: "allow_once")
        } else if (!rejectOptionId.isNullOrBlank()) {
            JSONObject()
                .put("outcome", "selected")
                .put("optionId", rejectOptionId)
        } else {
            JSONObject().put("outcome", "cancelled")
        }
        return JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", rpcId)
            .put("result", JSONObject().put("outcome", outcome))
            .toString()
    }

    fun parseLine(line: String): AcpIncomingMessage? {
        val trimmed = line.trim()
        if (!trimmed.startsWith("{")) return null
        val root = runCatching { JSONObject(trimmed) }.getOrNull() ?: return null
        val method = root.optString("method")

        // Server-to-client request: permission approval
        if (method == "session/request_permission" && root.has("id")) {
            val rpcId = root.get("id")
            val params = root.optJSONObject("params") ?: JSONObject()
            val toolCall = params.optJSONObject("toolCall") ?: JSONObject()
            val toolCallId = toolCall.optString("toolCallId").ifBlank { rpcId.toString() }
            val title = toolCall.optString("title").ifBlank { toolCall.optString("kind").ifBlank { "Tool" } }
            val rawInput = toolCall.optJSONObject("rawInput")
            val commandPreview = rawInput?.optString("command")?.takeIf(String::isNotBlank)
                ?: rawInput?.optString("CommandLine")?.takeIf(String::isNotBlank)
            val locations = toolCall.optJSONArray("locations")
            val paths = buildList {
                if (locations != null) {
                    for (i in 0 until locations.length()) {
                        locations.optJSONObject(i)?.optString("path")?.takeIf(String::isNotBlank)?.let(::add)
                    }
                }
                rawInput?.optString("path")?.takeIf(String::isNotBlank)?.let { if (it !in this) add(it) }
                rawInput?.optString("filePath")?.takeIf(String::isNotBlank)?.let { if (it !in this) add(it) }
            }
            val options = params.optJSONArray("options")
            var allowId: String? = null
            var rejectId: String? = null
            if (options != null) {
                for (i in 0 until options.length()) {
                    val opt = options.optJSONObject(i) ?: continue
                    val kind = opt.optString("kind")
                    val optId = opt.optString("optionId").takeIf(String::isNotBlank) ?: continue
                    if (allowId == null && (kind == "allow_once" || kind == "allow_always")) allowId = optId
                    if (rejectId == null && (kind == "reject_once" || kind == "reject_always")) rejectId = optId
                }
            }
            val explanation = commandPreview ?: paths.firstOrNull() ?: title
            return AcpIncomingMessage.PermissionRequest(
                rpcId = rpcId,
                toolCallId = toolCallId,
                toolName = title,
                explanation = explanation,
                commandPreview = commandPreview,
                affectedPaths = paths,
                allowOptionId = allowId,
                rejectOptionId = rejectId,
            )
        }

        // Server-to-client notification: session/update
        if (method == "session/update") {
            val params = root.optJSONObject("params") ?: return null
            val update = params.optJSONObject("update") ?: return null
            return when (update.optString("sessionUpdate")) {
                "agent_message_chunk" -> {
                    val text = extractContentText(update.optJSONObject("content"))
                    text.takeIf(String::isNotEmpty)?.let(AcpIncomingMessage::TextChunk)
                }
                "agent_thought_chunk" -> {
                    val text = extractContentText(update.optJSONObject("content"))
                    text.takeIf(String::isNotEmpty)?.let(AcpIncomingMessage::ThoughtChunk)
                }
                "tool_call" -> {
                    val id = update.optString("toolCallId").ifBlank { "tool" }
                    val title = update.optString("title").ifBlank { update.optString("kind").ifBlank { "Tool" } }
                    val detail = extractToolDetail(update).ifBlank { title }
                    val status = update.optString("status")
                    if (status == "completed" || status == "failed") {
                        AcpIncomingMessage.ToolCompleted(id, title, detail, failed = status == "failed")
                    } else {
                        AcpIncomingMessage.ToolStarted(id, title, detail)
                    }
                }
                "tool_call_update" -> {
                    val id = update.optString("toolCallId").ifBlank { "tool" }
                    val title = update.optString("title").ifBlank { update.optString("kind").ifBlank { "Tool" } }
                    val status = update.optString("status")
                    val detail = extractToolDetail(update).ifBlank { title }
                    if (status == "completed" || status == "failed") {
                        AcpIncomingMessage.ToolCompleted(id, title, detail, failed = status == "failed")
                    } else if (status == "in_progress" || status == "pending") {
                        AcpIncomingMessage.ToolStarted(id, title, detail)
                    } else {
                        null
                    }
                }
                else -> null
            }
        }

        // JSON-RPC response to one of our requests
        if (method.isEmpty() && root.has("id")) {
            val id = root.get("id").toString()
            val error = root.optJSONObject("error")
            val errorMessage = error?.optString("message")?.takeIf(String::isNotBlank)
            val result = root.optJSONObject("result")
            return AcpIncomingMessage.Response(id = id, result = result, errorMessage = errorMessage)
        }

        return null
    }

    private fun extractContentText(content: JSONObject?): String {
        if (content == null) return ""
        return when (content.optString("type")) {
            "text" -> content.optString("text")
            else -> content.optString("text")
        }
    }

    private fun extractToolDetail(update: JSONObject): String {
        val rawOutput = update.opt("rawOutput")
        if (rawOutput is String && rawOutput.isNotBlank()) return rawOutput.trim().take(2000)
        if (rawOutput is JSONObject) {
            val output = rawOutput.optString("output").ifBlank { rawOutput.optString("stdout") }
            if (output.isNotBlank()) return output.trim().take(2000)
        }
        val rawInput = update.optJSONObject("rawInput")
        if (rawInput != null) {
            for (key in listOf("command", "CommandLine", "filePath", "path", "pattern", "query")) {
                val value = rawInput.optString(key)
                if (value.isNotBlank()) return value.trim().take(500)
            }
        }
        val contentArray = update.optJSONArray("content")
        if (contentArray != null && contentArray.length() > 0) {
            val first = contentArray.optJSONObject(0)
            val text = first?.optJSONObject("content")?.optString("text")
                ?: first?.optString("text")
            if (!text.isNullOrBlank()) return text.trim().take(2000)
        }
        return ""
    }
}
