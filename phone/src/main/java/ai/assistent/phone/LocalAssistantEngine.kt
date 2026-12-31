package ai.assistent.phone

import android.content.Context
import ai.assistent.core.MemoryFact
import ai.assistent.core.AssistantMessage
import ai.assistent.core.ConversationPromptBuilder
import ai.assistent.core.MessageRole
import ai.assistent.core.MemoryKnowledge
import ai.assistent.core.LocalToolDefinition
import ai.assistent.core.LocalToolRegistry
import ai.assistent.language.GenerationOptions
import ai.assistent.language.GenerationRequest
import ai.assistent.language.GenerationResult
import ai.assistent.language.LocalModelDescriptor
import ai.assistent.language.ModelFormat
import ai.assistent.language.ModelRuntimeState
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/**
 * Deterministic offline starter runtime.
 * Conversation facts and history stay in this app's private preferences.
 * This class is not a generative language model.
 */
class LocalAssistantEngine(context: Context) {
    companion object {
        @Volatile private var sharedInstance: LocalAssistantEngine? = null

        fun shared(context: Context): LocalAssistantEngine =
            sharedInstance ?: synchronized(this) {
                sharedInstance ?: LocalAssistantEngine(context.applicationContext).also {
                    sharedInstance = it
                }
            }
    }

    private val appContext = context.applicationContext
    private val languageModel = LiteRtLanguageModel()
    val modelFile: File = File(appContext.filesDir, "models/pupii-model.litertlm")
    val modelState: ModelRuntimeState get() = languageModel.state
    private val preferences = context.getSharedPreferences("assistant_memory", Context.MODE_PRIVATE)
    private val localTools = LocalToolRegistry().apply {
        register(LocalToolDefinition("get_time", "Read the current local time")) {
            DateFormat.getTimeInstance(DateFormat.SHORT).format(Date())
        }
        register(LocalToolDefinition("get_date", "Read the current local date")) {
            DateFormat.getDateInstance(DateFormat.FULL).format(Date())
        }
    }

