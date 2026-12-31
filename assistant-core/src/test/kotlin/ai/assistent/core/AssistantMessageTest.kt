package ai.assistent.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantMessageTest {
    @Test
    fun messageRetainsRoleTextAndTimestamp() {
        val message = AssistantMessage(
            id = "test-1",
            role = MessageRole.USER,
            text = "Hello assistant",
            createdAtEpochMs = 1234L
        )

        assertEquals(MessageRole.USER, message.role)
        assertEquals("Hello assistant", message.text)
        assertEquals(1234L, message.createdAtEpochMs)
    }

    @Test
    fun replySpeaksByDefault() {
        val reply = AssistantReply("Hello")

        assertTrue(reply.shouldSpeak)
    }

    @Test
    fun replyCanDisableSpeech() {
        val reply = AssistantReply("Private response", shouldSpeak = false)

        assertEquals(false, reply.shouldSpeak)
    }
}
