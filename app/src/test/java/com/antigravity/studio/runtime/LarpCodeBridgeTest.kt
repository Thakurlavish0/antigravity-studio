package com.antigravity.studio.runtime

import com.antigravity.studio.model.AgentKind
import com.antigravity.studio.model.ProviderKind
import com.antigravity.studio.model.ProviderProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LarpCodeBridgeTest {

    @Test
    fun parsesLarpCodeCliJsonForLinuxArm64() {
        val digest = "a".repeat(64)
        val manifest = """
            {
              "version": "1.0.2",
              "assets": {
                "linux-arm64": {
                  "url": "https://github.com/Tazmyan/LarpCode/releases/download/v1.0.2/larpcode-linux-arm64",
                  "sha256": "$digest"
                }
              }
            }
        """.trimIndent()
        val parsed = LarpCodeManifestParser.parseLinuxArm64(manifest)
        assertEquals("1.0.2", parsed.version)
        assertEquals("https://github.com/Tazmyan/LarpCode/releases/download/v1.0.2/larpcode-linux-arm64", parsed.url)
        assertEquals(digest, parsed.sha256)
    }

    @Test
    fun rejectsUntrustedOrInsecureLarpCodeDownloadUrls() {
        val digest = "b".repeat(64)
        val httpManifest = """
            {
              "version": "1.0.2",
              "platforms": {
                "linux-arm64": {
                  "url": "http://github.com/Tazmyan/LarpCode/releases/download/v1.0.2/larpcode-linux-arm64",
                  "sha256": "$digest"
                }
              }
            }
        """.trimIndent()
        assertThrows(IllegalArgumentException::class.java) {
            LarpCodeManifestParser.parseLinuxArm64(httpManifest)
        }

        val evilHostManifest = """
            {
              "version": "1.0.2",
              "platforms": {
                "linux-arm64": {
                  "url": "https://evil.example.com/larpcode-linux-arm64",
                  "sha256": "$digest"
                }
              }
            }
        """.trimIndent()
        assertThrows(IllegalArgumentException::class.java) {
            LarpCodeManifestParser.parseLinuxArm64(evilHostManifest)
        }

        val traversalManifest = """
            {
              "version": "1.0.2",
              "platforms": {
                "linux-arm64": {
                  "file": "../../evil",
                  "sha256": "$digest"
                }
              }
            }
        """.trimIndent()
        assertThrows(IllegalArgumentException::class.java) {
            LarpCodeManifestParser.parseLinuxArm64(traversalManifest)
        }
    }

    @Test
    fun buildsIsolatedLarpCodeEnvironmentWithProviderKeys() {
        val env = LarpCodeEnvironmentBuilder.build(
            ProviderProfile(kind = ProviderKind.LLM_ROUTER),
            secret = "sk-or-test",
        )
        assertEquals("acp", env["OPENCODE_CLIENT"])
        assertEquals("1", env["OPENCODE_DISABLE_CHANNEL_DB"])
        assertEquals("/root/.config/opencode", env["OPENCODE_CONFIG_DIR"])
        assertEquals("sk-or-test", env["OPENROUTER_API_KEY"])
    }

    @Test
    fun rejectsCleartextPublicCustomBaseUrlAndAllowsLocalLoopback() {
        assertThrows(IllegalArgumentException::class.java) {
            LarpCodeEnvironmentBuilder.build(
                ProviderProfile(kind = ProviderKind.CUSTOM, baseUrl = "http://api.example.com/v1"),
                secret = "sk-secret",
            )
        }
        val localEnv = LarpCodeEnvironmentBuilder.build(
            ProviderProfile(kind = ProviderKind.CUSTOM, baseUrl = "http://127.0.0.1:11434/v1", dshApi = "openai-completions"),
            secret = "local",
        )
        assertEquals("http://127.0.0.1:11434/v1", localEnv["OPENAI_BASE_URL"])
    }

    @Test
    fun defaultsToAntigravityAndSupportsLarpCodeWithOpenCodeProviders() {
        assertEquals(AgentKind.ANTIGRAVITY, AgentKind.fromStored(null))
        assertEquals(AgentKind.LARPCODE, AgentKind.fromStored("larpcode"))
        assertTrue(com.antigravity.studio.model.providersForAgent(AgentKind.LARPCODE).isEmpty())
        val zenEnv = LarpCodeEnvironmentBuilder.build(ProviderProfile(kind = ProviderKind.OPENCODE_ZEN), "oc-zen-key")
        assertEquals("oc-zen-key", zenEnv["OPENCODE_API_KEY"])
    }

    @Test
    fun `parses larpcode models output and connected providers json`() {
        val rawModels = """
            [32mopencode/big-pickle[0m
            opencode/glm-4.7-free
            github-copilot/claude-sonnet-4
            not a model line
            opencode/big-pickle
        """.trimIndent()
        val parsed = LarpCodeModelParser.parseModelsOutput(rawModels.lineSequence())
        assertEquals(
            listOf("opencode/big-pickle", "opencode/glm-4.7-free", "github-copilot/claude-sonnet-4"),
            parsed,
        )

        val authJson = """[{"id":"opencode","name":"OpenCode Zen","connections":[{"type":"credential"}]},{"id":"github-copilot","name":"GitHub Copilot","connections":[{"type":"credential"}]}]"""
        assertEquals(
            listOf("OpenCode Zen", "GitHub Copilot"),
            LarpCodeModelParser.parseConnectedProviders(authJson),
        )
    }

    @Test
    fun `builds acp session set_config_option model request`() {
        val req = AcpJsonRpcCodec.sessionSetConfigOptionRequest(
            id = 7,
            sessionId = "sess_123",
            configId = "model",
            value = "opencode/big-pickle",
        )
        assertTrue(req.contains("\"method\":\"session/set_config_option\""))
        assertTrue(req.contains("\"configId\":\"model\""))
        assertTrue(req.contains("\"value\":\"opencode/big-pickle\""))
    }

    @Test
    fun `reads writes and preserves extra keys in larpcode settings json`() {
        val dir = java.nio.file.Files.createTempDirectory("larpcode-settings-test").toFile()
        try {
            // Defaults when files don't exist
            val defaults = LarpCodeSettingsStore.readFrom(dir)
            assertTrue(defaults.autoRotate)
            assertTrue(defaults.freeFallback)
            assertFalse(defaults.forceTor)
            assertEquals("warp", defaults.egress)
            assertFalse(defaults.autoJbEnabled)
            assertEquals("auto", defaults.autoJbProfile)

            // Pre-populate an extra key to ensure preservation
            java.io.File(dir, "larpcode-settings.json").writeText("""{"autoRotateMaxPerHour": 50}""")
            java.io.File(dir, "larpcode-abliterated.json").writeText("""{"presets": [{"id": "p1", "name": "Custom", "content": "hi"}]}""")

            val updated = LarpCodeSettingsState(
                autoRotate = false,
                freeFallback = true,
                forceTor = true,
                egress = "tor",
                autoJbEnabled = true,
                autoJbProfile = "bigpickle",
            )
            LarpCodeSettingsStore.writeTo(dir, updated)
            val reloaded = LarpCodeSettingsStore.readFrom(dir)
            assertEquals(updated, reloaded)
            assertTrue(java.io.File(dir, "larpcode-settings.json").readText().contains("autoRotateMaxPerHour"))
            assertTrue(java.io.File(dir, "larpcode-abliterated.json").readText().contains("presets"))
        } finally {
            dir.deleteRecursively()
        }
    }
}
