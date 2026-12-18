package net.meekorah.hestia.util

import android.content.Context
import android.content.SharedPreferences
import net.meekorah.hestia.domain.model.SettingsBackupEnvelope
import net.meekorah.hestia.domain.model.SettingsData
import net.meekorah.hestia.domain.model.WebCommunity
import net.meekorah.hestia.domain.label.LabelSource
import net.meekorah.hestia.domain.label.SourceFilterMode
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Serializable
data class TagOverride(
    val displayName: String? = null,
    val hidden: Boolean = false
)

@Serializable
data class ProfileSyncState(
    val contentHash: String,
    val lastSyncedAt: Long
)

class PreferenceManager(context: Context) {
    private val prefs: SharedPreferences = run {
        val deviceContext = context.createDeviceProtectedStorageContext()
        deviceContext.moveSharedPreferencesFrom(context, "hestia_prefs")
        deviceContext.getSharedPreferences("hestia_prefs", Context.MODE_PRIVATE)
    }

    val settingsChanged: StateFlow<Int> = _globalSettingsChanged.asStateFlow()
    val viewTrackingVersion: StateFlow<Int> = _viewTrackingVersion.asStateFlow()

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key != KEY_LAST_SELECTED_TAB && key != KEY_SETTINGS_HISTORY) {
            _globalSettingsChanged.value += 1
        }
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun notifySettingsChanged() {
        _globalSettingsChanged.value += 1
    }

    // ── Base getter/setter methods ──────────────────────────────────────

    fun getBoolean(key: String, defaultValue: Boolean): Boolean {
        return try {
            prefs.getBoolean(key, defaultValue)
        } catch (e: Exception) {
            defaultValue
        }
    }

    fun setBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
        notifySettingsChanged()
    }

    fun getLong(key: String, defaultValue: Long): Long =
        try {
            prefs.getLong(key, defaultValue)
        } catch (e: Exception) {
            defaultValue
        }

    fun setLong(key: String, value: Long) {
        prefs.edit().putLong(key, value).apply()
        notifySettingsChanged()
    }

    fun getString(key: String, defaultValue: String?): String? {
        return try {
            prefs.getString(key, defaultValue)
        } catch (e: Exception) {
            defaultValue
        }
    }

    fun setString(key: String, value: String?) {
        prefs.edit().putString(key, value).apply()
        notifySettingsChanged()
    }

    fun getInt(key: String, defaultValue: Int): Int {
        return try {
            prefs.getInt(key, defaultValue)
        } catch (e: Exception) {
            defaultValue
        }
    }

    fun setInt(key: String, value: Int) {
        prefs.edit().putInt(key, value).apply()
        notifySettingsChanged()
    }

    fun getFloat(key: String, defaultValue: Float): Float {
        return try {
            prefs.getFloat(key, defaultValue)
        } catch (e: Exception) {
            defaultValue
        }
    }

    fun setFloat(key: String, value: Float) {
        prefs.edit().putFloat(key, value).apply()
        notifySettingsChanged()
    }

    // ── Per-contact methods ─────────────────────────────────────────────

    fun setLastUsedNumber(contactId: String, number: String) {
        prefs.edit().putString("last_used_number_$contactId", number).apply()
    }

    fun getLastUsedNumber(contactId: String): String? {
        return prefs.getString("last_used_number_$contactId", null)
    }

    fun setFavoriteNumber(contactId: String, number: String?) {
        prefs.edit().putString("favorite_number_$contactId", number).apply()
    }

    fun getFavoriteNumber(contactId: String): String? {
        return prefs.getString("favorite_number_$contactId", null)
    }

    fun recordContactView(contactId: String) {
        val now = System.currentTimeMillis()
        prefs.edit()
            .putLong("contact_last_viewed_$contactId", now)
            .putInt("contact_view_count_$contactId", getContactViewCount(contactId) + 1)
            .apply()
        _viewTrackingVersion.value += 1
    }

    fun getContactLastViewed(contactId: String): Long =
        prefs.getLong("contact_last_viewed_$contactId", 0L)

    fun getContactViewCount(contactId: String): Int =
        prefs.getInt("contact_view_count_$contactId", 0)

    fun getQrDefaultFields(): Set<VCardField> {
        val stored = prefs.getString("qr_default_fields", null)
            ?: return VCardField.entries.toSet()
        return stored.split(",").mapNotNull { key ->
            VCardField.entries.find { it.key == key }
        }.toSet()
    }

    fun setQrDefaultFields(fields: Set<VCardField>) {
        prefs.edit()
            .putString("qr_default_fields", fields.joinToString(",") { it.key })
            .apply()
    }

    fun setFavoriteEmail(contactId: String, email: String?) {
        prefs.edit().putString("favorite_email_$contactId", email).apply()
    }

    fun getFavoriteEmail(contactId: String): String? {
        return prefs.getString("favorite_email_$contactId", null)
    }

    fun getFavoritesOrder(): List<String> {
        val orderStr = getString(KEY_FAVORITES_ORDER, null) ?: return emptyList()
        return orderStr.split(",").filter { it.isNotEmpty() }
    }

    fun setFavoritesOrder(order: List<String>) {
        setString(KEY_FAVORITES_ORDER, order.joinToString(","))
    }

    fun isFavoritesViewAsGrid(): Boolean {
        return getBoolean(KEY_FAVORITES_VIEW_AS_GRID, true)
    }

    fun setFavoritesViewAsGrid(isGrid: Boolean) {
        setBoolean(KEY_FAVORITES_VIEW_AS_GRID, isGrid)
    }

    fun getVisibleAccounts(): Set<String>? {
        val str = getString(KEY_VISIBLE_ACCOUNTS, null) ?: return null
        return str.split(",").filter { it.isNotEmpty() }.toSet()
    }

    fun setVisibleAccounts(accounts: Set<String>) {
        setString(KEY_VISIBLE_ACCOUNTS, accounts.joinToString(","))
    }


    // ── Contact preferred SIM ───────────────────────────────────────────

    fun setFavoriteSim(contactId: String, simHandle: String?) {
        prefs.edit()
            .putString("favorite_sim_$contactId", simHandle)
            .putString("contact_default_sim_$contactId", simHandle)
            .apply()
    }

    fun getFavoriteSim(contactId: String): String? {
        return prefs.getString("contact_default_sim_$contactId", null)
            ?: prefs.getString("favorite_sim_$contactId", null)
    }

    fun setDefaultSimForContact(contactId: String, simHandle: String?) {
        setFavoriteSim(contactId, simHandle)
    }

    fun getDefaultSimForContact(contactId: String): String? {
        return getFavoriteSim(contactId)
    }

    // ── Contact backup/encryption settings ──────────────────────────────

    fun isContactBackupEncryptionEnabled(): Boolean = getBoolean(KEY_CONTACT_BACKUP_ENCRYPTION, false)
    fun setContactBackupEncryptionEnabled(enabled: Boolean) = setBoolean(KEY_CONTACT_BACKUP_ENCRYPTION, enabled)
    fun isAutoBackupEncryptionEnabled(): Boolean = getBoolean(KEY_CONTACT_AUTO_BACKUP_ENCRYPTION, false)
    fun setAutoBackupEncryptionEnabled(enabled: Boolean) = setBoolean(KEY_CONTACT_AUTO_BACKUP_ENCRYPTION, enabled)
    fun getContactBackupPassword(): String = getString(KEY_CONTACT_BACKUP_PASSWORD, "") ?: ""
    fun setContactBackupPassword(password: String) = setString(KEY_CONTACT_BACKUP_PASSWORD, password)
    fun isContactAutoExportEnabled(): Boolean = getBoolean(KEY_CONTACT_AUTO_EXPORT, false)
    fun setContactAutoExportEnabled(enabled: Boolean) = setBoolean(KEY_CONTACT_AUTO_EXPORT, enabled)
    fun getContactBackupDirectoryUri(): String? = getString(KEY_CONTACT_BACKUP_DIRECTORY_URI, null)
    fun setContactBackupDirectoryUri(uri: String?) = setString(KEY_CONTACT_BACKUP_DIRECTORY_URI, uri)
    fun getContactBackupRetentionCount(): Int =
        getInt(KEY_CONTACT_BACKUP_RETENTION_COUNT, CONTACT_BACKUP_RETENTION_DEFAULT).coerceIn(1, 5)
    fun setContactBackupRetentionCount(count: Int) =
        setInt(KEY_CONTACT_BACKUP_RETENTION_COUNT, count.coerceIn(1, 5))

    // ── Contacts view mode ─────────────────────────────────────────────

    fun getContactsViewMode(): Int = getInt(KEY_CONTACTS_VIEW_MODE, 0)
    fun setContactsViewMode(mode: Int) = setInt(KEY_CONTACTS_VIEW_MODE, mode)

    // ── Contact display settings ────────────────────────────────────────

    fun isContactsTrashEnabled(): Boolean = getBoolean(KEY_CONTACTS_TRASH_ENABLED, true)
    fun setContactsTrashEnabled(enabled: Boolean) = setBoolean(KEY_CONTACTS_TRASH_ENABLED, enabled)

    fun isShowContactSectionHeaders(): Boolean = getBoolean(KEY_SHOW_CONTACT_SECTION_HEADERS, true)
    fun setShowContactSectionHeaders(enabled: Boolean) {
        setBoolean(KEY_SHOW_CONTACT_SECTION_HEADERS, enabled)
    }

    fun isShowCountryCodeEnabled(): Boolean = getBoolean(KEY_SHOW_COUNTRY_CODE, true)
    fun setShowCountryCodeEnabled(enabled: Boolean) {
        setBoolean(KEY_SHOW_COUNTRY_CODE, enabled)
    }

    fun isPhoneNormalizationEnabled(): Boolean = getBoolean(KEY_PHONE_NORMALIZATION_ENABLED, false)
    fun setPhoneNormalizationEnabled(enabled: Boolean) {
        setBoolean(KEY_PHONE_NORMALIZATION_ENABLED, enabled)
    }

    fun isTagFilteringEnabled(): Boolean = getBoolean(KEY_TAG_FILTERING_ENABLED, true)
    fun setTagFilteringEnabled(enabled: Boolean) = setBoolean(KEY_TAG_FILTERING_ENABLED, enabled)

    fun isContactManagementCardEnabled(): Boolean = getBoolean(KEY_SHOW_CONTACT_MANAGEMENT_CARD, true)
    fun setContactManagementCardEnabled(enabled: Boolean) = setBoolean(KEY_SHOW_CONTACT_MANAGEMENT_CARD, enabled)

    fun getSelectedAppIcon(): String = getString(KEY_SELECTED_APP_ICON, "default") ?: "default"
    fun setSelectedAppIcon(iconName: String) = setString(KEY_SELECTED_APP_ICON, iconName)

    // ── Font scale ──────────────────────────────────────────────────────

    fun getFontScale(): Float {
        if (prefs.contains(KEY_FONT_SCALE)) {
            return getFloat(KEY_FONT_SCALE, DEFAULT_FONT_SCALE).coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE)
        }
        return when (getInt(KEY_FONT_SIZE, FONT_SIZE_MEDIUM)) {
            FONT_SIZE_SMALL -> 0.90f
            FONT_SIZE_LARGE -> 1.12f
            else -> 1.0f
        }
    }

    fun setFontScale(scale: Float) {
        val clamped = scale.coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE)
        setFloat(KEY_FONT_SCALE, clamped)
        val legacy = when {
            clamped <= 0.92f -> FONT_SIZE_SMALL
            clamped >= 1.08f -> FONT_SIZE_LARGE
            else -> FONT_SIZE_MEDIUM
        }
        setInt(KEY_FONT_SIZE, legacy)
    }

    // ── Own profile sync ────────────────────────────────────────────────

    fun isOwnProfileSyncEnabled(): Boolean = getBoolean(KEY_OWN_PROFILE_SYNC_ENABLED, true)
    fun setOwnProfileSyncEnabled(enabled: Boolean) = setBoolean(KEY_OWN_PROFILE_SYNC_ENABLED, enabled)

    fun getOwnProfileContactId(): String? = getString(KEY_OWN_PROFILE_CONTACT_ID, null)
    fun setOwnProfileContactId(contactId: String?) = setString(KEY_OWN_PROFILE_CONTACT_ID, contactId)

    fun getProfileSyncStates(): Map<String, ProfileSyncState> {
        val json = getString(KEY_PROFILE_SYNC_STATE, null) ?: return emptyMap()
        return try {
            Json.decodeFromString<Map<String, ProfileSyncState>>(json)
        } catch (e: Exception) {
            emptyMap()
        }
    }

    fun setProfileSyncState(sourceKey: String, contentHash: String) {
        val states = getProfileSyncStates().toMutableMap()
        states[sourceKey] = ProfileSyncState(contentHash, System.currentTimeMillis())
        setString(KEY_PROFILE_SYNC_STATE, Json.encodeToString(states))
    }

    // ── Predictive back ─────────────────────────────────────────────────

    fun isPredictiveBackEnabled(): Boolean = getBoolean(KEY_PREDICTIVE_BACK_ENABLED, true)
    fun setPredictiveBackEnabled(enabled: Boolean) = setBoolean(KEY_PREDICTIVE_BACK_ENABLED, enabled)

    // ── Label group sync ────────────────────────────────────────────────

    fun isLabelGroupSyncEnabled(): Boolean = getBoolean(KEY_LABEL_GROUP_SYNC_ENABLED, false)
    fun setLabelGroupSyncEnabled(enabled: Boolean) = setBoolean(KEY_LABEL_GROUP_SYNC_ENABLED, enabled)

    fun isLabelSyncWithoutPrefix(): Boolean = getBoolean(KEY_LABEL_SYNC_WITHOUT_PREFIX, false)
    fun setLabelSyncWithoutPrefix(enabled: Boolean) = setBoolean(KEY_LABEL_SYNC_WITHOUT_PREFIX, enabled)

    // ── Persistent tag filter ────────────────────────────────────────────

    fun getPersistentTagIncludeIds(): Set<String> {
        val raw = getString(KEY_PERSISTENT_TAG_INCLUDE_IDS, null)
        if (raw.isNullOrBlank()) return emptySet()
        return try { Json.decodeFromString<Set<String>>(raw) } catch (_: Exception) { emptySet() }
    }
    fun setPersistentTagIncludeIds(ids: Set<String>) {
        setString(KEY_PERSISTENT_TAG_INCLUDE_IDS, Json.encodeToString(ids))
    }

    fun getPersistentTagExcludeIds(): Set<String> {
        val raw = getString(KEY_PERSISTENT_TAG_EXCLUDE_IDS, null)
        if (raw.isNullOrBlank()) return emptySet()
        return try { Json.decodeFromString<Set<String>>(raw) } catch (_: Exception) { emptySet() }
    }
    fun setPersistentTagExcludeIds(ids: Set<String>) {
        setString(KEY_PERSISTENT_TAG_EXCLUDE_IDS, Json.encodeToString(ids))
    }

    fun getSyncedLabelNames(): Set<String> {
        val raw = getString(KEY_SYNCED_LABEL_NAMES, null)
        if (raw.isNullOrBlank()) return emptySet()
        return try {
            Json.decodeFromString<Set<String>>(raw)
        } catch (_: Exception) {
            emptySet()
        }
    }

    fun setSyncedLabelNames(names: Set<String>) {
        setString(KEY_SYNCED_LABEL_NAMES, Json.encodeToString(names))
    }

    // ── Tag overrides ────────────────────────────────────────────────────

    fun getTagOverrides(): Map<String, TagOverride> {
        val raw = getString(KEY_TAG_OVERRIDES, null)
        if (raw.isNullOrBlank()) return emptyMap()
        return try {
            Json.decodeFromString<Map<String, TagOverride>>(raw)
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun setTagOverrides(overrides: Map<String, TagOverride>) {
        setString(KEY_TAG_OVERRIDES, Json.encodeToString(overrides))
    }

    fun setTagOverride(tagId: String, override: TagOverride) {
        val current = getTagOverrides().toMutableMap()
        current[tagId] = override
        setTagOverrides(current)
    }

    // ── Tag source filter modes ─────────────────────────────────────────

    private val defaultSourceFilterModes = mapOf(
        LabelSource.CITY to SourceFilterMode.OR,
        LabelSource.COUNTRY to SourceFilterMode.OR,
        LabelSource.ACCOUNT to SourceFilterMode.OR,
        LabelSource.COMMUNITY to SourceFilterMode.OR,
        LabelSource.ORGANIZATION to SourceFilterMode.OR,
        LabelSource.MESSENGER to SourceFilterMode.OR,
        LabelSource.GROUP to SourceFilterMode.AND
    )

    fun getSourceFilterModes(): Map<LabelSource, SourceFilterMode> {
        val raw = getString(KEY_TAG_SOURCE_FILTER_MODES, null)
        if (raw.isNullOrBlank()) return defaultSourceFilterModes
        return try {
            val stored = Json.decodeFromString<Map<String, String>>(raw)
            defaultSourceFilterModes.toMutableMap().also { result ->
                stored.forEach { (key, value) ->
                    try {
                        result[LabelSource.valueOf(key)] = SourceFilterMode.valueOf(value)
                    } catch (_: Exception) {}
                }
            }
        } catch (_: Exception) {
            defaultSourceFilterModes
        }
    }

    fun setSourceFilterModes(modes: Map<LabelSource, SourceFilterMode>) {
        val serializable = modes.map { (k, v) -> k.name to v.name }.toMap()
        setString(KEY_TAG_SOURCE_FILTER_MODES, Json.encodeToString(serializable))
    }

    fun setSourceFilterMode(source: LabelSource, mode: SourceFilterMode) {
        val current = getSourceFilterModes().toMutableMap()
        current[source] = mode
        setSourceFilterModes(current)
    }

    // ── Web Communities ──────────────────────────────────────────────────

    fun isShowCommunityScreenName(): Boolean = getBoolean(KEY_SHOW_COMMUNITY_SCREENNAME, false)
    fun setShowCommunityScreenName(enabled: Boolean) = setBoolean(KEY_SHOW_COMMUNITY_SCREENNAME, enabled)

    fun getSocialAppsDisplayMode(): Int = getInt(KEY_SOCIAL_APPS_DISPLAY_MODE, 0)
    fun setSocialAppsDisplayMode(mode: Int) = setInt(KEY_SOCIAL_APPS_DISPLAY_MODE, mode)

    // ── Default start tab ────────────────────────────────────────
    fun getDefaultStartTab(): Int = getInt(KEY_DEFAULT_START_TAB, 0)
    fun setDefaultStartTab(tab: Int) = setInt(KEY_DEFAULT_START_TAB, tab)

    fun getWebCommunities(): List<WebCommunity> {
        val raw = getString(KEY_WEB_COMMUNITIES, null)
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            Json.decodeFromString<List<WebCommunity>>(raw)
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun setWebCommunities(communities: List<WebCommunity>) {
        setString(KEY_WEB_COMMUNITIES, Json.encodeToString(communities))
    }

    // ── Settings history ────────────────────────────────────────────────

    fun getSettingsHistory(): List<String> {
        val raw = getString(KEY_SETTINGS_HISTORY, "") ?: ""
        if (raw.isBlank()) return emptyList()
        return raw.split("|::|").filter { it.isNotBlank() }
    }

    fun addSettingsHistory(title: String) {
        if (title.isBlank()) return
        val current = getSettingsHistory().toMutableList()
        current.remove(title)
        current.add(0, title)
        if (current.size > 8) {
            current.subList(8, current.size).clear()
        }
        setString(KEY_SETTINGS_HISTORY, current.joinToString("|::|"))
    }

    fun clearSettingsHistory() {
        setString(KEY_SETTINGS_HISTORY, "")
    }

    // ── Settings backup/restore ─────────────────────────────────────────

    fun getAllExportableSettings(appVersionName: String, appVersionCode: Long): SettingsBackupEnvelope {
        val allPrefs = try {
            prefs.all
        } catch (e: Exception) {
            emptyMap()
        }

        val booleans = getKnownDefaultBooleans().toMutableMap()
        val integers = getKnownDefaultIntegers().toMutableMap()
        val longs = mutableMapOf<String, Long>()
        val floats = getKnownDefaultFloats().toMutableMap()
        val strings = getKnownDefaultStrings().toMutableMap()
        val stringSets = getKnownDefaultStringSets().toMutableMap()

        for ((key, value) in allPrefs) {
            if (isExcludedKey(key) || value == null) continue
            when (value) {
                is Boolean -> booleans[key] = value
                is Int -> integers[key] = value
                is Long -> longs[key] = value
                is Float -> floats[key] = value
                is String -> strings[key] = value
                is Set<*> -> {
                    @Suppress("UNCHECKED_CAST")
                    val strSet = (value as? Set<String>) ?: value.mapNotNull { it?.toString() }.toSet()
                    stringSets[key] = strSet
                }
            }
        }

        return SettingsBackupEnvelope(
            app = SettingsBackupEnvelope.DEFAULT_APP_IDENTIFIER,
            backupType = SettingsBackupEnvelope.BACKUP_TYPE_SETTINGS,
            schemaVersion = SettingsBackupEnvelope.CURRENT_SCHEMA_VERSION,
            appVersion = appVersionName,
            appVersionCode = appVersionCode,
            createdAt = System.currentTimeMillis(),
            settings = SettingsData(
                booleans = booleans,
                integers = integers,
                longs = longs,
                floats = floats,
                strings = strings,
                stringSets = stringSets
            )
        )
    }

    private fun migrateSettingsData(data: SettingsData, schemaVersion: Int): SettingsData {
        var current = data
        if (schemaVersion < 1) {
            // Placeholder for pre-v1 migrations if ever needed
        }
        return current
    }

    fun restoreSettings(envelope: SettingsBackupEnvelope): Int {
        if (!envelope.app.equals(SettingsBackupEnvelope.DEFAULT_APP_IDENTIFIER, ignoreCase = true) &&
            !envelope.app.equals("Rivo", ignoreCase = true) &&
            !envelope.app.equals("Kallisto", ignoreCase = true) &&
            !envelope.app.equals("KallistoPhone", ignoreCase = true) &&
            !envelope.app.equals("HestiaContacts", ignoreCase = true)
        ) {
            throw IllegalArgumentException("Invalid backup file: not a Hestia backup")
        }
        if (envelope.backupType != SettingsBackupEnvelope.BACKUP_TYPE_SETTINGS && envelope.backupType.isNotEmpty()) {
            throw IllegalArgumentException("Invalid backup file: not a settings backup")
        }

        val data = envelope.resolvedSettings()
        val editor = prefs.edit()
        var restoredCount = 0

        val migratedData = migrateSettingsData(data, envelope.schemaVersion)
        val knownBoolKeys = getKnownDefaultBooleans().keys
        val knownIntKeys = getKnownDefaultIntegers().keys

        for ((key, value) in migratedData.booleans) {
            if (!isExcludedKey(key)) {
                editor.putBoolean(key, value)
                restoredCount++
            }
        }
        for ((key, value) in migratedData.integers) {
            if (!isExcludedKey(key)) {
                editor.putInt(key, value)
                restoredCount++
            }
        }
        for ((key, value) in migratedData.longs) {
            if (!isExcludedKey(key)) {
                if (knownIntKeys.contains(key)) {
                    editor.putInt(key, value.toInt())
                } else {
                    editor.putLong(key, value)
                }
                restoredCount++
            }
        }
        for ((key, value) in migratedData.floats) {
            if (!isExcludedKey(key)) {
                editor.putFloat(key, value)
                restoredCount++
            }
        }
        for ((key, value) in migratedData.strings) {
            if (!isExcludedKey(key)) {
                if (knownBoolKeys.contains(key) && (value.equals("true", true) || value.equals("false", true))) {
                    editor.putBoolean(key, value.toBoolean())
                } else if (knownIntKeys.contains(key) && value.toIntOrNull() != null) {
                    editor.putInt(key, value.toInt())
                } else {
                    editor.putString(key, value)
                }
                restoredCount++
            }
        }
        for ((key, value) in migratedData.stringSets) {
            if (!isExcludedKey(key)) {
                editor.putStringSet(key, value)
                restoredCount++
            }
        }

        editor.apply()
        notifySettingsChanged()
        return restoredCount
    }

    companion object {
        private val _globalSettingsChanged = MutableStateFlow(0)
        private val _viewTrackingVersion = MutableStateFlow(0)

        // ── Navigation / history ────────────────────────────────────────
        const val KEY_LAST_SELECTED_TAB = "last_selected_bottom_tab"
        const val KEY_SETTINGS_HISTORY = "settings_history"


        // ── Theme ───────────────────────────────────────────────────────
        const val KEY_DYNAMIC_COLORS = "dynamic_colors"
        const val KEY_AMOLED_MODE = "amoled_mode"
        const val KEY_THEME_MODE = "theme_mode"
        const val THEME_MODE_SYSTEM = 0
        const val THEME_MODE_LIGHT = 1
        const val THEME_MODE_DARK = 2
        const val KEY_DYNAMIC_VARIANT = "dynamic_variant"

        // ── Font family ─────────────────────────────────────────────────
        const val KEY_FONT_FAMILY = "font_family"
        const val FONT_FAMILY_SANS_SERIF = "sans_serif"
        const val FONT_FAMILY_ROBOTO = "roboto"
        const val FONT_FAMILY_UBUNTU = "ubuntu"
        const val FONT_FAMILY_SAMSUNG_ONE = "samsung_one"
        const val FONT_FAMILY_INTER = "inter"
        const val FONT_FAMILY_POPPINS = "poppins"
        const val FONT_FAMILY_SERIF = "serif"
        const val FONT_FAMILY_MONOSPACE = "monospace"
        const val FONT_FAMILY_CURSIVE = "cursive"
        const val FONT_FAMILY_CASUAL = "casual"
        const val FONT_FAMILY_CONDENSED = "sans_serif_condensed"
        const val FONT_FAMILY_LIGHT = "sans_serif_light"
        const val FONT_FAMILY_MEDIUM = "sans_serif_medium"
        const val FONT_FAMILY_BLACK = "sans_serif_black"

        val ALL_FONT_FAMILIES = listOf(
            FONT_FAMILY_SANS_SERIF,
            FONT_FAMILY_ROBOTO,
            FONT_FAMILY_UBUNTU,
            FONT_FAMILY_SAMSUNG_ONE,
            FONT_FAMILY_INTER,
            FONT_FAMILY_POPPINS,
            FONT_FAMILY_SERIF,
            FONT_FAMILY_MONOSPACE,
            FONT_FAMILY_CURSIVE,
            FONT_FAMILY_CASUAL,
            FONT_FAMILY_CONDENSED,
            FONT_FAMILY_LIGHT,
            FONT_FAMILY_MEDIUM,
            FONT_FAMILY_BLACK
        )

        // ── Font size / scale ───────────────────────────────────────────
        const val KEY_FONT_SIZE = "font_size"
        const val FONT_SIZE_SMALL = 0
        const val FONT_SIZE_MEDIUM = 1
        const val FONT_SIZE_LARGE = 2
        const val KEY_FONT_SCALE = "font_scale"
        const val DEFAULT_FONT_SCALE = 1.0f
        const val MIN_FONT_SCALE = 0.80f
        const val MAX_FONT_SCALE = 1.30f
        const val KEY_USE_SYSTEM_FONT = "use_system_font"

        // ── Avatar / list appearance ────────────────────────────────────
        const val KEY_SHOW_FIRST_LETTER = "show_first_letter"
        const val KEY_COLORFUL_AVATARS = "colorful_avatars"
        const val KEY_GRADIENT_AVATARS = "gradient_avatars"
        const val KEY_SHOW_PICTURE = "show_picture"
        const val KEY_ROUND_AVATARS = "round_avatars"
        const val KEY_SHOW_DIVIDERS = "show_dividers"
        const val KEY_SHOW_CARDS = "show_cards"
        const val KEY_AVATAR_SHAPE = "avatar_shape"
        const val KEY_CARD_ROUNDNESS = "card_roundness"
        const val KEY_HAPTIC_LIST_SCROLL = "haptic_list_scroll"

        // ── Search ──────────────────────────────────────────────────────
        const val KEY_SEARCH_MATCH_MODE = "search_match_mode"

        // ── Contacts trash ──────────────────────────────────────────────
        const val KEY_CONTACTS_TRASH_ENABLED = "contacts_trash_enabled"

        // ── Predictive back ─────────────────────────────────────────────
        const val KEY_PREDICTIVE_BACK_ENABLED = "predictive_back_gestures_enabled"

        // ── Contact section headers ─────────────────────────────────────
        const val KEY_SHOW_CONTACT_SECTION_HEADERS = "show_contact_section_headers"

        // ── Onboarding / permissions ────────────────────────────────────
        const val KEY_ONBOARDING_SHOWN = "onboarding_shown"
        const val KEY_PERMISSION_POPUP_SHOWN = "permission_popup_shown"

        // ── Account ─────────────────────────────────────────────────────
        const val KEY_LAST_USED_ACCOUNT_NAME = "last_used_account_name"
        const val KEY_LAST_USED_ACCOUNT_TYPE = "last_used_account_type"

        // ── Favorites ───────────────────────────────────────────────────
        const val KEY_FAVORITES_ORDER = "favorites_order"
        const val KEY_FAVORITES_VIEW_AS_GRID = "favorites_view_as_grid"

        // ── Contacts view mode ───────────────────────────────────────────
        const val KEY_CONTACTS_VIEW_MODE = "contacts_view_mode"

        // ── Start tab ───────────────────────────────────────────────────
        const val KEY_DEFAULT_START_TAB = "default_start_tab"

        // ── Visible accounts ────────────────────────────────────────────
        const val KEY_VISIBLE_ACCOUNTS = "visible_accounts"

        // ── Contact sort / display ──────────────────────────────────────
        const val KEY_CONTACT_SORT_ORDER = "contact_sort_order"
        const val KEY_CONTACT_DISPLAY_ORDER = "contact_display_order"

        // ── Contact backup ──────────────────────────────────────────────
        const val KEY_CONTACT_BACKUP_ENCRYPTION = "contact_backup_encryption"
        const val KEY_CONTACT_AUTO_BACKUP_ENCRYPTION = "contact_auto_backup_encryption"
        const val KEY_CONTACT_BACKUP_PASSWORD = "contact_backup_password"
        const val KEY_CONTACT_AUTO_EXPORT = "contact_auto_export"
        const val KEY_CONTACT_BACKUP_DIRECTORY_URI = "contact_backup_directory_uri"
        const val KEY_CONTACT_BACKUP_RETENTION_COUNT = "contact_backup_retention_count"
        const val CONTACT_BACKUP_RETENTION_DEFAULT = 3

        // ── Contact management ──────────────────────────────────────────
        const val KEY_WEB_COMMUNITIES = "web_communities"
        const val KEY_SHOW_CONTACT_MANAGEMENT_CARD = "show_contact_management_card"
        const val KEY_SHOW_COUNTRY_CODE = "show_country_code"
        const val KEY_PHONE_NORMALIZATION_ENABLED = "phone_normalization_enabled"
        const val KEY_SHOW_COMMUNITY_SCREENNAME = "show_community_screenname"
        const val KEY_LABEL_GROUP_SYNC_ENABLED = "label_group_sync_enabled"
        const val KEY_LABEL_SYNC_WITHOUT_PREFIX = "label_sync_without_prefix"
        const val KEY_SYNCED_LABEL_NAMES = "synced_label_names"
        const val KEY_TAG_OVERRIDES = "tag_overrides"
        const val KEY_TAG_SOURCE_FILTER_MODES = "tag_source_filter_modes"
        const val KEY_TAG_FILTERING_ENABLED = "tag_filtering_enabled"
        const val KEY_PERSISTENT_TAG_INCLUDE_IDS = "persistent_tag_include_ids"
        const val KEY_PERSISTENT_TAG_EXCLUDE_IDS = "persistent_tag_exclude_ids"
        const val KEY_SOCIAL_APPS_DISPLAY_MODE = "social_apps_display_mode"

        // ── App icon ────────────────────────────────────────────────────
        const val KEY_SELECTED_APP_ICON = "selected_app_icon"

        // ── Video app (contact video call button) ───────────────────────
        const val KEY_DEFAULT_VIDEO_APP = "default_video_call_app"

        // ── Own profile sync ─────────────────────────────────────────────
        const val KEY_OWN_PROFILE_SYNC_ENABLED = "own_profile_sync_enabled"
        const val KEY_OWN_PROFILE_CONTACT_ID = "own_profile_contact_id"
        private const val KEY_PROFILE_SYNC_STATE = "profile_sync_state"

        // ── Excluded keys for backup ────────────────────────────────────
        val EXCLUDED_KEYS = setOf(
            KEY_ONBOARDING_SHOWN,
            KEY_PERMISSION_POPUP_SHOWN,
            KEY_SETTINGS_HISTORY,
            KEY_LAST_SELECTED_TAB,
            KEY_CONTACT_BACKUP_PASSWORD,
            "oem_opt_dismissed"
        )

        fun isExcludedKey(key: String): Boolean {
            if (EXCLUDED_KEYS.contains(key)) return true
            if (key.startsWith("cache_") || key.startsWith("temp_")) return true
            return false
        }

        fun getKnownDefaultBooleans(): Map<String, Boolean> = mapOf(
            KEY_DYNAMIC_COLORS to true,
            KEY_AMOLED_MODE to false,
            KEY_SHOW_FIRST_LETTER to true,
            KEY_COLORFUL_AVATARS to false,
            KEY_GRADIENT_AVATARS to false,
            KEY_SHOW_PICTURE to true,
            KEY_ROUND_AVATARS to false,
            KEY_SHOW_DIVIDERS to true,
            KEY_CONTACTS_TRASH_ENABLED to true,
            KEY_HAPTIC_LIST_SCROLL to false,
            KEY_PREDICTIVE_BACK_ENABLED to true,
            KEY_SHOW_CARDS to true,
            KEY_SHOW_CONTACT_SECTION_HEADERS to true,
            KEY_CONTACT_BACKUP_ENCRYPTION to false,
            KEY_CONTACT_AUTO_BACKUP_ENCRYPTION to false,
            KEY_SHOW_CONTACT_MANAGEMENT_CARD to true,
            KEY_SHOW_COUNTRY_CODE to true,
            KEY_PHONE_NORMALIZATION_ENABLED to false,
            KEY_SHOW_COMMUNITY_SCREENNAME to false,
            KEY_TAG_FILTERING_ENABLED to true,
            KEY_LABEL_GROUP_SYNC_ENABLED to false,
            KEY_LABEL_SYNC_WITHOUT_PREFIX to false,
            KEY_OWN_PROFILE_SYNC_ENABLED to true
        )

        fun getKnownDefaultIntegers(): Map<String, Int> = mapOf(
            KEY_AVATAR_SHAPE to 0,
            KEY_CARD_ROUNDNESS to 24,
            KEY_SEARCH_MATCH_MODE to 0,
            KEY_CONTACT_SORT_ORDER to 0,
            KEY_CONTACT_DISPLAY_ORDER to 0,
            KEY_CONTACT_BACKUP_RETENTION_COUNT to CONTACT_BACKUP_RETENTION_DEFAULT,
            KEY_SOCIAL_APPS_DISPLAY_MODE to 0,
            KEY_DEFAULT_START_TAB to 0,
            KEY_CONTACTS_VIEW_MODE to 0
        )

        fun getKnownDefaultFloats(): Map<String, Float> = emptyMap()

        fun getKnownDefaultStrings(): Map<String, String> = mapOf(
            KEY_DEFAULT_VIDEO_APP to ""
        )

        fun getKnownDefaultStringSets(): Map<String, Set<String>> = emptyMap()
    }
}
