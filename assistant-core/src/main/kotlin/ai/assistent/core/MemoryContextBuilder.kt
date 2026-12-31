package ai.assistent.core

/**
 * Builds a small, grounded memory section for a future local language model.
 * Only explicitly stored facts are included; the output is bounded to protect
 * the model context window and avoid presenting memory as certain when it is not.
 */
object MemoryContextBuilder {
    fun build(query: String, facts: List<MemoryFact>, maxChars: Int = 1_200, limit: Int = 5): String {
        if (maxChars <= 0 || limit <= 0) return ""
        val matches = MemoryKnowledge.retrieve(query, facts, limit)
        if (matches.isEmpty()) return ""
        val header = "Relevant saved memories (use only when helpful; do not invent details):\n"
        val output = StringBuilder(header.take(maxChars))
        for (fact in matches) {
            val safeContent = fact.content.replace(Regex("[\\r\\n\\t]+"), " ").trim()
            val line = "- [${fact.category}] ${safeContent}\n"
            if (output.length + line.length > maxChars) break
            output.append(line)
        }
        return output.toString().trimEnd()
    }
}