    fun reply(rawInput: String): String {
        val input = rawInput.trim().take(2_000)
        val lower = input.lowercase(Locale.getDefault())
        if (input.isBlank()) return "I didn't catch that. What would you like help with?"

        val response = when {
            lower.startsWith("remember that ") -> {
                val fact = input.drop("remember that ".length).trim()
                if (fact.isBlank()) "Tell me what you'd like me to remember."
                else {
                    val now = System.currentTimeMillis()
                    val record = MemoryFact(
                        id = "memory-$now",
                        content = fact,
                        category = MemoryKnowledge.categoryFor(fact),
                        createdAtEpochMs = now
                    )
                    persistMemory(MemoryKnowledge.addOrReplace(memoryFacts(), record))
                    "I'll remember that on this phone as a " + record.category + " memory."
                }
            }
            lower.startsWith("forget that ") -> {
                val fact = input.drop("forget that ".length).trim()
                if (fact.isBlank()) "Tell me which saved fact to forget."
                else {
                    val previous = memoryFacts()
                    val remaining = previous.filterNot { it.content.equals(fact, ignoreCase = true) }
                    persistMemory(remaining)
                    if (remaining.size == previous.size) "I couldn't find that exact saved fact."
                    else "I've removed that fact from local memory."
                }
            }
            lower == "forget my name" || lower == "remove my name" -> {
                preferences.edit().remove("user_name").apply()
                "I've removed your saved name."
            }
            lower == "clear memory" || lower == "forget everything" -> {
                preferences.edit().remove("facts").remove("knowledge_records").remove("user_name").remove("history").apply()
                "I've cleared this app's saved facts, name and conversation history."
            }
            lower.startsWith("my name is ") -> {
                val name = input.drop("my name is ".length).trim()
                if (name.isBlank()) "What name would you like me to use?"
                else {
                    preferences.edit().putString("user_name", name).apply()
                    "Nice to meet you, $name. I'll remember your name on this phone."
                }
            }
            lower.contains("what is my name") || lower.contains("what's my name") ->
                preferences.getString("user_name", null)?.let { "Your name is $it." }
                    ?: "You haven't told me your name yet."
            lower.startsWith("what do you know about ") || lower.startsWith("do you remember anything about ") ->
                MemoryKnowledge.retrieve(
                    input.substringAfter("about ", "").trim().trimEnd('?'),
                    memoryFacts()
                ).let { matches ->
                    if (matches.isEmpty()) "I don't have a saved memory about that yet."
                    else "Here's what I have saved about that:\n" + matches.joinToString("\n") { "• [" + it.category + "] " + it.content }
                }
            lower.contains("what do you remember") || lower == "show memory" ->
                memoryFacts().let { facts ->
                    val name = preferences.getString("user_name", null)
                    if (facts.isEmpty() && name == null) "I don't have any saved facts yet. Say 'Remember that ...' to save one."
                    else buildString {
                        append("Here's what I have saved on this phone:")
                        if (name != null) append("\n• Your name is $name")
                        facts.forEach { append("\n• [").append(it.category).append("] ").append(it.content) }
                    }
                }
            lower.contains("what did we talk about") || lower.contains("recent conversation") || lower == "show history" ->
                recentHistory().let { history ->
                    if (history.isEmpty()) "We haven't had a saved conversation yet."
                    else "Recently, you said:\n" + history.takeLast(8).joinToString("\n") { "• " + it.optString("user") }
                }
            lower in listOf("hi", "hello", "hey", "hey assistant") ->
                preferences.getString("user_name", null)?.let { "Hey $it! What can I help you with?" }
                    ?: "Hey! What can I help you with?"
            lower in listOf("time", "what time is it", "tell me the time", "current time") ->
                "The time is " + localTools.execute("get_time").message
            lower in listOf("date", "what is the date", "what's the date", "what day is it", "today's date") ->
                "Today is " + localTools.execute("get_date").message
            lower in listOf("list tools", "show tools", "what tools can you use") ->
                "Phone tools currently available:\n" + localTools.availableTools().joinToString("\n") {
                    "• " + it.name + " — " + it.description
                }
            lower.startsWith("run tool ") -> {
                val toolName = lower.removePrefix("run tool ").trim()
                val result = localTools.execute(toolName)
                when (result.status) {
                    ai.assistent.core.ToolExecutionStatus.SUCCESS -> "Tool " + toolName + ": " + result.message
                    ai.assistent.core.ToolExecutionStatus.NEEDS_CONFIRMATION -> result.message
                    ai.assistent.core.ToolExecutionStatus.REJECTED -> result.message
                    ai.assistent.core.ToolExecutionStatus.FAILED -> result.message
                }
            }
            lower.contains("help") ->
                "Try: 'Remember that ...', 'What do you remember?', 'Forget that ...', 'Clear memory', 'My name is ...', 'What time is it?', 'Show tools', 'Run tool get_time' or 'Show history'."
            else ->
                "I heard you say: \"$input\". My offline starter brain is still limited. A local language model is the next major upgrade."
        }

        if (lower != "clear memory" && lower != "forget everything") {
            rememberTurn(input, response)
        }
        return response
    }



    /** Load a user-selected LiteRT-LM model from app-private storage. */
    suspend fun loadModel(file: File = modelFile): ModelRuntimeState {
        val descriptor = LocalModelDescriptor(
            id = "pupii-local-model",
            displayName = file.nameWithoutExtension.ifBlank { "Pupii local model" },
            modelFile = file,
            format = ModelFormat.LITERT_LM,
            contextWindowTokens = 4096
        )
        return languageModel.load(descriptor)
    }

