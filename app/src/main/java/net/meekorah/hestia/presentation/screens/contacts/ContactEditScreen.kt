package net.meekorah.hestia.presentation.screens.contacts
import net.meekorah.forma.FormaDesign
import net.meekorah.forma.component.FormaIcon
import net.meekorah.forma.component.FormaIconButton
import net.meekorah.forma.component.FormaTonalIconButton
import net.meekorah.forma.component.FormaText
import net.meekorah.forma.component.FormaTopBarIconButton

import android.accounts.Account
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Cake
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import net.meekorah.hestia.R
import net.meekorah.hestia.util.ContactTypeLabels
import net.meekorah.hestia.util.ContactUtils
import net.meekorah.hestia.domain.model.Contact
import net.meekorah.hestia.domain.model.EmailEntry
import android.net.Uri
import net.meekorah.hestia.domain.model.PhoneNumberEntry
import net.meekorah.hestia.presentation.components.AvatarCropDialog
import net.meekorah.forma.component.FormaAvatar
import net.meekorah.forma.component.FormaActionButton
import net.meekorah.forma.component.FormaActionButtonStyle
import net.meekorah.forma.component.FormaConfirmationDialog
import net.meekorah.forma.component.FormaDatePickerDialog
import net.meekorah.forma.component.FormaCircleBadge
import net.meekorah.forma.component.FormaGroupedItem
import net.meekorah.forma.component.FormaScaffold
import net.meekorah.forma.component.FormaSurface
import net.meekorah.forma.component.FormaTopAppBar
import net.meekorah.forma.component.FormaTextField
import net.meekorah.forma.component.FormaDropdownMenu
import net.meekorah.forma.component.FormaDropdownMenuItem
import net.meekorah.forma.component.FormaExpressiveGroup
import net.meekorah.forma.component.FormaListItem
import net.meekorah.forma.component.FormaSectionHeader
import net.meekorah.forma.component.FormaSelectionDialog
import androidx.compose.material.icons.outlined.PersonSearch
import com.ramcosta.composedestinations.generated.destinations.ContactEditScreenDestination
import com.ramcosta.composedestinations.generated.destinations.ContactSelectionScreenDestination
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinActivityViewModel
import net.meekorah.hestia.domain.repository.ContactsRepository
import net.meekorah.hestia.util.PreferenceManager
import net.meekorah.hestia.util.WebCommunityDetector
import net.meekorah.hestia.util.WebCommunityUtils
import net.meekorah.forma.component.FormaDialog
import net.meekorah.forma.component.FormaFilterChip
import androidx.compose.foundation.layout.FlowRow
import java.util.concurrent.atomic.AtomicLong

private val editableIdCounter = AtomicLong(0)

private data class EditablePhone(
    val id: Long = editableIdCounter.incrementAndGet(),
    val number: String,
    val type: Int = ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE,
    val label: String? = null
)

private data class EditableEmail(
    val id: Long = editableIdCounter.incrementAndGet(),
    val address: String,
    val type: Int = ContactsContract.CommonDataKinds.Email.TYPE_HOME,
    val label: String? = null
)

private data class EditableAddress(
    val id: Long = editableIdCounter.incrementAndGet(),
    val street: String = "",
    val city: String = "",
    val postcode: String = "",
    val country: String = "",
    val type: Int = ContactsContract.CommonDataKinds.StructuredPostal.TYPE_HOME,
    val label: String? = null
) {
    val address: String get() = listOf(street, postcode, city, country)
        .filter { it.isNotBlank() }.joinToString(", ")
    val isEmpty: Boolean get() = street.isBlank() && city.isBlank() && postcode.isBlank() && country.isBlank()
}

private data class EditableEvent(
    val id: Long = editableIdCounter.incrementAndGet(),
    val date: String,
    val type: Int = ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY,
    val label: String? = null
)

private data class EditableOrganization(
    val id: Long = editableIdCounter.incrementAndGet(),
    val company: String,
    val title: String = "",
    val department: String = ""
)

private data class EditableWebsite(
    val id: Long = editableIdCounter.incrementAndGet(),
    val url: String,
    val type: Int = ContactsContract.CommonDataKinds.Website.TYPE_HOMEPAGE,
    val label: String? = null
)

private data class EditableCommunity(
    val id: Long = editableIdCounter.incrementAndGet(),
    val communityIndex: Int = 0,
    val screenName: String = ""
)

