package net.meekorah.hestia.data.shadow

import net.meekorah.hestia.domain.model.Contact
import org.junit.Assert.*
import org.junit.Test

class ShadowContactTest {

    @Test
    fun `default claimants is empty`() {
        val sc = ShadowContact(
            rawContactId = 1L,
            contact = Contact(id = "1", name = "Test")
        )
        assertTrue(sc.claimants.isEmpty())
    }

    @Test
    fun `claimants can be set`() {
        val sc = ShadowContact(
            rawContactId = 1L,
            contact = Contact(id = "1", name = "Test"),
            claimants = setOf("net.meekorah.hestia", "com.other.app")
        )
        assertEquals(2, sc.claimants.size)
        assertTrue("net.meekorah.hestia" in sc.claimants)
        assertTrue("com.other.app" in sc.claimants)
    }

    @Test
    fun `default tags is empty`() {
        val sc = ShadowContact(
            rawContactId = 1L,
            contact = Contact(id = "1", name = "Test")
        )
        assertTrue(sc.tags.isEmpty())
    }

    @Test
    fun `metadata defaults to empty`() {
        val sc = ShadowContact(
            rawContactId = 1L,
            contact = Contact(id = "1", name = "Test")
        )
        assertTrue(sc.metadata.isEmpty())
    }

    @Test
    fun `createdAt parsed from metadata`() {
        val ts = System.currentTimeMillis()
        val sc = ShadowContact(
            rawContactId = 1L,
            contact = Contact(id = "1", name = "Test"),
            createdAt = ts
        )
        assertEquals(ts, sc.createdAt)
    }

    @Test
    fun `copy preserves claimants`() {
        val sc = ShadowContact(
            rawContactId = 1L,
            contact = Contact(id = "1", name = "Test"),
            claimants = setOf("app.one")
        )
        val copy = sc.copy(tags = listOf("hestia.trash"))
        assertEquals(setOf("app.one"), copy.claimants)
        assertEquals(listOf("hestia.trash"), copy.tags)
    }
}
