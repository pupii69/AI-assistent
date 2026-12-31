package ai.assistent.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalToolRegistryTest {
    @Test
    fun onlyRegisteredToolsCanExecute() {
        val registry = LocalToolRegistry()
        var called = false
        registry.register(LocalToolDefinition("get_time", "Read the current time")) {
            called = true
            "12:00"
        }
        assertEquals(ToolExecutionStatus.REJECTED, registry.execute("run_shell", mapOf("command" to "id")).status)
        assertFalse(called)
        assertEquals(ToolExecutionStatus.SUCCESS, registry.execute("get_time").status)
        assertTrue(called)
    }

    @Test
    fun sensitiveToolRequiresExplicitConfirmation() {
        val registry = LocalToolRegistry()
        var called = false
        registry.register(LocalToolDefinition("send_message", "Send a message", requiresConfirmation = true)) {
            called = true
            "sent"
        }
        assertEquals(
            ToolExecutionStatus.NEEDS_CONFIRMATION,
            registry.execute("send_message", mapOf("text" to "hello")).status
        )
        assertFalse(called)
        assertEquals(
            ToolExecutionStatus.SUCCESS,
            registry.execute("send_message", mapOf("text" to "hello"), confirmed = true).status
        )
        assertTrue(called)
    }

    @Test
    fun rejectsOversizedAndMalformedArguments() {
        val registry = LocalToolRegistry()
        registry.register(LocalToolDefinition("search_notes", "Search local notes", maxArgumentChars = 12)) { "found" }
        assertEquals(ToolExecutionStatus.REJECTED, registry.execute("search_notes", mapOf("query" to "this input is too long")).status)
        assertEquals(ToolExecutionStatus.REJECTED, registry.execute("search_notes", mapOf("bad key!" to "ok")).status)
        assertEquals(
            ToolExecutionStatus.REJECTED,
            registry.execute("search_notes", (1..17).associate { "arg$it" to "x" }).status
        )
    }

    @Test
    fun duplicateAndInvalidToolNamesAreRejectedAtRegistration() {
        val registry = LocalToolRegistry()
        registry.register(LocalToolDefinition("get_time", "Read the current time")) { "12:00" }
        try {
            registry.register(LocalToolDefinition("get_time", "Duplicate")) { "again" }
            throw AssertionError("Duplicate registration should fail.")
        } catch (_: IllegalArgumentException) { }
        try {
            registry.register(LocalToolDefinition("run shell", "Invalid name")) { "no" }
            throw AssertionError("Invalid name should fail.")
        } catch (_: IllegalArgumentException) { }
    }

    @Test
    fun handlerFailuresReturnSafeMessage() {
        val registry = LocalToolRegistry()
        registry.register(LocalToolDefinition("read_status", "Read device status")) {
            throw IllegalStateException("private implementation detail")
        }
        val result = registry.execute("read_status")
        assertEquals(ToolExecutionStatus.FAILED, result.status)
        assertFalse(result.message.contains("private implementation detail"))
    }
}
