package ai.assistent.phone

import android.content.Context
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/**
 * Offline starter engine. This is deliberately transparent and rule-based;
 * a local language model can replace the response layer in a later milestone.
 */
class LocalAssistantEngine(context: Context) {
    private val preferences = context.getSharedPreferences("assistant_memory", Context.MODE_PRIVATE)

    fun reply(rawInput: String): String {
        val input = rawInput.trim()
        val lower = input.lowercase(Locale.getDefault())
        if (input.isBlank()) return "I didn't catch that. What would you like help with?"

        return when {
            lower.startsWith("remember that ") -> {
                val fact = input.substringAfter("remember that ", "").trim()
                if (fact.isBlank()) "Tell me what you'd like me to remember."
                else {
                    val old = preferences.getString("facts", "").orEmpty()
                    val updated = (old.lines().filter { it.isNotBlank() } + fact).distinct().takeLast(100)
                    preferences.edit().putString("facts", updated.joinToString("\n")).apply()
                    "I'll keep that in this phone's local assistant memory."
                }
            }
            lower.contains("what do you remember") || lower == "show memory" -> {
                val facts = preferences.getString("facts", "").orEmpty().lines().filter { it.isNotBlank() }
                if (facts.isEmpty()) "I don't have any saved facts yet. You can say, 'Remember that ...'."
                else "Here's what I have saved on this phone:\n" + facts.joinToString("\n") { "• $it" }
            }
            lower in listOf("hi", "hello", "hey", "hey assistant") ->
                "Hey! What can I help you with?"
            lower.contains("time") ->
                "The time is " + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date())
            lower.contains("date") || lower.contains("what day") ->
                "Today is " + DateFormat.getDateInstance(DateFormat.FULL).format(Date())
            lower.contains("help") ->
                "You can chat with me offline, ask for the time or date, and save local facts by saying 'Remember that ...'. Phone controls, full voice recognition and the watch connection are coming next."
            else ->
                "I can handle a few basic requests offline so far. The next stage is connecting speech recognition, a local AI model and the watch companion."
        }
    }
}
