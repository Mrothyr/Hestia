package net.meekorah.hestia.presentation.screens.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import net.meekorah.hestia.R
import net.meekorah.hestia.util.PreferenceManager
import net.meekorah.hestia.util.QrCodeUtils
import net.meekorah.hestia.util.getAppVersion
import net.meekorah.hestia.domain.`interface`.IContactsRepository
import net.meekorah.hestia.domain.model.Contact
import net.meekorah.hestia.domain.model.SettingsBackupEnvelope
import android.util.Base64
import net.meekorah.hestia.data.shadow.CompanionManager
import net.meekorah.hestia.data.backup.ContactBackupManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedReader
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
                val parsed = QrCodeUtils.parseAllVCardsWithMeta(vCard)
                _contactImportProgress.value = ImportProgress(0, parsed.size)

                var importedContacts = 0
                for (result in parsed) {
                    val (saved, savedId) = contactsRepo.saveContactWithResult(result.contact)
                    if (saved && result.companionData != null && companionManager != null) {
                        try {
                            val jsonBytes = Base64.decode(result.companionData, Base64.NO_WRAP)
                            val companionJson = String(jsonBytes, Charsets.UTF_8)
                            val companionContact = Json.decodeFromString(Contact.serializer(), companionJson)
                            val contactId = savedId ?: result.contact.id
                            companionManager.ensureCompanion(contactId, companionContact)
                        } catch (_: Exception) { }
                    }
                    importedContacts++
                    _contactImportProgress.value = ImportProgress(importedContacts, parsed.size)
                }
                _status.value = context.getString(R.string.backup_contacts_import_success)
            } catch (e: Exception) {
                _status.value = context.getString(R.string.backup_import_failed, e.message)
            } finally {
                _contactImportProgress.value = null
            }
        }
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
