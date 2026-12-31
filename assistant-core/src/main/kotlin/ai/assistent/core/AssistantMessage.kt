package ai.assistent.core

enum class MessageRole { USER, ASSISTANT, SYSTEM }

data class AssistantMessage(
    val id: String,
    val role: MessageRole,
    val text: String,
    val createdAtEpochMs: Long
)

data class AssistantReply(
    val text: String,
    val shouldSpeak: Boolean = true
)

interface ConversationEngine {
    suspend fun reply(history: List<AssistantMessage>, userText: String): AssistantReply
}

interface LocalMemory {
    suspend fun recentMessages(limit: Int = 30): List<AssistantMessage>
    suspend fun save(message: AssistantMessage)
}
