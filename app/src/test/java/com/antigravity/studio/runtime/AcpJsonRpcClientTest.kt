package com.antigravity.studio.runtime

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AcpJsonRpcClientTest {

    @Test
    fun initializeAndSessionRequestsCarryJsonRpc2Envelope() {
        val init = JSONObject(AcpJsonRpcCodec.initializeRequest(1))
        assertEquals("2.0", init.getString("jsonrpc"))
        assertEquals(1, init.getInt("id"))
        assertEquals("initialize", init.getString("method"))
        assertEquals(1, init.getJSONObject("params").getInt("protocolVersion"))

        val sessionNew = JSONObject(AcpJsonRpcCodec.sessionNewRequest(2, "/workspace/demo"))
        assertEquals("session/new", sessionNew.getString("method"))
        assertEquals("/workspace/demo", sessionNew.getJSONObject("params").getString("cwd"))

        val prompt = JSONObject(AcpJsonRpcCodec.sessionPromptRequest(3, "sess-42", "Fix the bug"))
        assertEquals("session/prompt", prompt.getString("method"))
        assertEquals("sess-42", prompt.getJSONObject("params").getString("sessionId"))
        assertEquals(
            "Fix the bug",
            prompt.getJSONObject("params").getJSONArray("prompt").getJSONObject(0).getString("text"),
        )
    }

    @Test
    fun parsesStreamingTextThoughtAndToolUpdates() {
        val textLine = """{"jsonrpc":"2.0","method":"session/update","params":{"sessionId":"s1","update":{"sessionUpdate":"agent_message_chunk","content":{"type":"text","text":"Hello "}}}}"""
        val textMsg = AcpJsonRpcCodec.parseLine(textLine) as? AcpIncomingMessage.TextChunk
        assertNotNull(textMsg)
        assertEquals("Hello ", textMsg!!.text)

        val thoughtLine = """{"jsonrpc":"2.0","method":"session/update","params":{"sessionId":"s1","update":{"sessionUpdate":"agent_thought_chunk","content":{"type":"text","text":"Checking files"}}}}"""
        val thoughtMsg = AcpJsonRpcCodec.parseLine(thoughtLine) as? AcpIncomingMessage.ThoughtChunk
        assertNotNull(thoughtMsg)
        assertEquals("Checking files", thoughtMsg!!.text)

        val toolStartLine = """{"jsonrpc":"2.0","method":"session/update","params":{"sessionId":"s1","update":{"sessionUpdate":"tool_call","toolCallId":"tc-1","title":"Bash","status":"in_progress","rawInput":{"command":"git status"}}}}"""
        val started = AcpJsonRpcCodec.parseLine(toolStartLine) as? AcpIncomingMessage.ToolStarted
        assertNotNull(started)
        assertEquals("Bash", started!!.title)
        assertEquals("git status", started.detail)

        val toolDoneLine = """{"jsonrpc":"2.0","method":"session/update","params":{"sessionId":"s1","update":{"sessionUpdate":"tool_call_update","toolCallId":"tc-1","title":"Bash","status":"completed","rawOutput":{"output":"On branch main"}}}}"""
        val completed = AcpJsonRpcCodec.parseLine(toolDoneLine) as? AcpIncomingMessage.ToolCompleted
        assertNotNull(completed)
        assertEquals("On branch main", completed!!.summary)
    }

    @Test
    fun parsesPermissionRequestAndBuildsApprovalResponse() {
        val line = """{"jsonrpc":"2.0","id":77,"method":"session/request_permission","params":{"toolCall":{"toolCallId":"tc-9","title":"Run shell","rawInput":{"command":"npm test"},"locations":[{"path":"package.json"}]},"options":[{"optionId":"opt-allow","kind":"allow_once"},{"optionId":"opt-deny","kind":"reject_once"}]}}"""
        val req = AcpJsonRpcCodec.parseLine(line) as? AcpIncomingMessage.PermissionRequest
        assertNotNull(req)
        assertEquals(77, req!!.rpcId)
        assertEquals("Run shell", req.toolName)
        assertEquals("npm test", req.commandPreview)
        assertEquals(listOf("package.json"), req.affectedPaths)
        assertEquals("opt-allow", req.allowOptionId)
        assertEquals("opt-deny", req.rejectOptionId)

        val approved = JSONObject(AcpJsonRpcCodec.permissionResponse(req.rpcId, true, req.allowOptionId, req.rejectOptionId))
        assertEquals(77, approved.getInt("id"))
        assertEquals("opt-allow", approved.getJSONObject("result").getJSONObject("outcome").getString("optionId"))

        val denied = JSONObject(AcpJsonRpcCodec.permissionResponse(req.rpcId, false, req.allowOptionId, req.rejectOptionId))
        assertEquals("opt-deny", denied.getJSONObject("result").getJSONObject("outcome").getString("optionId"))
    }

    @Test
    fun ignoresNonJsonLines() {
        assertNull(AcpJsonRpcCodec.parseLine("warning: non-json diagnostic"))
        assertTrue(AcpJsonRpcCodec.parseLine("""{"jsonrpc":"2.0","id":2,"result":{"sessionId":"abc"}}""") is AcpIncomingMessage.Response)
    }
}
