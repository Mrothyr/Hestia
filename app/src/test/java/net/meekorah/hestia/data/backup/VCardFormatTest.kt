package net.meekorah.hestia.data.backup

import org.junit.Assert.*
import org.junit.Test

class VCardFormatTest {

    private fun escVCard(s: String): String =
        s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,")

    private fun unescVCard(s: String): String =
        s.replace("\\;", ";").replace("\\,", ",").replace("\\\\", "\\")

    @Test
    fun `escape round-trips plain text`() {
        assertEquals("Hello World", unescVCard(escVCard("Hello World")))
    }

    @Test
    fun `escape round-trips semicolons`() {
        assertEquals("a;b;c", unescVCard(escVCard("a;b;c")))
    }

    @Test
    fun `escape round-trips commas`() {
        assertEquals("a,b,c", unescVCard(escVCard("a,b,c")))
    }

    @Test
    fun `escape round-trips backslashes`() {
        assertEquals("path\\to\\file", unescVCard(escVCard("path\\to\\file")))
    }

    @Test
    fun `escape round-trips mixed special chars`() {
        val input = "Dr. Smith; Jr., PhD\\BS"
        assertEquals(input, unescVCard(escVCard(input)))
    }

    @Test
    fun `escape handles empty string`() {
        assertEquals("", escVCard(""))
        assertEquals("", unescVCard(""))
    }

    @Test
    fun `structured name format`() {
        val family = "Müller"
        val given = "Hans"
        val middle = "Peter"
        val prefix = "Dr."
        val suffix = "Jr."
        val n = "${escVCard(family)};${escVCard(given)};${escVCard(middle)};${escVCard(prefix)};${escVCard(suffix)}"
        val parts = n.split(";")
        assertEquals(5, parts.size)
        assertEquals("Müller", unescVCard(parts[0]))
        assertEquals("Hans", unescVCard(parts[1]))
        assertEquals("Peter", unescVCard(parts[2]))
        assertEquals("Dr.", unescVCard(parts[3]))
        assertEquals("Jr.", unescVCard(parts[4]))
    }

    @Test
    fun `structured name with semicolons in names`() {
        val family = "O;Brien"
        val given = "Connor"
        val n = "${escVCard(family)};${escVCard(given)};;;"
        assertTrue(n.startsWith("O\\;Brien;"))
        val parts = n.split(";")
        assertEquals("O\\", parts[0])
    }

    @Test
    fun `phone type mapping round-trip`() {
        assertEquals("CELL", phoneTypeLabel(2))
        assertEquals("HOME", phoneTypeLabel(1))
        assertEquals("WORK", phoneTypeLabel(3))
        assertEquals("FAX,WORK", phoneTypeLabel(4))
        assertEquals("FAX,HOME", phoneTypeLabel(5))
        assertEquals("PAGER", phoneTypeLabel(6))
        assertEquals("PREF", phoneTypeLabel(7))
    }

    @Test
    fun `phone type parsing`() {
        assertEquals(2, parsePhoneType("TEL;TYPE=CELL"))
        assertEquals(1, parsePhoneType("TEL;TYPE=HOME"))
        assertEquals(3, parsePhoneType("TEL;TYPE=WORK"))
        assertEquals(4, parsePhoneType("TEL;TYPE=FAX,WORK"))
        assertEquals(5, parsePhoneType("TEL;TYPE=FAX,HOME"))
        assertEquals(6, parsePhoneType("TEL;TYPE=PAGER"))
        assertEquals(7, parsePhoneType("TEL;TYPE=PREF"))
    }

    @Test
    fun `email type mapping round-trip`() {
        assertEquals("HOME", emailTypeLabel(1))
        assertEquals("WORK", emailTypeLabel(2))
        assertEquals("OTHER", emailTypeLabel(3))
        assertEquals("CELL", emailTypeLabel(4))
    }

    @Test
    fun `address type mapping`() {
        assertEquals("HOME", addrTypeLabel(1))
        assertEquals("WORK", addrTypeLabel(2))
        assertEquals("OTHER", addrTypeLabel(3))
    }

    // Mirror of ContactBackupManager phone type labels
    private fun phoneTypeLabel(type: Int): String = when (type) {
        1 -> "HOME"
        3 -> "WORK"
        2 -> "CELL"
        4 -> "FAX,WORK"
        5 -> "FAX,HOME"
        6 -> "PAGER"
        7 -> "PREF"
        20 -> "OTHER"
        else -> "CELL"
    }

    private fun emailTypeLabel(type: Int): String = when (type) {
        1 -> "HOME"
        2 -> "WORK"
        3 -> "OTHER"
        4 -> "CELL"
        else -> "INTERNET"
    }

    private fun addrTypeLabel(type: Int): String = when (type) {
        1 -> "HOME"
        2 -> "WORK"
        3 -> "OTHER"
        else -> "HOME"
    }

    // Mirror of BackupViewModel phone type parser
    private fun parsePhoneType(params: String): Int = when {
        "CELL" in params || "MOBILE" in params -> 2
        "FAX" in params && "WORK" in params -> 4
        "FAX" in params && "HOME" in params -> 5
        "FAX" in params -> 4
        "PAGER" in params -> 6
        "WORK" in params -> 3
        "HOME" in params -> 1
        "PREF" in params -> 7
        else -> 2
    }
}
