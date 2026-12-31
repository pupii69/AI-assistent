package ai.assistent.phone

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/**
 * First offline runtime milestone. Data is stored only in this app's private
 * SharedPreferences. This deterministic engine is a foundation, not an LLM.
 */
class LocalAssistantEngine(context: Context) {
    private val preferences = context.getSharedPreferences("assistant_memory", Context.MODE_PRIVATE)

    fun reply(rawInput: String): String {
        val input = rawInput.trim()
        val lower = input.lowercase(Locale.getDefault())
        if (input.isBlank()) return "I didn't catch that. What would you like help with?"

        val response = when {
            lower.startsWith("remember that ") -> {
                val fact = input.substringAfter("remember that ").trim()
                if (fact.isBlank()) "Tell me what you'd like me to remember."
                else {
                    val facts = savedFacts().toMutableList()
                    if (fact !in facts) facts.add(fact)
                    preferences.edit().putString("facts", facts.takeLast(100).joinToString("\n")).apply()
                    "I'll remember that on this phone."
                }
            }
            lower.startsWith("my name is ") -> {
                val name = input.substringAfter("my name is ", "").trim()
                if (name.isBlank()) "What name would you like me to use?"
                else {
                    preferences.edit().putString("user_name", name).apply()
                    "Nice to meet you, $name. I'll remember your name on this phone."
                }
            }
            lower.contains("what is my name") || lower.contains("what's my name") ->
                preferences.getString("user_name", null)?.let { "Your name is $it." }
                    ?: "You haven't told me your name yet."
            lower.contains("what do you remember") || lower == "show memory" ->
                savedFacts().let { facts ->
                    if (facts.isEmpty()) "I don't have any saved facts yet. Say 'Remember that ...' to save one."
                    else "Here's what I have saved on this phone:\n" + facts.joinToString("\n") { "• $it" }
                }
            lower.contains("what did we talk about") || lower.contains("recent conversation") ->
                recentHistory().let { history ->
                    if (history.isEmpty()) "We haven't had a saved conversation yet."
                    else "Recently, you said:\n" + history.takeLast(6).joinToString("\n") { "• " + it.optString("user") }
                }
            lower in listOf("hi", "hello", "hey", "hey assistant") ->
                preferences.getString("user_name", null)?.let { "Hey $it! What can I help you with?" }
                    ?: "Hey! What can I help you with?"
            lower.contains("time") ->
                "The time is " + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date())
            lower.contains("date") || lower.contains("what day") ->
                "Today is " + DateFormat.getDateInstance(DateFormat.FULL).format(Date())
            lower.contains("help") ->
                "You can chat with me offline, ask for the time or date, save facts with 'Remember that ...', and ask what I remember. Voice input and the watch companion are available in this build."
            else ->
                "I heard you say: \"$input\". My offline starter brain is still limited. A local language model is the next major upgrade."
        }

        rememberTurn(input, response)
        return response
    }

    private fun savedFacts(): List<String> =
        preferences.getString("facts", "").orEmpty().lines().filter { it.isNotBlank() }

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