private data class EditableRelation(
    val id: Long = editableIdCounter.incrementAndGet(),
    val name: String,
    val type: Int = ContactsContract.CommonDataKinds.Relation.TYPE_FRIEND,
    val label: String? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Destination<RootGraph>
@Composable
fun ContactEditScreen(
    contactId: String? = null,
    initialName: String? = null,
    initialPhone: String? = null,
    isOwnProfile: Boolean = false,
    navigator: DestinationsNavigator
) {
    val contactsVM: ContactsViewModel = koinActivityViewModel()
    val prefs = koinInject<PreferenceManager>()
    val availableAccounts by contactsVM.availableAccounts.collectAsState()
    val context = LocalContext.current
    val webCommunities = remember { WebCommunityDetector.getAllCommunities(context, prefs.getWebCommunities()) }

    // Device profile: no account choice, no merge/delete, saved via the profile path
    val profileMode = isOwnProfile ||
        contactId?.toLongOrNull()?.let { android.provider.ContactsContract.isProfileId(it) } == true
    var profileSyncAccounts by remember { mutableStateOf<List<Account>>(emptyList()) }
    LaunchedEffect(profileMode) {
        if (profileMode) profileSyncAccounts = contactsVM.getProfileSyncAccounts()
    }

    val initialSplit = remember { splitDisplayName(initialName ?: "") }
    var givenName by remember { mutableStateOf(initialSplit.givenName) }
    var middleName by remember { mutableStateOf(initialSplit.middleName) }
    var familyName by remember { mutableStateOf(initialSplit.familyName) }
    var nickname by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var photoUri by remember { mutableStateOf<String?>(null) }
    var selectedAccount by remember { mutableStateOf<Account?>(null) }

    val phones = remember {
        mutableStateListOf(
            if (!initialPhone.isNullOrBlank() && (contactId == null || contactId == "0" || contactId == "null")) {
                EditablePhone(number = initialPhone)
            } else {
                EditablePhone(number = "")
            }
        )
    }
    val emails = remember { mutableStateListOf(EditableEmail(address = "")) }
    val addresses = remember { mutableStateListOf(EditableAddress()) }
    val events = remember { mutableStateListOf(EditableEvent(date = "")) }
    val organizations = remember { mutableStateListOf(EditableOrganization(company = "")) }
    val websites = remember { mutableStateListOf(EditableWebsite(url = "")) }
    val communities = remember { mutableStateListOf<EditableCommunity>() }
    val relations = remember { mutableStateListOf(EditableRelation(name = "")) }

    val displayName = listOfNotNull(
        givenName.trim().ifBlank { null },
        middleName.trim().ifBlank { null },
        familyName.trim().ifBlank { null }
    ).joinToString(" ")

    val contactsRepo = koinInject<ContactsRepository>()
    val scope = rememberCoroutineScope()
    var isSaving by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showTagDialog by remember { mutableStateOf(false) }
    var contactGroupIds by remember { mutableStateOf<List<Long>>(emptyList()) }
    var allGroups by remember { mutableStateOf<List<ContactsRepository.GroupInfo>>(emptyList()) }
    var tagRefreshTrigger by remember { mutableIntStateOf(0) }
    var loadedContactId by rememberSaveable { mutableStateOf<String?>(null) }
    var loadedExistingContact by remember { mutableStateOf<Contact?>(null) }

    LaunchedEffect(contactId) {
        if (loadedContactId != contactId && contactId != null && contactId != "0" && contactId != "null") {
            val existing = contactsVM.getFullContactById(contactId)
            if (existing != null) {
                loadedExistingContact = existing
                if (!existing.givenName.isNullOrBlank() || !existing.middleName.isNullOrBlank() || !existing.familyName.isNullOrBlank()) {
                    givenName = existing.givenName ?: ""
                    middleName = existing.middleName ?: ""
                    familyName = existing.familyName ?: ""
                } else {
                    val rawName = if (existing.name.isNotBlank() && existing.name != context.getString(R.string.label_unnamed) && existing.name != context.getString(R.string.label_unknown)) {
                        existing.name
                    } else {
                        existing.emails.firstOrNull() ?: existing.emailEntries.firstOrNull()?.address ?: ""
                    }
                    val split = splitDisplayName(rawName)
                    givenName = split.givenName
                    middleName = split.middleName
                    familyName = split.familyName
                }
                nickname = existing.nickname ?: ""
                notes = existing.notes ?: ""
                photoUri = existing.photoUri

                phones.clear()
                val existingPhones = existing.phones.ifEmpty {
                    existing.phoneNumbers.map { PhoneNumberEntry(it) }
                }
                if (existingPhones.isNotEmpty()) {
                    phones.addAll(existingPhones.map {
                        EditablePhone(number = it.number, type = it.type, label = it.label)
                    })
                } else {
                    phones.add(EditablePhone(number = ""))
                }
                if (!initialPhone.isNullOrBlank()) {
                    val cleanInitial = initialPhone.replace(Regex("[^0-9+]"), "")
                    val alreadyPresent = phones.any {
                        it.number.replace(Regex("[^0-9+]"), "") == cleanInitial
                    }
                    if (!alreadyPresent) {
                        if (phones.size == 1 && phones[0].number.isBlank()) {
                            phones[0] = EditablePhone(number = initialPhone)
                        } else {
                            phones.add(EditablePhone(number = initialPhone))
                        }
                    }
                }

                emails.clear()
                val existingEmails = existing.emailEntries.ifEmpty {
                    existing.emails.map { EmailEntry(it) }
                }
                if (existingEmails.isNotEmpty()) {
                    emails.addAll(existingEmails.map {
                        EditableEmail(address = it.address, type = it.type, label = it.label)
                    })
                } else {
                    emails.add(EditableEmail(address = ""))
                }

                addresses.clear()
                if (existing.addressEntries.isNotEmpty()) {
                    addresses.addAll(existing.addressEntries.map {
                        EditableAddress(
                            street = it.street ?: "",
                            city = it.city ?: "",
                            postcode = it.postcode ?: "",
                            country = it.country ?: "",
                            type = it.type,
                            label = it.label
                        )
                    })
                } else if (existing.addresses.isNotEmpty()) {
                    addresses.addAll(existing.addresses.map { EditableAddress(street = it) })
                } else {
                    addresses.add(EditableAddress())
                }

                events.clear()
                if (existing.events.isNotEmpty()) {
                    events.addAll(existing.events.map {
                        EditableEvent(date = it.date, type = it.type, label = it.label)
                    })
                } else {
                    events.add(EditableEvent(date = ""))
                }

                organizations.clear()
                if (existing.organizations.isNotEmpty()) {
                    organizations.addAll(existing.organizations.map {
                        EditableOrganization(company = it.company, title = it.title ?: "", department = it.department ?: "")
                    })
                } else {
                    organizations.add(EditableOrganization(company = ""))
                }

                websites.clear()
                communities.clear()
                if (existing.websites.isNotEmpty()) {
                    existing.websites.forEach { ws ->
                        val matchIdx = webCommunities.indexOfFirst {
                            ws.url.startsWith(it.urlPrefix, ignoreCase = true)
                        }
                        if (matchIdx >= 0) {
                            communities.add(EditableCommunity(
                                communityIndex = matchIdx,
                                screenName = WebCommunityUtils.extractScreenName(ws.url, webCommunities[matchIdx].urlPrefix)
                            ))
                        } else {
                            websites.add(EditableWebsite(url = ws.url, type = ws.type, label = ws.label))
                        }
                    }
                }
                if (websites.isEmpty()) websites.add(EditableWebsite(url = ""))

                relations.clear()
                if (existing.relations.isNotEmpty()) {
                    relations.addAll(existing.relations.map {
                        EditableRelation(name = it.name, type = it.type, label = it.label)
                    })
                } else {
                    relations.add(EditableRelation(name = ""))
                }
                loadedContactId = contactId
            }
        }
    }

    LaunchedEffect(Unit) {
        val imported = contactsVM.pendingImportContact ?: return@LaunchedEffect
        contactsVM.pendingImportContact = null

        if (!imported.givenName.isNullOrBlank() || !imported.middleName.isNullOrBlank() || !imported.familyName.isNullOrBlank()) {
            givenName = imported.givenName ?: ""
            middleName = imported.middleName ?: ""
            familyName = imported.familyName ?: ""
        } else if (imported.name.isNotBlank()) {
            val split = splitDisplayName(imported.name)
            givenName = split.givenName
            middleName = split.middleName
            familyName = split.familyName
        }
        nickname = imported.nickname ?: ""
        notes = imported.notes ?: ""

        phones.clear()
        val importedPhones = imported.phones.ifEmpty { imported.phoneNumbers.map { PhoneNumberEntry(it) } }
        if (importedPhones.isNotEmpty()) {
            phones.addAll(importedPhones.map { EditablePhone(number = it.number, type = it.type, label = it.label) })
        } else {
            phones.add(EditablePhone(number = ""))
        }

        emails.clear()
        val importedEmails = imported.emailEntries.ifEmpty { imported.emails.map { EmailEntry(it) } }
        if (importedEmails.isNotEmpty()) {
            emails.addAll(importedEmails.map { EditableEmail(address = it.address, type = it.type, label = it.label) })
        } else {
            emails.add(EditableEmail(address = ""))
        }

        addresses.clear()
        if (imported.addressEntries.isNotEmpty()) {
            addresses.addAll(imported.addressEntries.map {
                EditableAddress(street = it.street ?: "", city = it.city ?: "", postcode = it.postcode ?: "", country = it.country ?: "", type = it.type, label = it.label)
            })
        } else {
            addresses.add(EditableAddress())
        }

        events.clear()
        if (imported.events.isNotEmpty()) {
            events.addAll(imported.events.map { EditableEvent(date = it.date, type = it.type, label = it.label) })
        } else {
            events.add(EditableEvent(date = ""))
        }

        organizations.clear()
        if (imported.organizations.isNotEmpty()) {
            organizations.addAll(imported.organizations.map { EditableOrganization(company = it.company, title = it.title ?: "", department = it.department ?: "") })
        } else {
            organizations.add(EditableOrganization(company = ""))
        }

        websites.clear()
        communities.clear()
        if (imported.websites.isNotEmpty()) {
            imported.websites.forEach { ws ->
                val matchIdx = webCommunities.indexOfFirst { ws.url.startsWith(it.urlPrefix, ignoreCase = true) }
                if (matchIdx >= 0) {
                    communities.add(EditableCommunity(communityIndex = matchIdx, screenName = WebCommunityUtils.extractScreenName(ws.url, webCommunities[matchIdx].urlPrefix)))
                } else {
                    websites.add(EditableWebsite(url = ws.url, type = ws.type, label = ws.label))
                }
            }
        }
        if (websites.isEmpty()) websites.add(EditableWebsite(url = ""))

        relations.clear()
        if (imported.relations.isNotEmpty()) {
            relations.addAll(imported.relations.map { EditableRelation(name = it.name, type = it.type, label = it.label) })
        } else {
            relations.add(EditableRelation(name = ""))
        }
    }

    LaunchedEffect(availableAccounts) {
        if (profileMode) return@LaunchedEffect
        if (contactId != null && contactId != "0" && contactId != "null") {
            if (selectedAccount == null) {
                val existing = contactsVM.getFullContactById(contactId)
                if (existing != null) {
                    selectedAccount = availableAccounts.find {
                        it.name == existing.accountName && it.type == existing.accountType
                    }
                }
            }
        } else {
            if (selectedAccount == null) {
                val lastUsed = contactsVM.getLastUsedAccount()
                if (lastUsed != null) {
                    selectedAccount = availableAccounts.find {
                        it.name == lastUsed.name && it.type == lastUsed.type
                    }
                }
                if (selectedAccount == null) {
                    selectedAccount = availableAccounts.firstOrNull()
                }
            }
        }
    }

    LaunchedEffect(contactId, tagRefreshTrigger) {
        val cid = contactId?.takeIf { it != "0" && it != "null" }
        if (cid != null) {
            val io = kotlinx.coroutines.Dispatchers.IO
            contactGroupIds = kotlinx.coroutines.withContext(io) { contactsRepo.getContactGroupIds(cid) }
            allGroups = kotlinx.coroutines.withContext(io) { contactsRepo.getAllGroups() }
        } else {
            allGroups = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { contactsRepo.getAllGroups() }
        }
    }

    var cropTargetUriString by rememberSaveable { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> if (uri != null) cropTargetUriString = uri.toString() }
    )

    if (showTagDialog) {
        val availableTagGroups = remember(allGroups, contactGroupIds) {
            allGroups.filter { it.id !in contactGroupIds }
        }
        var newTagName by remember { mutableStateOf("") }
        FormaDialog(
            onDismissRequest = { showTagDialog = false },
            title = stringResource(R.string.contact_tags_dialog_title),
            icon = Icons.AutoMirrored.Filled.Label
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (availableTagGroups.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        availableTagGroups.forEach { group ->
                            FormaFilterChip(
                                selected = false,
                                label = group.title,
                                onClick = {
                                    val cid = contactId?.takeIf { it != "0" && it != "null" }
                                    if (cid != null) {
                                        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                            contactsRepo.addContactToGroup(cid, group.id)
                                            tagRefreshTrigger++
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FormaTextField(
                        value = newTagName,
                        onValueChange = { newTagName = it },
                        placeholder = stringResource(R.string.contact_tags_new_placeholder),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    FormaActionButton(
                        text = stringResource(R.string.contact_tags_create_new),
                        style = FormaActionButtonStyle.Tonal,
                        enabled = newTagName.isNotBlank(),
                        onClick = {
                            val name = newTagName.trim()
                            if (name.isNotBlank()) {
                                val account = allGroups.firstOrNull()
                                val cid = contactId?.takeIf { it != "0" && it != "null" }
                                scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                    val accountName = account?.accountName ?: ""
                                    val accountType = account?.accountType ?: ""
                                    val newGroupId = contactsRepo.createGroup(accountName, accountType, name)
                                    if (newGroupId != null && cid != null) {
                                        contactsRepo.addContactToGroup(cid, newGroupId)
                                    }
                                    tagRefreshTrigger++
                                    newTagName = ""
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    FormaScaffold(
        contentWindowInsets = WindowInsets.systemBars,
        topBar = {
            FormaTopAppBar(
                titleContent = {
                    FormaText(
                        when {
                            profileMode -> stringResource(R.string.own_profile_edit_title)
                            contactId == null || contactId == "0" || contactId == "null" -> stringResource(R.string.contact_create_title)
                            else -> stringResource(R.string.contact_edit_title)
                        },
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 6.dp)
                    )
                },
                onBack = { navigator.navigateUp() },
                backContentDescription = stringResource(R.string.action_back),
                actions = {
                    if (!profileMode && contactId != null && contactId != "0" && contactId != "null") {
                        FormaTopBarIconButton(
                            onClick = { showDeleteDialog = true },
                            icon = Icons.Default.Delete,
                            contentDescription = stringResource(R.string.action_delete),
                            tint = FormaDesign.colorScheme.error
                        )
                    }
                    FormaActionButton(
                        text = stringResource(R.string.action_save),
                        onClick = {
                            isSaving = true
                            scope.launch {
                                val savedPhones = phones.filter { it.number.isNotBlank() }.map {
                                    PhoneNumberEntry(number = it.number.trim(), type = it.type, label = it.label)
                                }
                                val savedEmails = emails.filter { it.address.isNotBlank() }.map {
                                    EmailEntry(address = it.address.trim(), type = it.type, label = it.label)
                                }
                                val savedAddressEntries = addresses.filter { !it.isEmpty }.map {
                                    net.meekorah.hestia.domain.model.PostalAddressEntry(
                                        address = it.address,
                                        type = it.type,
                                        label = it.label,
                                        street = it.street.trim().ifBlank { null },
                                        city = it.city.trim().ifBlank { null },
                                        postcode = it.postcode.trim().ifBlank { null },
                                        country = it.country.trim().ifBlank { null }
                                    )
                                }
                                val savedAddresses = savedAddressEntries.map { it.address }
                                val savedEvents = events.filter { it.date.isNotBlank() }.map {
                                    net.meekorah.hestia.domain.model.ContactEvent(type = it.type, label = it.label, date = it.date.trim())
                                }
                                val savedOrganizations = organizations.filter { it.company.isNotBlank() }.map {
                                    net.meekorah.hestia.domain.model.OrganizationEntry(
                                        company = it.company.trim(),
                                        title = it.title.trim().ifBlank { null },
                                        department = it.department.trim().ifBlank { null }
                                    )
                                }
                                val communityWebsites = communities.filter { it.screenName.isNotBlank() }.mapNotNull { c ->
                                    webCommunities.getOrNull(c.communityIndex)?.let { wc ->
                                        net.meekorah.hestia.domain.model.WebsiteEntry(
                                            url = wc.urlPrefix + c.screenName.trim(),
                                            type = ContactsContract.CommonDataKinds.Website.TYPE_PROFILE
                                        )
                                    }
                                }
                                val savedWebsites = websites.filter { it.url.isNotBlank() }.map {
                                    net.meekorah.hestia.domain.model.WebsiteEntry(url = it.url.trim(), type = it.type, label = it.label)
                                } + communityWebsites
                                val savedRelations = relations.filter { it.name.isNotBlank() }.map {
                                    net.meekorah.hestia.domain.model.RelationEntry(name = it.name.trim(), type = it.type, label = it.label)
                                }

                                val fallbackName = nickname.trim().ifBlank {
                                    savedPhones.firstOrNull()?.number ?: savedEmails.firstOrNull()?.address ?: context.getString(R.string.label_unnamed)
                                }
                                val finalName = displayName.ifBlank { fallbackName }

                                val finalGivenName = givenName.trim().ifBlank {
                                    if (displayName.isBlank() && nickname.isBlank() && savedPhones.isEmpty() && savedEmails.isNotEmpty()) {
                                        savedEmails.first().address
                                    } else {
                                        null
                                    }
                                }

                                val contactToSave = Contact(
                                    id = if (contactId == "null" || contactId == "0" || contactId == null) "0" else contactId,
                                    name = finalName,
                                    prefix = loadedExistingContact?.prefix,
                                    givenName = finalGivenName,
                                    middleName = middleName.trim().ifBlank { null },
                                    familyName = familyName.trim().ifBlank { null },
                                    suffix = loadedExistingContact?.suffix,
                                    nickname = nickname.ifBlank { null },
                                    phoneNumbers = savedPhones.map { it.number },
                                    emails = savedEmails.map { it.address },
                                    phones = savedPhones,
                                    emailEntries = savedEmails,
                                    addresses = savedAddresses,
                                    addressEntries = savedAddressEntries,
                                    events = savedEvents,
                                    organizations = savedOrganizations,
                                    websites = savedWebsites,
                                    relations = savedRelations,
                                    photoUri = photoUri,
                                    isFavorite = loadedExistingContact?.isFavorite ?: false,
                                    customRingtone = loadedExistingContact?.customRingtone,
                                    accountName = if (profileMode) null else selectedAccount?.name,
                                    accountType = if (profileMode) null else selectedAccount?.type,
                                    notes = notes.ifBlank { null },
                                    isOwnProfile = profileMode
                                )
                                val success = if (profileMode) {
                                    contactsVM.saveOwnProfile(contactToSave)
                                } else {
                                    contactsVM.saveContact(contactToSave)
                                }
                                if (success) {
                                    navigator.navigateUp()
                                } else {
                                    isSaving = false
                                    Toast.makeText(context, context.getString(R.string.contact_save_failed), Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        icon = Icons.Default.Check,
                        loading = isSaving,
                        enabled = displayName.isNotBlank() || nickname.isNotBlank() || phones.any { it.number.isNotBlank() } || emails.any { it.address.isNotBlank() },
                        modifier = Modifier.padding(end = 8.dp)
                    )
                }
            )
        }
    ) { innerPadding ->
        if (showDeleteDialog) {
            FormaConfirmationDialog(
                onDismissRequest = { showDeleteDialog = false },
                onConfirm = {
                    if (contactId != null) {
                        contactsVM.deleteContact(contactId)
                        navigator.navigateUp()
                    }
                },
                title = stringResource(R.string.contact_delete_dialog_title),
                message = stringResource(R.string.contact_delete_dialog_message),
                confirmLabel = stringResource(R.string.action_delete),
                icon = Icons.Default.Delete,
                isDestructive = true
            )
        }

        if (cropTargetUriString != null) {
            val targetUri = remember(cropTargetUriString) {
                val str = cropTargetUriString!!
                if (str.startsWith("/")) {
                    Uri.fromFile(java.io.File(str))
                } else {
                    Uri.parse(str)
                }
            }
            AvatarCropDialog(
                imageUri = targetUri,
                onDismiss = { cropTargetUriString = null },
                onCropSuccess = { croppedUri ->
                    photoUri = croppedUri.toString()
                    cropTargetUriString = null
                }
            )
        }

        val isNewContact = contactId == null || contactId == "0" || contactId == "null"

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (isNewContact && !profileMode) {
                item {
                    val currentPhone = phones.firstOrNull { it.number.isNotBlank() }?.number ?: initialPhone
                    FormaExpressiveGroup(
                        title = stringResource(R.string.contact_add_to_existing),
                        icon = Icons.Outlined.PersonSearch
                    ) {
                        item {
                            FormaListItem(
                                headline = stringResource(R.string.contact_add_to_existing),
                                supporting = stringResource(R.string.contact_add_to_existing_desc),
                                leadingIcon = Icons.Outlined.PersonSearch,
                                trailingIcon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                onClick = {
                                    navigator.navigate(
                                        ContactSelectionScreenDestination(
                                            title = context.getString(R.string.contact_add_to_existing),
                                            initialPhoneToAssign = currentPhone
                                        )
                                    ) {
                                        popUpTo(ContactEditScreenDestination) {
                                            inclusive = true
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // Expressive Avatar & Photo Picker
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(contentAlignment = Alignment.BottomEnd) {
                        FormaAvatar(
                            name = displayName.ifBlank { nickname },
                            photoUri = photoUri,
                            modifier = Modifier.size(112.dp)
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.offset(x = 8.dp, y = 8.dp)
                        ) {
                            if (photoUri != null) {
                                FormaTonalIconButton(
                                    onClick = { photoUri = null },
                                    icon = Icons.Default.Delete,
                                    contentDescription = stringResource(R.string.action_delete),
                                    shape = CircleShape,
                                    containerColor = FormaDesign.colorScheme.errorContainer,
                                    contentColor = FormaDesign.colorScheme.onErrorContainer,
                                    iconSize = 18.dp,
                                    modifier = Modifier.size(38.dp)
                                )

                                FormaTonalIconButton(
                                    onClick = { cropTargetUriString = photoUri },
                                    icon = Icons.Default.Crop,
                                    contentDescription = stringResource(R.string.action_crop),
                                    shape = CircleShape,
                                    iconSize = 18.dp,
                                    modifier = Modifier.size(38.dp)
                                )
                            }

                            FormaTonalIconButton(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                icon = Icons.Default.AddAPhoto,
                                shape = CircleShape,
                                containerColor = FormaDesign.colorScheme.primaryContainer,
                                contentColor = FormaDesign.colorScheme.onPrimaryContainer,
                                iconSize = 18.dp,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                    }
                }
            }

            if (profileMode) {
                item {
                    FormaExpressiveGroup(
                        title = stringResource(R.string.own_profile_storage_header),
                        icon = Icons.Outlined.Cloud
                    ) {
                        item {
                            FormaListItem(
                                headline = stringResource(R.string.own_profile_storage_title),
                                supporting = if (profileSyncAccounts.isEmpty()) {
                                    stringResource(R.string.own_profile_storage_no_accounts)
                                } else {
                                    stringResource(
                                        R.string.own_profile_storage_sync,
                                        profileSyncAccounts.let { accounts ->
                                            val names = accounts.map { ContactUtils.getFriendlyAccountName(context, it) }
                                            val hasDupes = names.size != names.toSet().size
                                            if (hasDupes) {
                                                accounts.joinToString(", ") { acc ->
                                                    val name = ContactUtils.getFriendlyAccountName(context, acc)
                                                    val typeLabel = ContactUtils.getFriendlyAccountType(context, acc)
                                                    "$name ($typeLabel)"
                                                }
                                            } else {
                                                names.joinToString(", ")
                                            }
                                        }
                                    )
                                },
                                leadingIcon = Icons.Outlined.Person
                            )
                        }
                    }
                }
            }

            // Save to Account Group
            if (!profileMode) item {
                FormaExpressiveGroup(
                    title = stringResource(R.string.contact_edit_account_header),
                    icon = Icons.Outlined.Cloud
                ) {
                    item {
                        var showPicker by remember { mutableStateOf(false) }

                        FormaListItem(
                            headline = stringResource(R.string.contact_edit_save_to_account),
                            supporting = when {
                                selectedAccount != null -> ContactUtils.getFriendlyAccountName(
                                    context,
                                    selectedAccount!!
                                )

                                else -> stringResource(R.string.label_local_memory)
                            },
                            leadingIcon = when {
                                selectedAccount != null -> ContactUtils.getAccountIcon(selectedAccount!!)
                                else -> Icons.Default.CloudOff
                            },
                            trailingIcon = Icons.Default.ArrowDropDown,
                            onClick = { showPicker = true }
                        )

                        if (showPicker) {
                            val localTitle = stringResource(R.string.label_local_memory)

                            val accountOptions = remember(availableAccounts, localTitle) {
                                listOf(
                                    ("local" to "") to Triple(localTitle, "", Icons.Default.CloudOff)
                                ) + availableAccounts.map { acc ->
                                    (acc.name to acc.type) to Triple(
                                        ContactUtils.getFriendlyAccountName(context, acc),
                                        acc.name,
                                        ContactUtils.getAccountIcon(acc)
                                    )
                                }
                            }

                            FormaSelectionDialog(
                                onDismissRequest = { showPicker = false },
                                title = stringResource(R.string.contact_edit_select_account_title),
                                icon = Icons.Default.AccountBalance,
                                items = accountOptions,
                                itemLabel = { option -> option.second.first },
                                itemSupporting = { option -> option.second.second },
                                itemIcon = { option -> option.second.third },
                                isSelected = { option ->
                                    when (option.first.first) {
                                        "local" -> selectedAccount == null && option.first.second.isEmpty()
                                        else -> selectedAccount?.name == option.first.first && selectedAccount?.type == option.first.second
                                    }
                                },
                                onItemSelected = { selectedOption ->
                                    when {
                                        selectedOption.first.first == "local" && selectedOption.first.second.isEmpty() -> {
                                            selectedAccount = null
                                        }

                                        else -> {
                                            selectedAccount = availableAccounts.find {
                                                it.name == selectedOption.first.first && it.type == selectedOption.first.second
                                            }
                                        }
                                    }
                                    showPicker = false
                                }
                            )
                        }
                    }
                }
            }

            // Name / Identity Group (Segmented)
            item {
                FormaExpressiveGroup(
                    title = stringResource(R.string.contact_edit_identity_header),
                    icon = Icons.Outlined.Person
                ) {
                    item {
                        val firstEmail = emails.firstOrNull { it.address.isNotBlank() }?.address
                        HestiaSegmentedTextField(
                            value = givenName,
                            onValueChange = { givenName = it },
                            label = stringResource(R.string.contact_edit_first_name),
                            placeholder = if (displayName.isBlank()) firstEmail else null,
                            icon = Icons.Outlined.Person
                        )
                    }
                    item {
                        HestiaSegmentedTextField(
                            value = middleName,
                            onValueChange = { middleName = it },
                            label = stringResource(R.string.contact_edit_middle_name),
                            icon = Icons.Outlined.PersonOutline
                        )
                    }
                    item {
                        HestiaSegmentedTextField(
                            value = familyName,
                            onValueChange = { familyName = it },
                            label = stringResource(R.string.contact_edit_last_name),
                            icon = Icons.Default.Badge
                        )
                    }
                    item {
                        HestiaSegmentedTextField(
                            value = nickname,
                            onValueChange = { nickname = it },
                            label = stringResource(R.string.contact_edit_nickname),
                            icon = Icons.AutoMirrored.Outlined.Label
                        )
                    }
                }
            }

            // Phone Numbers Group (Segmented)
            item {
                val total = phones.size + 1
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    FormaSectionHeader(
                        title = stringResource(R.string.contact_edit_phone_numbers_header),
                        icon = Icons.Outlined.Phone,
                        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
                    )
                    phones.forEachIndexed { index, phone ->
                        key(phone.id) {
                            FormaGroupedItem(index = index, total = total) {
                                HestiaSegmentedTypedField(
                                    value = phone.number,
                                    onValueChange = { phones[index] = phones[index].copy(number = it) },
                                    label = "${stringResource(R.string.contact_edit_phone_field_label)} ${index + 1}",
                                    icon = Icons.Outlined.Phone,
                                    indexBadge = index + 1,
                                    typeValue = phone.type,
                                    typeOptions = ContactTypeLabels.phoneTypeOptions,
                                    typeLabel = { ContactTypeLabels.phoneTypeLabel(context, it, phone.label) },
                                    onTypeChange = { phones[index] = phones[index].copy(type = it) },
                                    onDelete = if (phones.size > 1 || phone.number.isNotBlank()) {
                                        {
                                            if (phones.size > 1) {
                                                phones.removeAt(index)
                                            } else {
                                                phones[0] = EditablePhone(number = "")
                                            }
                                        }
                                    } else null,
                                    keyboardType = KeyboardType.Phone
                                )
                            }
                        }
                    }
                    key("add_phone") {
                        FormaGroupedItem(index = phones.size, total = total) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { phones.add(EditablePhone(number = "")) }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier.size(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    FormaIcon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        tint = FormaDesign.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                FormaText(
                                    text = stringResource(R.string.contact_edit_add_phone),
                                    color = FormaDesign.colorScheme.primary,
                                    style = FormaDesign.typography.labelLarge,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            // Email Addresses Group (Segmented)
            item {
                val total = emails.size + 1
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    FormaSectionHeader(
                        title = stringResource(R.string.contact_edit_emails_header),
                        icon = Icons.Outlined.Email,
                        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
                    )
                    emails.forEachIndexed { index, email ->
                        key(email.id) {
                            FormaGroupedItem(index = index, total = total) {
                                HestiaSegmentedTypedField(
                                    value = email.address,
                                    onValueChange = { emails[index] = emails[index].copy(address = it) },
                                    label = "${stringResource(R.string.label_email)} ${index + 1}",
                                    icon = Icons.Outlined.Email,
                                    indexBadge = index + 1,
                                    typeValue = email.type,
                                    typeOptions = ContactTypeLabels.emailTypeOptions,
                                    typeLabel = { ContactTypeLabels.emailTypeLabel(context, it, email.label) },
                                    onTypeChange = { emails[index] = emails[index].copy(type = it) },
                                    onDelete = if (emails.size > 1 || email.address.isNotBlank()) {
                                        {
                                            if (emails.size > 1) {
                                                emails.removeAt(index)
                                            } else {
                                                emails[0] = EditableEmail(address = "")
                                            }
                                        }
                                    } else null,
                                    keyboardType = KeyboardType.Email
                                )
                            }
                        }
                    }
                    key("add_email") {
                        FormaGroupedItem(index = emails.size, total = total) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { emails.add(EditableEmail(address = "")) }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier.size(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    FormaIcon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        tint = FormaDesign.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                FormaText(
                                    text = stringResource(R.string.contact_edit_add_email),
                                    color = FormaDesign.colorScheme.primary,
                                    style = FormaDesign.typography.labelLarge,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            // Addresses Group (Segmented)
            item {
                val total = addresses.size + 1
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    FormaSectionHeader(
                        title = stringResource(R.string.contact_edit_address_header),
                        icon = Icons.Outlined.LocationOn,
                        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
                    )
                    addresses.forEachIndexed { index, addr ->
                        key(addr.id) {
                            FormaGroupedItem(index = index, total = total) {
                                HestiaStructuredAddressField(
                                    address = addr,
                                    index = index,
                                    onStreetChange = { addresses[index] = addresses[index].copy(street = it) },
                                    onPostcodeChange = { addresses[index] = addresses[index].copy(postcode = it) },
                                    onCityChange = { addresses[index] = addresses[index].copy(city = it) },
                                    onCountryChange = { addresses[index] = addresses[index].copy(country = it) },
                                    typeValue = addr.type,
                                    typeOptions = ContactTypeLabels.postalAddressTypeOptions,
                                    typeLabel = { ContactTypeLabels.postalAddressTypeLabel(context, it, addr.label) },
                                    onTypeChange = { addresses[index] = addresses[index].copy(type = it) },
                                    onDelete = if (addresses.size > 1 || !addr.isEmpty) {
                                        {
                                            if (addresses.size > 1) {
                                                addresses.removeAt(index)
                                            } else {
                                                addresses[0] = EditableAddress()
                                            }
                                        }
                                    } else null
                                )
                            }
                        }
                    }
                    key("add_address") {
                        FormaGroupedItem(index = addresses.size, total = total) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { addresses.add(EditableAddress()) }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier.size(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    FormaIcon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        tint = FormaDesign.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                FormaText(
                                    text = stringResource(R.string.contact_edit_add_address),
                                    color = FormaDesign.colorScheme.primary,
                                    style = FormaDesign.typography.labelLarge,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            // Events Group (Segmented) -- RFC 6350 S6.1.4/S6.1.5 (BDAY, ANNIVERSARY, other dates)
            item {
                val total = events.size + 1
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    FormaSectionHeader(
                        title = stringResource(R.string.contact_edit_events_header),
                        icon = Icons.Outlined.Cake,
                        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
                    )
                    events.forEachIndexed { index, event ->
                        key(event.id) {
                            FormaGroupedItem(index = index, total = total) {
                                HestiaSegmentedDateField(
                                    value = event.date,
                                    onValueChange = { events[index] = events[index].copy(date = it) },
                                    label = stringResource(R.string.contact_event_generic),
                                    icon = Icons.Outlined.Cake,
                                    indexBadge = index + 1,
                                    typeValue = event.type,
                                    typeOptions = ContactTypeLabels.eventTypeOptions,
                                    typeLabel = { ContactTypeLabels.eventTypeLabel(context, it, event.label) },
                                    onTypeChange = { events[index] = events[index].copy(type = it) },
                                    onDelete = if (events.size > 1 || event.date.isNotBlank()) {
                                        {
                                            if (events.size > 1) {
                                                events.removeAt(index)
                                            } else {
                                                events[0] = EditableEvent(date = "")
                                            }
                                        }
                                    } else null
                                )
                            }
                        }
                    }
                    key("add_event") {
                        FormaGroupedItem(index = events.size, total = total) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { events.add(EditableEvent(date = "")) }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier.size(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    FormaIcon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        tint = FormaDesign.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                FormaText(
                                    text = stringResource(R.string.contact_edit_add_event),
                                    color = FormaDesign.colorScheme.primary,
                                    style = FormaDesign.typography.labelLarge,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            // Organization Group -- RFC 6350 S6.6.4/S6.6.1 (ORG, TITLE)
            item {
                val total = organizations.size + 1
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    FormaSectionHeader(
                        title = stringResource(R.string.contact_edit_organization_header),
                        icon = Icons.Outlined.Work,
                        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
                    )
                    organizations.forEachIndexed { index, org ->
                        key(org.id) {
                            FormaGroupedItem(index = index, total = total) {
                                Column {
                                    HestiaSegmentedTextField(
                                        value = org.company,
                                        onValueChange = { organizations[index] = organizations[index].copy(company = it) },
                                        label = stringResource(R.string.contact_edit_company),
                                        icon = Icons.Outlined.Work
                                    )
                                    HestiaSegmentedTextField(
                                        value = org.title,
                                        onValueChange = { organizations[index] = organizations[index].copy(title = it) },
                                        label = stringResource(R.string.contact_edit_job_title),
                                        icon = Icons.Outlined.Badge
                                    )
                                    HestiaSegmentedTextField(
                                        value = org.department,
                                        onValueChange = { organizations[index] = organizations[index].copy(department = it) },
                                        label = stringResource(R.string.contact_edit_department),
                                        icon = Icons.Outlined.Business
                                    )
                                    if (organizations.size > 1 || org.company.isNotBlank()) {
                                        FormaActionButton(
                                            text = stringResource(R.string.action_delete),
                                            onClick = {
                                                if (organizations.size > 1) {
                                                    organizations.removeAt(index)
                                                } else {
                                                    organizations[0] = EditableOrganization(company = "")
                                                }
                                            },
                                            icon = Icons.Default.RemoveCircleOutline,
                                            style = FormaActionButtonStyle.Text,
                                            destructive = true,
                                            modifier = Modifier.align(Alignment.End)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    key("add_organization") {
                        FormaGroupedItem(index = organizations.size, total = total) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { organizations.add(EditableOrganization(company = "")) }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier.size(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    FormaIcon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        tint = FormaDesign.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                FormaText(
                                    text = stringResource(R.string.contact_edit_add_organization),
                                    color = FormaDesign.colorScheme.primary,
                                    style = FormaDesign.typography.labelLarge,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            // Web Communities Group
            if (webCommunities.isNotEmpty()) {
                item {
                    val total = communities.size + 1
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        FormaSectionHeader(
                            title = stringResource(R.string.contact_edit_communities_header),
                            icon = Icons.Outlined.Language,
                            modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
                        )
                        communities.forEachIndexed { index, community ->
                            key(community.id) {
                                FormaGroupedItem(index = index, total = total) {
                                    HestiaCommunityField(
                                        community = community,
                                        communities = webCommunities,
                                        onCommunityChange = { communities[index] = communities[index].copy(communityIndex = it) },
                                        onScreenNameChange = { communities[index] = communities[index].copy(screenName = it) },
                                        onDelete = {
                                            communities.removeAt(index)
                                        }
                                    )
                                }
                            }
                        }
                        key("add_community") {
                            FormaGroupedItem(index = communities.size, total = total) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { communities.add(EditableCommunity()) }
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier.size(24.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        FormaIcon(
                                            imageVector = Icons.Default.Add,
                                            contentDescription = null,
                                            tint = FormaDesign.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    FormaText(
                                        text = stringResource(R.string.contact_edit_add_community),
                                        color = FormaDesign.colorScheme.primary,
                                        style = FormaDesign.typography.labelLarge,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Websites Group (Segmented) -- RFC 6350 S6.7.3 (URL)
            item {
                val total = websites.size + 1
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    FormaSectionHeader(
                        title = stringResource(R.string.contact_edit_websites_header),
                        icon = Icons.Outlined.Language,
                        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
                    )
                    websites.forEachIndexed { index, website ->
                        key(website.id) {
                            FormaGroupedItem(index = index, total = total) {
                                HestiaSegmentedTypedField(
                                    value = website.url,
                                    onValueChange = { websites[index] = websites[index].copy(url = it) },
                                    label = stringResource(R.string.contact_edit_website),
                                    icon = Icons.Outlined.Language,
                                    indexBadge = index + 1,
                                    typeValue = website.type,
                                    typeOptions = ContactTypeLabels.websiteTypeOptions,
                                    typeLabel = { ContactTypeLabels.websiteTypeLabel(context, it, website.label) },
                                    onTypeChange = { websites[index] = websites[index].copy(type = it) },
                                    onDelete = if (websites.size > 1 || website.url.isNotBlank()) {
                                        {
                                            if (websites.size > 1) {
                                                websites.removeAt(index)
                                            } else {
                                                websites[0] = EditableWebsite(url = "")
                                            }
                                        }
                                    } else null
                                )
                            }
                        }
                    }
                    key("add_website") {
                        FormaGroupedItem(index = websites.size, total = total) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { websites.add(EditableWebsite(url = "")) }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier.size(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    FormaIcon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        tint = FormaDesign.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                FormaText(
                                    text = stringResource(R.string.contact_edit_add_website),
                                    color = FormaDesign.colorScheme.primary,
                                    style = FormaDesign.typography.labelLarge,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            // Relations Group (Segmented) -- RFC 6350 S6.6.6 (RELATED)
            item {
                val total = relations.size + 1
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    FormaSectionHeader(
                        title = stringResource(R.string.contact_edit_relations_header),
                        icon = Icons.Outlined.Group,
                        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
                    )
                    relations.forEachIndexed { index, relation ->
                        key(relation.id) {
                            FormaGroupedItem(index = index, total = total) {
                                HestiaSegmentedTypedField(
                                    value = relation.name,
                                    onValueChange = { relations[index] = relations[index].copy(name = it) },
                                    label = stringResource(R.string.contact_edit_relation),
                                    icon = Icons.Outlined.Group,
                                    indexBadge = index + 1,
                                    typeValue = relation.type,
                                    typeOptions = ContactTypeLabels.relationTypeOptions,
                                    typeLabel = { ContactTypeLabels.relationTypeLabel(context, it, relation.label) },
                                    onTypeChange = { relations[index] = relations[index].copy(type = it) },
                                    onDelete = if (relations.size > 1 || relation.name.isNotBlank()) {
                                        {
                                            if (relations.size > 1) {
                                                relations.removeAt(index)
                                            } else {
                                                relations[0] = EditableRelation(name = "")
                                            }
                                        }
                                    } else null
                                )
                            }
                        }
                    }
                    key("add_relation") {
                        FormaGroupedItem(index = relations.size, total = total) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { relations.add(EditableRelation(name = "")) }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier.size(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    FormaIcon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        tint = FormaDesign.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                FormaText(
                                    text = stringResource(R.string.contact_edit_add_relation),
                                    color = FormaDesign.colorScheme.primary,
                                    style = FormaDesign.typography.labelLarge,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            // Notes Group (Segmented)
            item {
                FormaExpressiveGroup(
                    title = stringResource(R.string.contact_edit_notes_header),
                    icon = Icons.AutoMirrored.Outlined.Notes
                ) {
                    item {
                        HestiaSegmentedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = "",
                            icon = Icons.AutoMirrored.Outlined.Notes,
                            singleLine = false,
                            minLines = 3
                        )
                    }
                }
            }

            // Tags section
            if (!profileMode && contactId != null && contactId != "0" && contactId != "null") {
                item {
                    val currentGroups = remember(contactGroupIds, allGroups) {
                        allGroups.filter { it.id in contactGroupIds }
                    }
                    FormaExpressiveGroup(
                        title = stringResource(R.string.contact_tags_title),
                        icon = Icons.AutoMirrored.Filled.Label
                    ) {
                        item {
                            if (currentGroups.isEmpty()) {
                                FormaListItem(
                                    headline = stringResource(R.string.contact_tags_none),
                                    leadingIcon = Icons.AutoMirrored.Filled.LabelOff,
                                    isCompact = true,
                                    onClick = { showTagDialog = true }
                                )
                            } else {
                                FlowRow(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    currentGroups.forEach { group ->
                                        FormaFilterChip(
                                            selected = true,
                                            label = group.title,
                                            onClick = {
                                                val cid = contactId.takeIf { it != "0" && it != "null" }
                                                if (cid != null) {
                                                    scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                                        contactsRepo.removeContactFromGroup(cid, group.id)
                                                        tagRefreshTrigger++
                                                    }
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        item {
                            FormaListItem(
                                headline = stringResource(R.string.contact_tags_add),
                                leadingIcon = Icons.Default.Add,
                                isCompact = true,
                                onClick = { showTagDialog = true }
                            )
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}

data class NameComponents(
    val givenName: String = "",
    val middleName: String = "",
    val familyName: String = ""
)

fun splitDisplayName(full: String): NameComponents {
    val trimmed = full.trim()
    if (trimmed.isEmpty()) return NameComponents()
    val parts = trimmed.split(Regex("\\s+"))
    return when (parts.size) {
        1 -> NameComponents(givenName = parts[0])
        2 -> NameComponents(givenName = parts[0], familyName = parts[1])
        else -> NameComponents(
            givenName = parts.first(),
            middleName = parts.subList(1, parts.size - 1).joinToString(" "),
            familyName = parts.last()
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun HestiaSegmentedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String? = null,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    minLines: Int = 1
) {
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val coroutineScope = rememberCoroutineScope()

    FormaTextField(
        value = value,
        onValueChange = onValueChange,
        label = label,
        placeholder = placeholder,
        modifier = modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoViewRequester)
            .onFocusEvent { focusState ->
                if (focusState.isFocused) {
                    coroutineScope.launch {
                        bringIntoViewRequester.bringIntoView()
                    }
                }
            },
        leadingContent = icon?.let {
            {
                FormaIcon(
                    imageVector = it,
                    contentDescription = null,
                    tint = FormaDesign.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
        },
        trailingIcon = if (value.isNotEmpty()) {
            {
                FormaIconButton(
                    onClick = { onValueChange("") },
                    icon = Icons.Default.Close,
                    modifier = Modifier.size(32.dp),
                    contentDescription = stringResource(R.string.action_clear),
                    contentColor = FormaDesign.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    iconSize = 18.dp
                )
            }
        } else null,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        singleLine = singleLine,
        minLines = minLines,
        embedded = true
    )
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun HestiaSegmentedTypedField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    icon: ImageVector,
    typeValue: Int,
    typeOptions: List<Int>,
    typeLabel: (Int) -> String,
    onTypeChange: (Int) -> Unit,
    indexBadge: Int? = null,
    onDelete: (() -> Unit)? = null,
    keyboardType: KeyboardType = KeyboardType.Text
) {
    var showTypeMenu by remember { mutableStateOf(false) }
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val coroutineScope = rememberCoroutineScope()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FormaTextField(
            value = value,
            onValueChange = onValueChange,
            label = label,
            modifier = Modifier
                .weight(1f)
                .bringIntoViewRequester(bringIntoViewRequester)
                .onFocusEvent { focusState ->
                    if (focusState.isFocused) {
                        coroutineScope.launch {
                            bringIntoViewRequester.bringIntoView()
                        }
                    }
                },
            leadingContent = {
                Box(
                    modifier = Modifier.size(36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    FormaCircleBadge(
                        size = 30.dp,
                        color = FormaDesign.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        contentColor = FormaDesign.colorScheme.onPrimaryContainer
                    ) {
                        if (indexBadge != null) {
                            FormaText(
                                text = "$indexBadge",
                                style = FormaDesign.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = FormaDesign.colorScheme.primary
                            )
                        } else {
                            FormaIcon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = FormaDesign.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            },
            trailingIcon = if (value.isNotEmpty()) {
                {
                    FormaIconButton(
                        onClick = { onValueChange("") },
                        icon = Icons.Default.Close,
                        modifier = Modifier.size(32.dp),
                        contentDescription = stringResource(R.string.action_clear),
                        contentColor = FormaDesign.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        iconSize = 18.dp
                    )
                }
            } else null,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            singleLine = true,
            embedded = true
        )

        Box {
            FormaSurface(
                onClick = { showTypeMenu = true },
                shape = RoundedCornerShape(12.dp),
                color = FormaDesign.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, FormaDesign.colorScheme.outlineVariant.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FormaText(
                        text = typeLabel(typeValue),
                        style = FormaDesign.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = FormaDesign.colorScheme.onSurface
                    )
                    FormaIcon(
                        Icons.Default.ArrowDropDown,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = FormaDesign.colorScheme.onSurfaceVariant
                    )
                }
            }

            FormaDropdownMenu(
                expanded = showTypeMenu,
                onDismissRequest = { showTypeMenu = false }
            ) {
                typeOptions.forEach { option ->
                    FormaDropdownMenuItem(
                        text = { FormaText(typeLabel(option)) },
                        onClick = {
                            onTypeChange(option)
                            showTypeMenu = false
                        }
                    )
                }
            }
        }

        if (onDelete != null) {
            FormaIconButton(
                onClick = onDelete,
                icon = Icons.Default.RemoveCircleOutline,
                modifier = Modifier
                    .padding(start = 2.dp)
                    .size(36.dp),
                contentDescription = stringResource(R.string.action_delete),
                contentColor = FormaDesign.colorScheme.error.copy(alpha = 0.85f),
                iconSize = 20.dp
            )
        }
    }
}

@Composable
private fun HestiaStructuredAddressField(
    address: EditableAddress,
    index: Int,
    onStreetChange: (String) -> Unit,
    onPostcodeChange: (String) -> Unit,
    onCityChange: (String) -> Unit,
    onCountryChange: (String) -> Unit,
    typeValue: Int,
    typeOptions: List<Int>,
    typeLabel: (Int) -> String,
    onTypeChange: (Int) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    var showTypeMenu by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(36.dp),
                contentAlignment = Alignment.Center
            ) {
                FormaCircleBadge(
                    size = 30.dp,
                    color = FormaDesign.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    contentColor = FormaDesign.colorScheme.onPrimaryContainer
                ) {
                    FormaText(
                        text = "${index + 1}",
                        style = FormaDesign.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = FormaDesign.colorScheme.primary
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            FormaText(
                text = "${stringResource(R.string.label_address)} ${index + 1}",
                style = FormaDesign.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Box {
                FormaSurface(
                    onClick = { showTypeMenu = true },
                    shape = RoundedCornerShape(12.dp),
                    color = FormaDesign.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, FormaDesign.colorScheme.outlineVariant.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FormaText(
                            text = typeLabel(typeValue),
                            style = FormaDesign.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = FormaDesign.colorScheme.onSurface
                        )
                        FormaIcon(
                            Icons.Default.ArrowDropDown,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = FormaDesign.colorScheme.onSurfaceVariant
                        )
                    }
                }
                FormaDropdownMenu(
                    expanded = showTypeMenu,
                    onDismissRequest = { showTypeMenu = false }
                ) {
                    typeOptions.forEach { option ->
                        FormaDropdownMenuItem(
                            text = { FormaText(typeLabel(option)) },
                            onClick = {
                                onTypeChange(option)
                                showTypeMenu = false
                            }
                        )
                    }
                }
            }
            if (onDelete != null) {
                FormaIconButton(
                    onClick = onDelete,
                    icon = Icons.Default.RemoveCircleOutline,
                    modifier = Modifier
                        .padding(start = 2.dp)
                        .size(36.dp),
                    contentDescription = stringResource(R.string.action_delete),
                    contentColor = FormaDesign.colorScheme.error.copy(alpha = 0.85f),
                    iconSize = 20.dp
                )
            }
        }

        Column(
            modifier = Modifier.padding(start = 52.dp, end = 8.dp, top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            FormaTextField(
                value = address.street,
                onValueChange = onStreetChange,
                label = stringResource(R.string.contact_edit_address_street),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                embedded = true
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FormaTextField(
                    value = address.postcode,
                    onValueChange = onPostcodeChange,
                    label = stringResource(R.string.contact_edit_address_postcode),
                    modifier = Modifier.weight(0.35f),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    embedded = true
                )
                FormaTextField(
                    value = address.city,
                    onValueChange = onCityChange,
                    label = stringResource(R.string.contact_edit_address_city),
                    modifier = Modifier.weight(0.65f),
                    singleLine = true,
                    embedded = true
                )
            }
            FormaTextField(
                value = address.country,
                onValueChange = onCountryChange,
                label = stringResource(R.string.contact_edit_address_country),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                embedded = true
            )
        }
    }
}

@Composable
private fun HestiaCommunityField(
    community: EditableCommunity,
    communities: List<net.meekorah.hestia.domain.model.WebCommunity>,
    onCommunityChange: (Int) -> Unit,
    onScreenNameChange: (String) -> Unit,
    onDelete: () -> Unit
) {
    var showCommunityMenu by remember { mutableStateOf(false) }
    val selectedCommunity = communities.getOrNull(community.communityIndex)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FormaTextField(
            value = community.screenName,
            onValueChange = onScreenNameChange,
            label = stringResource(R.string.contact_edit_community_screenname),
            modifier = Modifier.weight(1f),
            leadingContent = {
                Box(
                    modifier = Modifier.size(36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    FormaIcon(
                        imageVector = Icons.Outlined.Language,
                        contentDescription = null,
                        tint = FormaDesign.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            },
            trailingIcon = if (community.screenName.isNotEmpty()) {
                {
                    FormaIconButton(
                        onClick = { onScreenNameChange("") },
                        icon = Icons.Default.Close,
                        modifier = Modifier.size(32.dp),
                        contentDescription = stringResource(R.string.action_clear),
                        contentColor = FormaDesign.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        iconSize = 18.dp
                    )
                }
            } else null,
            singleLine = true,
            embedded = true
        )

        Box {
            FormaSurface(
                onClick = { showCommunityMenu = true },
                shape = RoundedCornerShape(12.dp),
                color = FormaDesign.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, FormaDesign.colorScheme.outlineVariant.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FormaText(
                        text = selectedCommunity?.name ?: "?",
                        style = FormaDesign.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = FormaDesign.colorScheme.onSurface,
                        maxLines = 1
                    )
                    FormaIcon(
                        Icons.Default.ArrowDropDown,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = FormaDesign.colorScheme.onSurfaceVariant
                    )
                }
            }
            FormaDropdownMenu(
                expanded = showCommunityMenu,
                onDismissRequest = { showCommunityMenu = false }
            ) {
                communities.forEachIndexed { idx, wc ->
                    FormaDropdownMenuItem(
                        text = { FormaText(wc.name) },
                        onClick = {
                            onCommunityChange(idx)
                            showCommunityMenu = false
                        }
                    )
                }
            }
        }

        FormaIconButton(
            onClick = onDelete,
            icon = Icons.Default.RemoveCircleOutline,
            modifier = Modifier
                .padding(start = 2.dp)
                .size(36.dp),
            contentDescription = stringResource(R.string.action_delete),
            contentColor = FormaDesign.colorScheme.error.copy(alpha = 0.85f),
            iconSize = 20.dp
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HestiaSegmentedDateField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    icon: ImageVector,
    typeValue: Int,
    typeOptions: List<Int>,
    typeLabel: (Int) -> String,
    onTypeChange: (Int) -> Unit,
    indexBadge: Int? = null,
    onDelete: (() -> Unit)? = null
) {
    var showDatePicker by remember { mutableStateOf(false) }
    var showTypeMenu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .clickable { showDatePicker = true }
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(36.dp),
                contentAlignment = Alignment.Center
            ) {
                FormaCircleBadge(
                    size = 30.dp,
                    color = FormaDesign.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    contentColor = FormaDesign.colorScheme.onPrimaryContainer
                ) {
                    if (indexBadge != null) {
                        FormaText(
                            text = "$indexBadge",
                            style = FormaDesign.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = FormaDesign.colorScheme.primary
                        )
                    } else {
                        FormaIcon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = FormaDesign.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                FormaText(
                    text = label,
                    style = FormaDesign.typography.labelSmall,
                    color = FormaDesign.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(2.dp))
                if (value.isNotBlank()) {
                    FormaText(
                        text = value,
                        style = FormaDesign.typography.bodyLarge,
                        color = FormaDesign.colorScheme.onSurface
                    )
                } else {
                    FormaText(
                        text = stringResource(R.string.contact_edit_select_date),
                        style = FormaDesign.typography.bodyLarge,
                        color = FormaDesign.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                }
            }

            if (value.isNotEmpty()) {
                FormaIconButton(
                    onClick = { onValueChange("") },
                    icon = Icons.Default.Close,
                    modifier = Modifier.size(32.dp),
                    contentDescription = stringResource(R.string.action_clear),
                    contentColor = FormaDesign.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    iconSize = 18.dp
                )
            }
        }

        Box {
            FormaSurface(
                onClick = { showTypeMenu = true },
                shape = RoundedCornerShape(12.dp),
                color = FormaDesign.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, FormaDesign.colorScheme.outlineVariant.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FormaText(
                        text = typeLabel(typeValue),
                        style = FormaDesign.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = FormaDesign.colorScheme.onSurface
                    )
                    FormaIcon(
                        Icons.Default.ArrowDropDown,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = FormaDesign.colorScheme.onSurfaceVariant
                    )
                }
            }
            FormaDropdownMenu(
                expanded = showTypeMenu,
                onDismissRequest = { showTypeMenu = false }
            ) {
                typeOptions.forEach { option ->
                    FormaDropdownMenuItem(
                        text = { FormaText(typeLabel(option)) },
                        onClick = {
                            onTypeChange(option)
                            showTypeMenu = false
                        }
                    )
                }
            }
        }

        if (onDelete != null) {
            FormaIconButton(
                onClick = onDelete,
                icon = Icons.Default.RemoveCircleOutline,
                modifier = Modifier
                    .padding(start = 2.dp)
                    .size(36.dp),
                contentDescription = stringResource(R.string.action_delete),
                contentColor = FormaDesign.colorScheme.error.copy(alpha = 0.85f),
                iconSize = 20.dp
            )
        }
    }

    FormaDatePickerDialog(
        visible = showDatePicker,
        onDismiss = { showDatePicker = false },
        onDateSelected = { onValueChange(it) },
        initialDate = value.takeIf { it.isNotBlank() },
        confirmText = stringResource(R.string.action_done),
        dismissText = stringResource(R.string.action_cancel)
    )
}

@Composable
fun HestiaSegmentedRemovableField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    icon: ImageVector,
    indexBadge: Int? = null,
    onDelete: (() -> Unit)? = null,
    keyboardType: KeyboardType = KeyboardType.Text
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FormaTextField(
            value = value,
            onValueChange = onValueChange,
            label = label,
            modifier = Modifier.weight(1f),
            leadingContent = {
                Box(
                    modifier = Modifier.size(36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    FormaCircleBadge(
                        size = 30.dp,
                        color = FormaDesign.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        contentColor = FormaDesign.colorScheme.onPrimaryContainer
                    ) {
                        if (indexBadge != null) {
                            FormaText(
                                text = "$indexBadge",
                                style = FormaDesign.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = FormaDesign.colorScheme.primary
                            )
                        } else {
                            FormaIcon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = FormaDesign.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            },
            trailingIcon = if (value.isNotEmpty()) {
                {
                    FormaIconButton(
                        onClick = { onValueChange("") },
                        icon = Icons.Default.Close,
                        modifier = Modifier.size(32.dp),
                        contentDescription = stringResource(R.string.action_clear),
                        contentColor = FormaDesign.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        iconSize = 18.dp
                    )
                }
            } else null,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            singleLine = false,
            maxLines = 3,
            embedded = true
        )

        if (onDelete != null) {
            FormaIconButton(
                onClick = onDelete,
                icon = Icons.Default.RemoveCircleOutline,
                modifier = Modifier
                    .padding(end = 4.dp)
                    .size(40.dp),
                contentDescription = stringResource(R.string.action_delete),
                contentColor = FormaDesign.colorScheme.error.copy(alpha = 0.85f),
                iconSize = 22.dp
            )
        }
    }
}
