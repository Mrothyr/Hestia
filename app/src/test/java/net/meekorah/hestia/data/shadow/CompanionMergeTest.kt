package net.meekorah.hestia.data.shadow

import org.junit.Assert.*
import org.junit.Test

class CompanionMergeTest {

    data class Item(val key: String)

    private fun String?.orFallback(fallback: String?): String? =
        if (this.isNullOrBlank()) fallback else this

    private fun <T> mergeLists(original: List<T>, supplement: List<T>, key: (T) -> String): List<T> {
        if (supplement.isEmpty()) return original
        val existingKeys = original.map { key(it).lowercase() }.toSet()
        val extras = supplement.filter { key(it).lowercase() !in existingKeys }
        return original + extras
    }

    @Test
    fun `orFallback returns original when present`() {
        assertEquals("original", "original".orFallback("fallback"))
    }

    @Test
    fun `orFallback returns fallback when original null`() {
        assertEquals("fallback", (null as String?).orFallback("fallback"))
    }

    @Test
    fun `orFallback returns fallback when original blank`() {
        assertEquals("fallback", "".orFallback("fallback"))
        assertEquals("fallback", "   ".orFallback("fallback"))
    }

    @Test
    fun `orFallback returns null when both null`() {
        assertNull((null as String?).orFallback(null))
    }

    @Test
    fun `mergeLists returns original when supplement empty`() {
        val original = listOf(Item("a"))
        val result = mergeLists(original, emptyList()) { it.key }
        assertEquals(original, result)
    }

    @Test
    fun `mergeLists deduplicates by key`() {
        val original = listOf(Item("https://a.com"))
        val supplement = listOf(Item("https://A.COM"), Item("https://b.com"))
        val result = mergeLists(original, supplement) { it.key }
        assertEquals(2, result.size)
        assertEquals("https://a.com", result[0].key)
        assertEquals("https://b.com", result[1].key)
    }

    @Test
    fun `mergeLists appends all when no overlap`() {
        val original = listOf(Item("a"))
        val supplement = listOf(Item("b"), Item("c"))
        val result = mergeLists(original, supplement) { it.key }
        assertEquals(3, result.size)
    }

    @Test
    fun `mergeLists returns supplement when original empty`() {
        val supplement = listOf(Item("a"))
        val result = mergeLists(emptyList<Item>(), supplement) { it.key }
        assertEquals(1, result.size)
        assertEquals("a", result[0].key)
    }

    @Test
    fun `mergeLists case insensitive dedup`() {
        val original = listOf(Item("John Doe"))
        val supplement = listOf(Item("john doe"))
        val result = mergeLists(original, supplement) { it.key }
        assertEquals(1, result.size)
    }

    @Test
    fun `mergeLists preserves order - original first then extras`() {
        val original = listOf(Item("b"), Item("a"))
        val supplement = listOf(Item("c"), Item("A"))
        val result = mergeLists(original, supplement) { it.key }
        assertEquals(3, result.size)
        assertEquals("b", result[0].key)
        assertEquals("a", result[1].key)
        assertEquals("c", result[2].key)
    }
}
