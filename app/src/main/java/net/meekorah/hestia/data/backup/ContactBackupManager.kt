package net.meekorah.hestia.data.backup

import android.content.Context
import android.net.Uri
import android.util.Log
import net.meekorah.hestia.R
import androidx.documentfile.provider.DocumentFile
import net.meekorah.hestia.util.PreferenceManager
import net.meekorah.hestia.domain.`interface`.IContactsRepository
import android.provider.ContactsContract.CommonDataKinds
import net.meekorah.hestia.domain.model.Contact
import net.meekorah.hestia.domain.model.PhoneNumberEntry
import net.meekorah.hestia.domain.model.EmailEntry
import net.meekorah.hestia.domain.model.PostalAddressEntry
import net.meekorah.hestia.domain.model.WebsiteEntry
import net.meekorah.hestia.domain.model.RelationEntry
import net.meekorah.hestia.domain.model.OrganizationEntry
import net.meekorah.hestia.domain.model.ContactEvent
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class ContactBackupManager(
    private val contactsRepo: IContactsRepository,
    private val preferenceManager: PreferenceManager,
    private val companionManager: net.meekorah.hestia.data.shadow.CompanionManager? = null
) {
    fun exportContacts(context: Context, uri: Uri, forceEncrypted: Boolean? = null) {
        val shouldEncrypt = forceEncrypted ?: isEncryptionEnabled()
        val bytes = buildVCard(contactsRepo.getContacts()).toByteArray(Charsets.UTF_8)
        val dataToWrite = if (shouldEncrypt) encryptBytes(context, bytes) else bytes
        context.contentResolver.openOutputStream(uri)?.use { it.write(dataToWrite) }
            ?: throw IllegalArgumentException(context.getString(R.string.backup_error_no_destination))
    }

    fun exportAutomatic(context: Context) {
        val directoryUri = preferenceManager.getContactBackupDirectoryUri()
            ?: throw IllegalStateException(context.getString(R.string.backup_error_no_folder))
        val directory = DocumentFile.fromTreeUri(context, Uri.parse(directoryUri))
            ?: throw IllegalStateException(context.getString(R.string.backup_error_folder_unavailable))
        if (!directory.canWrite()) throw IllegalStateException(context.getString(R.string.backup_error_folder_not_writable))

        val shouldEncrypt = preferenceManager.isAutoBackupEncryptionEnabled() && preferenceManager.getContactBackupPassword().isNotEmpty()
        val extension = if (shouldEncrypt) ".vcf.enc" else ".vcf"
        val fileName = "$AUTO_FILE_PREFIX${
            SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        }$extension"
        directory.findFile(LEGACY_PLAIN_NAME)?.delete()
        directory.findFile(LEGACY_ENCRYPTED_NAME)?.delete()
        val file = directory.createFile(
            if (shouldEncrypt) "application/octet-stream" else "text/vcard",
            fileName
        ) ?: throw IllegalStateException(context.getString(R.string.backup_error_create_file))
        val bytes = buildVCard(contactsRepo.getContacts()).toByteArray(Charsets.UTF_8)
        val dataToWrite = if (shouldEncrypt) encryptBytes(context, bytes) else bytes
        context.contentResolver.openOutputStream(file.uri)?.use {
            it.write(dataToWrite)
        } ?: throw IllegalStateException(context.getString(R.string.backup_error_write_file))
        pruneAutomaticBackups(directory)
    }

    fun readContacts(context: Context, uri: Uri): String {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalArgumentException(context.getString(R.string.backup_error_read_file))
        return decode(context, bytes).toString(Charsets.UTF_8)
    }

    fun isEncryptionEnabled(): Boolean = preferenceManager.isContactBackupEncryptionEnabled()

    private fun encryptBytes(context: Context, plainText: ByteArray): ByteArray {
        val password = preferenceManager.getContactBackupPassword()
        require(password.isNotEmpty()) {
            context.getString(R.string.backup_error_no_password)
        }
        val salt = ByteArray(SALT_SIZE)
        val nonce = ByteArray(NONCE_SIZE)
        SecureRandom().nextBytes(salt)
        SecureRandom().nextBytes(nonce)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, key(salt), GCMParameterSpec(TAG_SIZE_BITS, nonce))
        }
        val encrypted = cipher.doFinal(plainText)
        return ByteArrayOutputStream().apply {
            write(MAGIC)
            write(VERSION)
            write(salt)
            write(nonce)
            write(encrypted)
        }.toByteArray()
    }

    private fun decode(context: Context, bytes: ByteArray): ByteArray {
        val detectedMagic = bytes.detectMagic() ?: return bytes
        val headerSize = detectedMagic.size + 1 + SALT_SIZE + NONCE_SIZE
        if (bytes.size <= headerSize) throw IllegalArgumentException(context.getString(R.string.backup_error_read_file))
        val password = preferenceManager.getContactBackupPassword()
        if (password.isEmpty()) {
            throw IllegalArgumentException(context.getString(R.string.backup_error_enter_password))
        }
        val buffer = ByteBuffer.wrap(bytes)
        if (buffer.get(detectedMagic.size).toInt() != VERSION) {
            throw IllegalArgumentException(context.getString(R.string.backup_error_unsupported_version))
        }
        buffer.position(detectedMagic.size + 1)
        val salt = ByteArray(SALT_SIZE).also(buffer::get)
        val nonce = ByteArray(NONCE_SIZE).also(buffer::get)
        val encrypted = ByteArray(buffer.remaining()).also(buffer::get)
        return try {
            Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE, key(salt), GCMParameterSpec(TAG_SIZE_BITS, nonce))
            }.doFinal(encrypted)
        } catch (e: Exception) {
            throw IllegalArgumentException(context.getString(R.string.backup_error_wrong_password), e)
        }
    }

    private fun key(salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(
            preferenceManager.getContactBackupPassword().toCharArray(),
            salt,
            PBKDF2_ITERATIONS,
            KEY_SIZE_BITS
        )
        return try {
            SecretKeySpec(
                SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded,
                "AES"
            )
        } finally {
            spec.clearPassword()
        }
    }

    private fun buildVCard(contacts: List<Contact>): String = buildString {
        contacts.forEach { contact ->
            append("BEGIN:VCARD\nVERSION:3.0\n")
            append("FN:${escVCard(contact.name)}\n")
            append("N:${escVCard(contact.familyName ?: "")};${escVCard(contact.givenName ?: "")};${escVCard(contact.middleName ?: "")};${escVCard(contact.prefix ?: "")};${escVCard(contact.suffix ?: "")}\n")
            if (!contact.nickname.isNullOrBlank()) append("NICKNAME:${escVCard(contact.nickname)}\n")

            val phones = if (contact.phones.isNotEmpty()) contact.phones
                else contact.phoneNumbers.map { PhoneNumberEntry(it) }
            phones.forEach { append("TEL;TYPE=${phoneTypeLabel(it.type)}:${it.number}\n") }

            val emails = if (contact.emailEntries.isNotEmpty()) contact.emailEntries
                else contact.emails.map { EmailEntry(it) }
            emails.forEach { append("EMAIL;TYPE=${emailTypeLabel(it.type)}:${it.address}\n") }

            val addresses = if (contact.addressEntries.isNotEmpty()) contact.addressEntries
                else contact.addresses.map { PostalAddressEntry(it) }
            addresses.forEach { a ->
                val street = escVCard(a.street ?: "")
                val city = escVCard(a.city ?: "")
                val region = escVCard(a.region ?: "")
                val postcode = escVCard(a.postcode ?: "")
                val country = escVCard(a.country ?: "")
                append("ADR;TYPE=${addrTypeLabel(a.type)}:;;$street;$city;$region;$postcode;$country\n")
            }

            contact.organizations.filter { it.company.isNotBlank() }.forEach {
                append("ORG:${escVCard(it.company)}")
                if (!it.department.isNullOrBlank()) append(";${escVCard(it.department)}")
                append("\n")
                if (!it.title.isNullOrBlank()) append("TITLE:${escVCard(it.title)}\n")
            }

            contact.websites.filter { it.url.isNotBlank() }.forEach { append("URL:${it.url}\n") }

            contact.relations.filter { it.name.isNotBlank() }.forEach {
                append("X-HESTIA-RELATION;TYPE=${relationTypeLabel(it.type)}:${escVCard(it.name)}\n")
            }

            contact.events.forEach {
                if (it.date.isNotBlank()) {
                    when (it.type) {
                        CommonDataKinds.Event.TYPE_BIRTHDAY -> append("BDAY:${it.date}\n")
                        CommonDataKinds.Event.TYPE_ANNIVERSARY -> append("ANNIVERSARY:${it.date}\n")
                        else -> append("X-HESTIA-EVENT;TYPE=${it.type}:${it.date}\n")
                    }
                }
            }

            contact.groups.filter { it.isNotBlank() }.forEach {
                append("CATEGORIES:${escVCard(it)}\n")
            }

            if (!contact.notes.isNullOrBlank()) append("NOTE:${escVCard(contact.notes).replace("\n", "\\n")}\n")
            if (contact.isFavorite) append("X-HESTIA-FAVORITE:true\n")

            companionManager?.getCompanionContact(contact.id)?.let { companionContact ->
                append("X-HESTIA-COMPANION:true\n")
                try {
                    val json = kotlinx.serialization.json.Json.encodeToString(Contact.serializer(), companionContact)
                    val b64 = Base64.encodeToString(json.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                    append("X-HESTIA-COMPANION-DATA;ENCODING=b:$b64\n")
                } catch (e: Exception) {
                    Log.w("ContactBackupMgr", "Failed to serialize companion data for ${contact.id}", e)
                }
            }
            append("END:VCARD\n")
        }
    }

    private fun escVCard(s: String): String =
        s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,")

    private fun phoneTypeLabel(type: Int): String = when (type) {
        CommonDataKinds.Phone.TYPE_HOME -> "HOME"
        CommonDataKinds.Phone.TYPE_WORK -> "WORK"
        CommonDataKinds.Phone.TYPE_MOBILE -> "CELL"
        CommonDataKinds.Phone.TYPE_FAX_WORK -> "FAX,WORK"
        CommonDataKinds.Phone.TYPE_FAX_HOME -> "FAX,HOME"
        CommonDataKinds.Phone.TYPE_PAGER -> "PAGER"
        CommonDataKinds.Phone.TYPE_MAIN -> "PREF"
        CommonDataKinds.Phone.TYPE_OTHER -> "OTHER"
        else -> "CELL"
    }

    private fun emailTypeLabel(type: Int): String = when (type) {
        CommonDataKinds.Email.TYPE_HOME -> "HOME"
        CommonDataKinds.Email.TYPE_WORK -> "WORK"
        CommonDataKinds.Email.TYPE_OTHER -> "OTHER"
        CommonDataKinds.Email.TYPE_MOBILE -> "CELL"
        else -> "INTERNET"
    }

    private fun addrTypeLabel(type: Int): String = when (type) {
        CommonDataKinds.StructuredPostal.TYPE_HOME -> "HOME"
        CommonDataKinds.StructuredPostal.TYPE_WORK -> "WORK"
        CommonDataKinds.StructuredPostal.TYPE_OTHER -> "OTHER"
        else -> "HOME"
    }

    private fun relationTypeLabel(type: Int): String = when (type) {
        CommonDataKinds.Relation.TYPE_ASSISTANT -> "ASSISTANT"
        CommonDataKinds.Relation.TYPE_BROTHER -> "BROTHER"
        CommonDataKinds.Relation.TYPE_CHILD -> "CHILD"
        CommonDataKinds.Relation.TYPE_DOMESTIC_PARTNER -> "DOMESTIC-PARTNER"
        CommonDataKinds.Relation.TYPE_FATHER -> "FATHER"
        CommonDataKinds.Relation.TYPE_FRIEND -> "FRIEND"
        CommonDataKinds.Relation.TYPE_MANAGER -> "MANAGER"
        CommonDataKinds.Relation.TYPE_MOTHER -> "MOTHER"
        CommonDataKinds.Relation.TYPE_PARENT -> "PARENT"
        CommonDataKinds.Relation.TYPE_PARTNER -> "PARTNER"
        CommonDataKinds.Relation.TYPE_REFERRED_BY -> "REFERRED-BY"
        CommonDataKinds.Relation.TYPE_RELATIVE -> "RELATIVE"
        CommonDataKinds.Relation.TYPE_SISTER -> "SISTER"
        CommonDataKinds.Relation.TYPE_SPOUSE -> "SPOUSE"
        else -> "OTHER"
    }

    private fun pruneAutomaticBackups(directory: DocumentFile) {
        val retentionCount = preferenceManager.getContactBackupRetentionCount()
        val backups = directory.listFiles()
            .filter { it.name?.startsWith(AUTO_FILE_PREFIX) == true }
            .sortedByDescending { it.name }
        backups.drop(retentionCount).forEach { it.delete() }
    }

    private fun ByteArray.detectMagic(): ByteArray? = when {
        size >= MAGIC.size + 1 && copyOfRange(0, MAGIC.size).contentEquals(MAGIC) -> MAGIC
        size >= KALLISTO_MAGIC.size + 1 && copyOfRange(0, KALLISTO_MAGIC.size).contentEquals(KALLISTO_MAGIC) -> KALLISTO_MAGIC
        size >= LEGACY_MAGIC.size + 1 && copyOfRange(0, LEGACY_MAGIC.size).contentEquals(LEGACY_MAGIC) -> LEGACY_MAGIC
        else -> null
    }

    companion object {
        private val MAGIC = "HESTIA-VCF".toByteArray(Charsets.US_ASCII)
        private val KALLISTO_MAGIC = "KALLISTO-VCF".toByteArray(Charsets.US_ASCII)
        private val LEGACY_MAGIC = "RIVO-VCF".toByteArray(Charsets.US_ASCII)
        private const val VERSION: Int = 1
        private const val SALT_SIZE = 16
        private const val NONCE_SIZE = 12
        private const val TAG_SIZE_BITS = 128
        private const val KEY_SIZE_BITS = 256
        private const val PBKDF2_ITERATIONS = 120_000
        private const val AUTO_FILE_PREFIX = "contacts_auto_backup_"
        private const val LEGACY_PLAIN_NAME = "contacts_auto_backup.vcf"
        private const val LEGACY_ENCRYPTED_NAME = "contacts_auto_backup.vcf.enc"
    }
}
