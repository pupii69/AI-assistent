package ai.assistent.core

import java.util.Locale

/** A user-approved fact retained as structured, provenance-aware local knowledge. */
data class MemoryFact(
    val id: String,
    val content: String,
    val category: String,
    val createdAtEpochMs: Long,
    val source: String = "explicit-user-save",
    val confidence: Double = 1.0
)

/**
 * Small deterministic retrieval layer for the phone's local memory.
 * This is deliberately not represented as model training: it indexes saved facts
 * so a future on-device LLM can retrieve grounded context.
 */
object MemoryKnowledge {
    private val stopWords = setOf(
        "what", "about", "know", "remember", "tell", "me", "the", "a", "an",
        "is", "are", "do", "you", "my", "your", "please", "can", "could",
        "and", "or", "to", "of", "for", "in", "on", "i", "it"
    )

    fun categoryFor(content: String): String {
        val text = content.lowercase(Locale.ROOT)
        return when {
            listOf("like", "love", "prefer", "favorite", "favourite", "enjoy").any(text::contains) -> "preference"
            listOf("work", "job", "career", "project", "build", "develop").any(text::contains) -> "work"
            listOf("live in", "from ", "located in", "based in").any(text::contains) -> "place"
            listOf("my ", "i have", "i own", "my phone", "my watch").any(text::contains) -> "personal"
            else -> "general"
        }
    }

    fun terms(text: String): Set<String> =
        Regex("[\\p{L}\\p{N}]{2,}")
            .findAll(text.lowercase(Locale.ROOT))
            .map { it.value }
            .filterNot { it in stopWords }
            .toSet()

    /** Returns relevant facts ordered by lexical relevance, then recency. */
    fun retrieve(query: String, facts: List<MemoryFact>, limit: Int = 5): List<MemoryFact> {
        val queryTerms = terms(query)
        if (queryTerms.isEmpty()) return emptyList()
        return facts.mapNotNull { fact ->
            val factTerms = terms(fact.content)
            val overlap = queryTerms.intersect(factTerms).size
            if (overlap == 0) null
            else fact to (overlap.toDouble() / queryTerms.size + fact.confidence * 0.001)
        }.sortedWith(
            compareByDescending<Pair<MemoryFact, Double>> { it.second }
                .thenByDescending { it.first.createdAtEpochMs }
        ).take(limit).map { it.first }
    }

    fun addOrReplace(facts: List<MemoryFact>, fact: MemoryFact): List<MemoryFact> {
        val existing = facts.indexOfFirst { it.content.equals(fact.content, ignoreCase = true) }
        val updated = facts.toMutableList()
        if (existing >= 0) updated[existing] = fact else updated.add(fact)
        return updated.takeLast(100)
    }
}
