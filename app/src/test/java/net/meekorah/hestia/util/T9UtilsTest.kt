package net.meekorah.hestia.util

import org.junit.Assert.*
import org.junit.Test

class T9UtilsTest {

    @Test
    fun `isT9Query accepts digit-only strings of 2+`() {
        assertTrue(isT9Query("23"))
        assertTrue(isT9Query("8378"))
        assertFalse(isT9Query("5"))
        assertFalse(isT9Query(""))
        assertFalse(isT9Query("ab"))
        assertFalse(isT9Query("2a"))
    }

    @Test
    fun `nameToT9 converts letters to digits`() {
        assertEquals("8378", nameToT9("Test"))
        assertEquals("629", nameToT9("Max"))
        assertEquals("6878376266", nameToT9("Mustermann"))
    }

    @Test
    fun `matchesT9 finds word start`() {
        assertTrue(matchesT9("Test User", "8378"))
        assertTrue(matchesT9("Max Mustermann", "629"))
        assertTrue(matchesT9("Max Mustermann", "687837"))
    }

    @Test
    fun `matchesT9 finds initials`() {
        assertTrue(matchesT9("Max Mustermann", "66"))
        assertTrue(matchesT9("Anna Barbara Christoph", "222"))
    }

    @Test
    fun `matchesT9 finds substring in full name`() {
        assertTrue(matchesT9("Haustein", "4287"))
    }

    @Test
    fun `matchesT9 rejects non-matching`() {
        assertFalse(matchesT9("Max Mustermann", "999"))
        assertFalse(matchesT9("Test", "2222"))
    }

    @Test
    fun `matchesT9 handles umlauts gracefully`() {
        assertFalse(matchesT9("Müller", "685537"))
        assertTrue(matchesT9("Mueller", "6835537"))
    }

    @Test
    fun `matchesT9 handles single word names`() {
        assertTrue(matchesT9("Madonna", "623"))
    }
}