    /** Generate with the installed on-device model; keep explicit local commands deterministic. */
    suspend fun replyWithModel(rawInput: String): String {
        val input = rawInput.trim().take(2_000)
        if (input.isBlank()) return reply(input)
        val lower = input.lowercase(Locale.getDefault())
        val localCommand = lower.startsWith("remember that ") ||
            lower.startsWith("forget that ") ||
            lower.startsWith("my name is ") ||
            lower == "forget my name" || lower == "remove my name" ||
            lower == "clear memory" || lower == "forget everything" ||
            lower == "show memory" || lower.contains("what do you remember") ||
            lower.startsWith("what do you know about ") ||
            lower.startsWith("do you remember anything about ") ||
            lower.contains("what did we talk about") || lower.contains("recent conversation") ||
            lower == "show history" ||
            lower.contains("what is my name") || lower.contains("what's my name") ||
            lower in listOf("hi", "hello", "hey", "hey assistant") || lower in listOf(
                "time", "what time is it", "tell me the time", "current time",
                "date", "what is the date", "what's the date", "what day is it", "today's date",
                "list tools", "show tools", "what tools can you use"
            ) || lower.startsWith("run tool ") || lower == "help"
        if (localCommand || languageModel.state != ModelRuntimeState.READY) return reply(input)

        return when (val result = languageModel.generate(
            GenerationRequest(
                prompt = prepareModelPrompt(input),
                options = GenerationOptions(maxOutputTokens = 256, temperature = 0.7f, topP = 0.9f)
            )
        )) {
            is GenerationResult.Success -> {
                rememberTurn(input, result.text)
                result.text
            }
            is GenerationResult.Unavailable, is GenerationResult.Failure -> reply(input)
        }
    }

    /**
     * Prepares the phone's real saved conversation and explicit memories for
     * an on-device model backend. The deterministic reply path remains the
     * fallback until a compatible model runtime is installed and selected.
     */
    fun prepareModelPrompt(rawInput: String, maxChars: Int = 6_000): String {
        val history = recentHistory().flatMapIndexed { index, item ->
            val timestamp = item.optLong("time", index.toLong())
            listOf(
                AssistantMessage("history-$index-user", MessageRole.USER, item.optString("user"), timestamp),
                AssistantMessage("history-$index-assistant", MessageRole.ASSISTANT, item.optString("assistant"), timestamp)
            )
        }.filter { it.text.isNotBlank() }
        return ConversationPromptBuilder.build(
            history = history,
            userText = rawInput,
            savedFacts = memoryFacts(),
            maxChars = maxChars,
            maxHistoryMessages = 12
        )
    }

    private fun memoryFacts(): List<MemoryFact> {
        val stored = preferences.getString("knowledge_records", null)
        if (stored != null) {
            return try {
                val array = JSONArray(stored)
                (0 until array.length()).mapNotNull { index ->
                    val item = array.optJSONObject(index) ?: return@mapNotNull null
                    MemoryFact(
                        id = item.optString("id"),
                        content = item.optString("content"),
                        category = item.optString("category", "general"),
                        createdAtEpochMs = item.optLong("created_at"),
                        source = item.optString("source", "explicit-user-save"),
                        confidence = item.optDouble("confidence", 1.0)
                    ).takeIf { it.content.isNotBlank() }
                }
            } catch (_: Exception) { emptyList() }
        }
        // Migrate facts saved by earlier versions without losing the user's data.
        val legacy = preferences.getString("facts", "").orEmpty().lines().filter { it.isNotBlank() }
        if (legacy.isEmpty()) return emptyList()
        val migrated = legacy.mapIndexed { index, fact ->
            MemoryFact(
                id = "legacy-$index",
                content = fact,
                category = MemoryKnowledge.categoryFor(fact),
                createdAtEpochMs = System.currentTimeMillis() + index
            )
        }
        persistMemory(migrated)
        return migrated
    }

    private fun persistMemory(facts: List<MemoryFact>) {
        val array = JSONArray()
        facts.takeLast(100).forEach { fact ->
            array.put(JSONObject()
                .put("id", fact.id)
                .put("content", fact.content)
                .put("category", fact.category)
                .put("created_at", fact.createdAtEpochMs)
                .put("source", fact.source)
                .put("confidence", fact.confidence))
        }
        preferences.edit().putString("knowledge_records", array.toString()).remove("facts").apply()
    }

    private fun recentHistory(): List<JSONObject> {
        val raw = preferences.getString("history", "[]") ?: "[]"
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { array.optJSONObject(it) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun rememberTurn(user: String, assistant: String) {
        val history = recentHistory().takeLast(49).toMutableList()
        history.add(JSONObject().put("user", user).put("assistant", assistant).put("time", System.currentTimeMillis()))
        val array = JSONArray()
        history.forEach { array.put(it) }
        preferences.edit().putString("history", array.toString()).apply()
    }
}
