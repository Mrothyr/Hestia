package net.meekorah.hestia.data.shadow

import net.meekorah.hestia.domain.model.Contact
import org.junit.Assert.*
import org.junit.Test

class ConnectorRegistryTest {

    @Test
    fun `exchange accounts need companion`() {
        assertTrue(ConnectorRegistry.needsCompanion("com.microsoft.exchange"))
        assertTrue(ConnectorRegistry.needsCompanion("com.microsoft.office.outlook"))
        assertTrue(ConnectorRegistry.needsCompanion("com.android.exchange"))
        assertTrue(ConnectorRegistry.needsCompanion("com.samsung.android.exchange"))
    }

    @Test
    fun `google accounts do not need companion`() {
        assertFalse(ConnectorRegistry.needsCompanion("com.google"))
    }

    @Test
    fun `carddav accounts do not need companion`() {
        assertFalse(ConnectorRegistry.needsCompanion("at.bitfire.davdroid"))
        assertFalse(ConnectorRegistry.needsCompanion("com.decsync.contacts"))
    }

    @Test
    fun `local accounts do not need companion`() {
        assertFalse(ConnectorRegistry.needsCompanion("com.android.contacts"))
        assertFalse(ConnectorRegistry.needsCompanion("phone"))
        assertFalse(ConnectorRegistry.needsCompanion("local-phone"))
    }

    @Test
    fun `null or blank account type does not need companion`() {
        assertFalse(ConnectorRegistry.needsCompanion(null))
        assertFalse(ConnectorRegistry.needsCompanion(""))
        assertFalse(ConnectorRegistry.needsCompanion("   "))
    }

    @Test
    fun `unknown account type defaults to no companion`() {
        assertFalse(ConnectorRegistry.needsCompanion("com.unknown.sync"))
    }

    @Test
    fun `fuzzy match works for substring`() {
        assertTrue(ConnectorRegistry.needsCompanion("com.vendor.com.microsoft.exchange.adapter"))
    }

    @Test
    fun `getProfile returns correct labels`() {
        assertEquals("Exchange", ConnectorRegistry.getProfile("com.microsoft.exchange").label)
        assertEquals("Google", ConnectorRegistry.getProfile("com.google").label)
        assertEquals("DAVx⁵", ConnectorRegistry.getProfile("at.bitfire.davdroid").label)
    }

    @Test
    fun `getProfile for unknown returns account type as label`() {
        assertEquals("com.custom.sync", ConnectorRegistry.getProfile("com.custom.sync").label)
    }

    @Test
    fun `getProfile for null returns Unknown`() {
        assertEquals(Contact.SENTINEL_UNKNOWN, ConnectorRegistry.getProfile(null).label)
    }
}
