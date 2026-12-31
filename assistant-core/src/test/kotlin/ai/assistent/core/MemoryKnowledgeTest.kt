package ai.assistent.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryKnowledgeTest {
    @Test
    fun classifiesPreferences() {
        assertEquals("preference", MemoryKnowledge.categoryFor("I prefer dark mode"))
    }

    @Test
    fun retrievesRelevantFactsFirst() {
        val facts = listOf(
            MemoryFact("1", "I like hiking", "preference", 10),
            MemoryFact("2", "My watch is a Galaxy Watch5", "personal", 20),
            MemoryFact("3", "I build Android apps", "work", 30)
        )
        val result = MemoryKnowledge.retrieve("What do you know about my watch?", facts)
        assertEquals("My watch is a Galaxy Watch5", result.first().content)
    }

    @Test
    fun duplicateFactsAreReplacedAndCapped() {
        val original = MemoryFact("1", "I like tea", "preference", 1)
        val replacement = original.copy(createdAtEpochMs = 2)
        val result = MemoryKnowledge.addOrReplace(listOf(original), replacement)
        assertEquals(1, result.size)
        assertEquals(2L, result.single().createdAtEpochMs)
        assertTrue(MemoryKnowledge.terms("what do you remember").isEmpty())
    }
}
