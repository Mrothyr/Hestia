package net.meekorah.hestia.presentation.screens.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import net.meekorah.hestia.R
import net.meekorah.hestia.util.PreferenceManager
import net.meekorah.hestia.util.getAppVersion
import net.meekorah.hestia.domain.`interface`.IContactsRepository
import net.meekorah.hestia.domain.model.Contact
import net.meekorah.hestia.domain.model.ContactEvent
import net.meekorah.hestia.domain.model.EmailEntry
import net.meekorah.hestia.domain.model.OrganizationEntry
import net.meekorah.hestia.domain.model.PhoneNumberEntry
import net.meekorah.hestia.domain.model.PostalAddressEntry
import net.meekorah.hestia.domain.model.RelationEntry
import net.meekorah.hestia.domain.model.SettingsBackupEnvelope
import net.meekorah.hestia.domain.model.WebsiteEntry
import android.provider.ContactsContract.CommonDataKinds
import android.util.Base64
import net.meekorah.hestia.data.shadow.CompanionManager
import net.meekorah.hestia.data.shadow.ConnectorRegistry
import net.meekorah.hestia.data.backup.ContactBackupManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedReader
import java.io.StringReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter

class BackupViewModel(
    private val contactsRepo: IContactsRepository,
    private val preferenceManager: PreferenceManager,
    private val contactBackupManager: ContactBackupManager,
    private val companionManager: CompanionManager? = null
) : ViewModel() {

    data class ImportProgress(val imported: Int, val total: Int)

    private val _status = MutableStateFlow<String?>(null)
    val status = _status.asStateFlow()
    private val _contactImportProgress = MutableStateFlow<ImportProgress?>(null)
    val contactImportProgress = _contactImportProgress.asStateFlow()

    private val settingsJson = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
        isLenient = true
        coerceInputValues = true
    }

    fun exportContacts(context: Context, uri: Uri, encrypted: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                contactBackupManager.exportContacts(context, uri, forceEncrypted = encrypted)
                _status.value = if (encrypted) {
                    context.getString(R.string.backup_encrypted_contacts_export_success)
                } else {
                    context.getString(R.string.backup_contacts_export_success)
                }
            } catch (e: Exception) {
                _status.value = context.getString(R.string.backup_export_failed, e.message)
            }
        }
    }

    fun importContacts(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val vCard = contactBackupManager.readContacts(context, uri)
                val totalContacts = Regex("(?im)^BEGIN:VCARD\\s*$").findAll(vCard).count()
                _contactImportProgress.value = ImportProgress(0, totalContacts)
                BufferedReader(StringReader(vCard)).use { reader ->
                    var currentFn = ""
                    var currentPrefix: String? = null
                    var currentGiven: String? = null
                    var currentMiddle: String? = null
                    var currentFamily: String? = null
                    var currentSuffix: String? = null
                    var currentNickname: String? = null
                    var currentNotes: String? = null
                    var currentFavorite = false
                    var currentCompanionData: String? = null
                    val currentPhones = mutableListOf<PhoneNumberEntry>()
                    val currentEmails = mutableListOf<EmailEntry>()
                    val currentAddresses = mutableListOf<PostalAddressEntry>()
                    val currentOrgs = mutableListOf<OrganizationEntry>()
                    val currentWebsites = mutableListOf<WebsiteEntry>()
                    val currentRelations = mutableListOf<RelationEntry>()
                    val currentEvents = mutableListOf<ContactEvent>()
                    val currentGroups = mutableListOf<String>()
                    var pendingOrgCompany: String? = null
                    var pendingOrgDept: String? = null

                    var importedContacts = 0

                    fun resetState() {
                        currentFn = ""; currentPrefix = null; currentGiven = null
                        currentMiddle = null; currentFamily = null; currentSuffix = null
                        currentNickname = null; currentNotes = null; currentFavorite = false
                        currentCompanionData = null
                        currentPhones.clear(); currentEmails.clear(); currentAddresses.clear()
                        currentOrgs.clear(); currentWebsites.clear(); currentRelations.clear()
                        currentEvents.clear(); currentGroups.clear()
                        pendingOrgCompany = null; pendingOrgDept = null
                    }

                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val trimmed = line!!.trim()
                        if (trimmed.equals("END:VCARD", ignoreCase = true)) {
                            if (pendingOrgCompany != null) {
                                currentOrgs.add(OrganizationEntry(pendingOrgCompany!!, department = pendingOrgDept))
                            }
                            if (currentFn.isNotEmpty() || currentPhones.isNotEmpty() || currentEmails.isNotEmpty()) {
                                val resolvedName = currentFn.ifBlank {
                                    listOfNotNull(currentGiven, currentFamily).joinToString(" ").ifBlank {
                                        currentPhones.firstOrNull()?.number ?: currentEmails.firstOrNull()?.address ?: context.getString(R.string.label_unknown)
                                    }
                                }
                                val importContact = Contact(
                                    id = "0",
                                    name = resolvedName,
                                    prefix = currentPrefix,
                                    givenName = currentGiven,
                                    middleName = currentMiddle,
                                    familyName = currentFamily,
                                    suffix = currentSuffix,
                                    nickname = currentNickname,
                                    phones = currentPhones.toList(),
                                    phoneNumbers = currentPhones.map { it.number },
                                    emailEntries = currentEmails.toList(),
                                    emails = currentEmails.map { it.address },
                                    addressEntries = currentAddresses.toList(),
                                    addresses = currentAddresses.map { it.address },
                                    organizations = currentOrgs.toList(),
                                    websites = currentWebsites.toList(),
                                    relations = currentRelations.toList(),
                                    events = currentEvents.toList(),
                                    groups = currentGroups.toList(),
                                    notes = currentNotes,
                                    isFavorite = currentFavorite
                                )
                                val (saved, savedId) = contactsRepo.saveContactWithResult(importContact)
                                if (saved && currentCompanionData != null && companionManager != null) {
                                    try {
                                        val jsonBytes = Base64.decode(currentCompanionData, Base64.NO_WRAP)
                                        val companionJson = String(jsonBytes, Charsets.UTF_8)
                                        val companionContact = Json.decodeFromString(Contact.serializer(), companionJson)
                                        val contactId = savedId ?: importContact.id
                                        companionManager.ensureCompanion(contactId, companionContact)
                                    } catch (_: Exception) { }
                                }
                                importedContacts++
                                _contactImportProgress.value = ImportProgress(importedContacts, totalContacts)
                            }
                            resetState()
                            continue
                        }
                        if (!trimmed.contains(":")) continue
                        val propPart = trimmed.substringBefore(":")
                        val propVal = trimmed.substringAfter(":").trim()
                        if (propVal.isEmpty()) continue
                        val propKey = propPart.substringBefore(";").substringAfterLast(".").uppercase()
                        val typeParams = propPart.uppercase()

                        when (propKey) {
                            "FN" -> currentFn = unescVCard(propVal)
                            "N" -> {
                                val parts = propVal.split(";")
                                currentFamily = parts.getOrNull(0)?.takeIf { it.isNotBlank() }?.let { unescVCard(it) }
                                currentGiven = parts.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { unescVCard(it) }
                                currentMiddle = parts.getOrNull(2)?.takeIf { it.isNotBlank() }?.let { unescVCard(it) }
                                currentPrefix = parts.getOrNull(3)?.takeIf { it.isNotBlank() }?.let { unescVCard(it) }
                                currentSuffix = parts.getOrNull(4)?.takeIf { it.isNotBlank() }?.let { unescVCard(it) }
                            }
                            "NICKNAME" -> currentNickname = unescVCard(propVal)
                            "TEL" -> {
                                val num = propVal.removePrefix("tel:").removePrefix("TEL:").trim()
                                if (num.isNotEmpty()) currentPhones.add(PhoneNumberEntry(num, parsePhoneType(typeParams)))
                            }
                            "EMAIL" -> {
                                val email = propVal.removePrefix("mailto:").removePrefix("MAILTO:").trim()
                                if (email.isNotEmpty()) currentEmails.add(EmailEntry(email, parseEmailType(typeParams)))
                            }
                            "ADR" -> {
                                val parts = propVal.split(";")
                                val street = parts.getOrNull(2)?.let { unescVCard(it) } ?: ""
                                val city = parts.getOrNull(3)?.let { unescVCard(it) } ?: ""
                                val region = parts.getOrNull(4)?.let { unescVCard(it) } ?: ""
                                val postcode = parts.getOrNull(5)?.let { unescVCard(it) } ?: ""
                                val country = parts.getOrNull(6)?.let { unescVCard(it) } ?: ""
                                val full = listOf(street, city, region, postcode, country).filter { it.isNotBlank() }.joinToString(", ")
                                if (full.isNotBlank()) {
                                    currentAddresses.add(PostalAddressEntry(full, parseAddrType(typeParams), street = street.ifBlank { null }, city = city.ifBlank { null }, region = region.ifBlank { null }, postcode = postcode.ifBlank { null }, country = country.ifBlank { null }))
                                }
                            }
                            "ORG" -> {
                                if (pendingOrgCompany != null) {
                                    currentOrgs.add(OrganizationEntry(pendingOrgCompany!!, department = pendingOrgDept))
                                }
                                val orgParts = propVal.split(";")
                                pendingOrgCompany = unescVCard(orgParts[0])
                                pendingOrgDept = orgParts.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { unescVCard(it) }
                            }
                            "TITLE" -> {
                                if (pendingOrgCompany != null) {
                                    currentOrgs.add(OrganizationEntry(pendingOrgCompany!!, title = unescVCard(propVal), department = pendingOrgDept))
                                    pendingOrgCompany = null; pendingOrgDept = null
                                }
                            }
                            "URL" -> currentWebsites.add(WebsiteEntry(propVal))
                            "BDAY" -> currentEvents.add(ContactEvent(CommonDataKinds.Event.TYPE_BIRTHDAY, null, propVal))
                            "ANNIVERSARY" -> currentEvents.add(ContactEvent(CommonDataKinds.Event.TYPE_ANNIVERSARY, null, propVal))
                            "X-HESTIA-EVENT" -> {
                                val eventType = Regex("TYPE=(\\d+)").find(typeParams)?.groupValues?.get(1)?.toIntOrNull() ?: CommonDataKinds.Event.TYPE_OTHER
                                currentEvents.add(ContactEvent(eventType, null, propVal))
                            }
                            "X-HESTIA-RELATION" -> {
                                currentRelations.add(RelationEntry(unescVCard(propVal), parseRelationType(typeParams)))
                            }
                            "CATEGORIES" -> currentGroups.addAll(propVal.split(",").map { unescVCard(it.trim()) }.filter { it.isNotBlank() })
                            "NOTE" -> currentNotes = unescVCard(propVal).replace("\\n", "\n")
                            "X-HESTIA-COMPANION-DATA" -> currentCompanionData = propVal
                            "X-HESTIA-FAVORITE" -> currentFavorite = propVal.equals("true", ignoreCase = true)
                        }
                    }
                }
                _status.value = context.getString(R.string.backup_contacts_import_success)
            } catch (e: Exception) {
                _status.value = context.getString(R.string.backup_import_failed, e.message)
            } finally {
                _contactImportProgress.value = null
            }
        }
    }

    private fun unescVCard(s: String): String =
        s.replace("\\;", ";").replace("\\,", ",").replace("\\\\", "\\")

    private fun parsePhoneType(params: String): Int = when {
        "CELL" in params || "MOBILE" in params -> CommonDataKinds.Phone.TYPE_MOBILE
        "FAX" in params && "WORK" in params -> CommonDataKinds.Phone.TYPE_FAX_WORK
        "FAX" in params && "HOME" in params -> CommonDataKinds.Phone.TYPE_FAX_HOME
        "FAX" in params -> CommonDataKinds.Phone.TYPE_FAX_WORK
        "PAGER" in params -> CommonDataKinds.Phone.TYPE_PAGER
        "WORK" in params -> CommonDataKinds.Phone.TYPE_WORK
        "HOME" in params -> CommonDataKinds.Phone.TYPE_HOME
        "PREF" in params -> CommonDataKinds.Phone.TYPE_MAIN
        else -> CommonDataKinds.Phone.TYPE_MOBILE
    }

    private fun parseEmailType(params: String): Int = when {
        "WORK" in params -> CommonDataKinds.Email.TYPE_WORK
        "HOME" in params -> CommonDataKinds.Email.TYPE_HOME
        "CELL" in params -> CommonDataKinds.Email.TYPE_MOBILE
        else -> CommonDataKinds.Email.TYPE_OTHER
    }

    private fun parseAddrType(params: String): Int = when {
        "WORK" in params -> CommonDataKinds.StructuredPostal.TYPE_WORK
        "HOME" in params -> CommonDataKinds.StructuredPostal.TYPE_HOME
        else -> CommonDataKinds.StructuredPostal.TYPE_OTHER
    }

    private fun parseRelationType(params: String): Int = when {
        "SPOUSE" in params -> CommonDataKinds.Relation.TYPE_SPOUSE
        "CHILD" in params -> CommonDataKinds.Relation.TYPE_CHILD
        "MOTHER" in params -> CommonDataKinds.Relation.TYPE_MOTHER
        "FATHER" in params -> CommonDataKinds.Relation.TYPE_FATHER
        "PARENT" in params -> CommonDataKinds.Relation.TYPE_PARENT
        "BROTHER" in params -> CommonDataKinds.Relation.TYPE_BROTHER
        "SISTER" in params -> CommonDataKinds.Relation.TYPE_SISTER
        "FRIEND" in params -> CommonDataKinds.Relation.TYPE_FRIEND
        "RELATIVE" in params -> CommonDataKinds.Relation.TYPE_RELATIVE
        "MANAGER" in params -> CommonDataKinds.Relation.TYPE_MANAGER
        "ASSISTANT" in params -> CommonDataKinds.Relation.TYPE_ASSISTANT
        "PARTNER" in params -> CommonDataKinds.Relation.TYPE_PARTNER
        "DOMESTIC-PARTNER" in params -> CommonDataKinds.Relation.TYPE_DOMESTIC_PARTNER
        "REFERRED-BY" in params -> CommonDataKinds.Relation.TYPE_REFERRED_BY
        else -> CommonDataKinds.Relation.TYPE_FRIEND
    }

    fun exportAppSettings(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val (versionName, versionCode) = getAppVersion(context)
                val backup = preferenceManager.getAllExportableSettings(versionName, versionCode)
                val jsonString = settingsJson.encodeToString(backup)
                context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                    OutputStreamWriter(outputStream, Charsets.UTF_8).use { writer ->
                        writer.write(jsonString)
                    }
                }
                _status.value = context.getString(R.string.backup_settings_export_success)
            } catch (e: Exception) {
                _status.value = context.getString(R.string.backup_export_failed, e.message ?: e.javaClass.simpleName)
            }
        }
    }

    fun importAppSettings(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val jsonString = context.contentResolver.openInputStream(uri)?.use { inputStream ->
                    BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8)).readText()
                } ?: throw IllegalArgumentException(context.getString(R.string.backup_error_read_file))

                val backup = settingsJson.decodeFromString<SettingsBackupEnvelope>(jsonString)
                val count = preferenceManager.restoreSettings(backup)
                _status.value = context.getString(R.string.backup_settings_import_success)
            } catch (e: Exception) {
                _status.value = context.getString(R.string.backup_import_failed, e.message ?: e.javaClass.simpleName)
            }
        }
    }

    fun clearStatus() {
        _status.value = null
    }
}
