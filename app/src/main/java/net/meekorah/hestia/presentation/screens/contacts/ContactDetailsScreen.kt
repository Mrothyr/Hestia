package net.meekorah.hestia.presentation.screens.contacts

import android.widget.Toast
import net.meekorah.forma.component.FormaIconButton
import net.meekorah.forma.component.FormaTopBarIconButton
import net.meekorah.forma.component.FormaIconButton
import android.Manifest
import android.util.Log
import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.media.RingtoneManager
import android.telecom.TelecomManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.SimCard
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.NotificationImportant
import androidx.compose.material.icons.filled.NotificationImportant
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.compose.rememberAsyncImagePainter
import net.meekorah.hestia.R
import net.meekorah.hestia.presentation.screens.contacts.ContactsViewModel
import net.meekorah.hestia.util.*
import net.meekorah.hestia.domain.model.Contact
import net.meekorah.hestia.domain.model.EmailEntry
import net.meekorah.hestia.domain.model.PhoneNumberEntry
import net.meekorah.hestia.presentation.components.AddToContactBottomSheet
import net.meekorah.hestia.presentation.components.HestiaAvatar
import androidx.compose.foundation.layout.FlowRow
import net.meekorah.forma.component.FormaActionButton
import net.meekorah.forma.component.FormaActionButtonStyle
import net.meekorah.forma.component.FormaConfirmationDialog
import net.meekorah.forma.component.FormaFilterChip
import net.meekorah.forma.component.FormaTextField
import net.meekorah.forma.component.FormaDialog
import net.meekorah.forma.component.FormaDropdownMenu
import net.meekorah.forma.component.FormaDropdownMenuItem
import net.meekorah.forma.component.FormaExpressiveButton
import net.meekorah.forma.component.FormaExpressiveGroup
import net.meekorah.forma.component.FormaListItem
import net.meekorah.forma.component.FormaLoadingIndicatorView
import net.meekorah.forma.component.FormaSelectionDialog
import net.meekorah.forma.component.FormaSwitch
import net.meekorah.forma.component.FormaScrollToTopButton
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.generated.destinations.ContactEditScreenDestination
import com.ramcosta.composedestinations.generated.destinations.ContactSelectionScreenDestination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.launch
import net.meekorah.hestia.domain.repository.ContactsRepository
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinActivityViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Destination<RootGraph>
@Composable
fun ContactDetailsScreen(
    contactId: String? = null,
    phoneNumber: String? = null,
    navigator: DestinationsNavigator
) {
    val prefs = org.koin.compose.koinInject<net.meekorah.hestia.util.PreferenceManager>()
    val contactsRepo = koinInject<ContactsRepository>()
    val contactsViewModel: ContactsViewModel = koinActivityViewModel()
    val clipboardManager = LocalClipboardManager.current

    var fullContact by remember { mutableStateOf<Contact?>(null) }
    var isFullLoading by remember { mutableStateOf(true) }
    var refreshTrigger by remember { mutableIntStateOf(0) }

    val contactsById by contactsViewModel.contactsById.collectAsState()

    val scope = rememberCoroutineScope()

    var contactGroupIds by remember { mutableStateOf<List<Long>>(emptyList()) }
    var allGroups by remember { mutableStateOf<List<ContactsRepository.GroupInfo>>(emptyList()) }
    var showTagDialog by remember { mutableStateOf(false) }
    var tagRefreshTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(fullContact?.id, tagRefreshTrigger) {
        val cid = fullContact?.id ?: return@LaunchedEffect
        kotlinx.coroutines.Dispatchers.IO.let { io ->
            contactGroupIds = kotlinx.coroutines.withContext(io) { contactsRepo.getContactGroupIds(cid) }
            allGroups = kotlinx.coroutines.withContext(io) { contactsRepo.getAllGroups() }
        }
    }

    suspend fun loadContact(): Contact? {
        return try {
            val byId = if (contactId != null && contactId != "null") {
                contactsViewModel.getFullContactById(contactId)
            } else null
            if (byId != null) return byId
            if (phoneNumber != null) contactsViewModel.getFullContactByNumber(phoneNumber) else null
        } catch (e: Exception) {
            Log.e("ContactDetails", "Error: ${e.message}", e)
            null
        }
    }

    LaunchedEffect(refreshTrigger) {
        if (refreshTrigger > 0) {
            val updated = loadContact()
            if (updated != null) fullContact = updated
        }
    }

    LaunchedEffect(contactId, phoneNumber) {
        isFullLoading = true
        fullContact = loadContact()
        isFullLoading = false
    }

    LaunchedEffect(contactsById) {
        val targetId = fullContact?.id?.takeIf { it.isNotBlank() } ?: contactId
        if (targetId != null && targetId != "null") {
            val matching = contactsById[targetId]
            if (matching != null) {
                val updated = loadContact()
                if (updated != null) {
                    fullContact = updated
                } else {
                    fullContact = matching
                }
            } else if (contactsById.isNotEmpty() && contactId != null && contactId != "null") {
                navigator.navigateUp()
            }
        } else if (phoneNumber != null) {
            val updated = loadContact()
            if (updated != null) fullContact = updated
        }
    }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                scope.launch {
                    val updated = loadContact()
                    if (updated != null) fullContact = updated
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val unknownLabel = stringResource(R.string.label_unknown)
    val displayPhone = phoneNumber ?: fullContact?.phoneNumbers?.firstOrNull() ?: unknownLabel
    val displayName = fullContact?.formattedDisplayName ?: fullContact?.name ?: (if (phoneNumber != null && phoneNumber != unknownLabel) formatPhoneNumber(phoneNumber) else unknownLabel)
    val shareContactLabel = stringResource(R.string.contact_share)

    val context = LocalContext.current

    var showQrDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showFullScreenPhoto by remember { mutableStateOf(false) }
    var showNumberSelectionDialog by remember { mutableStateOf(false) }
    var isSocialExpanded by rememberSaveable { mutableStateOf(false) }
    var pendingSocialAction by remember { mutableStateOf<((String) -> Unit)?>(null) }
    var selectionTitle by remember { mutableStateOf("") }

    var favoriteNumber by remember { mutableStateOf<String?>(null) }
    var favoriteEmail by remember { mutableStateOf<String?>(null) }
    var addToContactNumber by remember { mutableStateOf<String?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val contactsVM: ContactsViewModel = koinActivityViewModel()

    var defaultSimId by remember { mutableStateOf<String?>(null) }
    var showSimSelectDialog by remember { mutableStateOf(false) }

    val telecomMgr = remember(context) { context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager }
    val phoneAccounts = remember(telecomMgr, context) {
        if (ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_PHONE_STATE
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            try {
                telecomMgr.callCapablePhoneAccounts
            } catch (e: SecurityException) {
                emptyList()
            }
        } else emptyList()
    }

    var isPriorityContact by remember(fullContact?.id, phoneNumber) {
        mutableStateOf(
            fullContact?.let {
                prefs.isPriorityContact(it.id, phoneNumber ?: it.phoneNumbers.firstOrNull())
            } ?: false
        )
    }

    LaunchedEffect(fullContact) {
        fullContact?.id?.let {
            favoriteNumber = prefs.getFavoriteNumber(it)
            favoriteEmail = prefs.getFavoriteEmail(it)
            defaultSimId = prefs.getDefaultSimForContact(it)
            isPriorityContact = prefs.isPriorityContact(it, phoneNumber ?: fullContact?.phoneNumbers?.firstOrNull())
        }
    }

    var blockedVersion by remember { mutableIntStateOf(0) }
    val knownNumbers = remember(fullContact, phoneNumber) {
        ((fullContact?.phoneNumbers ?: emptyList()) + listOfNotNull(phoneNumber)).distinct()
    }
    val blockedNumbers = remember(knownNumbers, blockedVersion) {
        knownNumbers.filter { BlockedNumbersManager.isBlocked(context, it) }.toSet()
    }
    val isNumberBlocked: (String) -> Boolean = { number ->
        blockedNumbers.any { areNumbersEqual(it, number) }
    }
    val contactNumbers = remember(fullContact, phoneNumber) {
        ((fullContact?.phoneNumbers ?: emptyList()) + listOfNotNull(phoneNumber)).filter { it.isNotBlank() }.distinct()
    }
    val contactBlocked = contactNumbers.isNotEmpty() && contactNumbers.all { isNumberBlocked(it) }

    val writeContactsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            fullContact?.let { contact ->
                val newFavorite = !contact.isFavorite
                fullContact = contact.copy(isFavorite = newFavorite)
                contactsViewModel.toggleFavorite(contact)
            }
        }
    }

    val isFavorite = fullContact?.isFavorite ?: false
    val listState = rememberLazyListState()
    val showButton by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 2
        }
    }

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val uri = result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            if (fullContact != null) {
                contactsViewModel.setCustomRingtone(fullContact!!.id, uri?.toString())
                fullContact = fullContact!!.copy(customRingtone = uri?.toString())
            }
        }
    }

    val settingsState by prefs.settingsChanged.collectAsState()

    val installedSocialApps = remember(context) { SocialUtils.getInstalledSocialApps(context) }
    val socialAppsDisplayMode = remember(settingsState) { prefs.getSocialAppsDisplayMode() }
    val availableSocialApps = remember(fullContact, installedSocialApps, socialAppsDisplayMode) {
        fullContact?.let { SocialUtils.getAvailableAppsForContact(it, installedSocialApps, socialAppsDisplayMode) }
            ?: installedSocialApps
    }
    val linkedSocialIds = remember(fullContact) {
        fullContact?.let { SocialUtils.getLinkedSocialIds(it) } ?: emptySet()
    }
    val webCommunities = remember(settingsState) { prefs.getWebCommunities() }
    val showCommunityScreenName = remember(settingsState) { prefs.isShowCommunityScreenName() }
    val matchedCommunities = remember(fullContact, webCommunities) {
        val fc = fullContact ?: return@remember emptyList()
        WebCommunityUtils.getMatchedCommunities(fc, webCommunities)
    }
    val matchedCommunityPrefixes = remember(matchedCommunities) {
        matchedCommunities.map { it.community.urlPrefix }.toSet()
    }

    val shareContactText = stringResource(R.string.contact_share_text, displayName, displayPhone)
    val shareContact = {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareContactText)
        }
        context.startActivity(Intent.createChooser(intent, shareContactLabel))
    }

    val onNumberActionClick = { action: (String) -> Unit, title: String ->
        val validNumbers = fullContact?.phoneNumbers?.filter { it.isNotBlank() } ?: emptyList()
        val defaultNum = favoriteNumber
        val matchingDefault = if (defaultNum != null) {
            validNumbers.find { areNumbersEqual(it, defaultNum) }
        } else null

        if (matchingDefault != null) {
            action(matchingDefault)
        } else if (validNumbers.size > 1) {
            selectionTitle = title
            pendingSocialAction = { action(it) }
            showNumberSelectionDialog = true
        } else {
            action(displayPhone)
        }
    }

    if (showSimSelectDialog && phoneAccounts.size > 1) {
        val unknownSimLabel = stringResource(R.string.sim_picker_unknown_sim)
        val askEveryTimeLabel = stringResource(R.string.sim_ask_every_time)
        val options = listOf<android.telecom.PhoneAccountHandle?>(null) + phoneAccounts

        FormaSelectionDialog(
            onDismissRequest = { showSimSelectDialog = false },
            title = stringResource(R.string.contact_default_sim),
            items = options,
            itemLabel = { handle ->
                if (handle == null) {
                    askEveryTimeLabel
                } else {
                    val account = telecomMgr.getPhoneAccount(handle)
                    account?.label?.toString()?.takeIf { it.isNotBlank() }
                        ?: ("SIM " + (phoneAccounts.indexOf(handle) + 1) + " (" + unknownSimLabel + ")")
                }
            },
            onItemSelected = { handle ->
                fullContact?.id?.let { cid ->
                    prefs.setDefaultSimForContact(cid, handle?.id)
                    defaultSimId = handle?.id
                }
            },
            itemSupporting = { handle ->
                if (handle == null) {
                    askEveryTimeLabel
                } else {
                    val account = telecomMgr.getPhoneAccount(handle)
                    val address = account?.address?.schemeSpecificPart
                    val desc = account?.shortDescription?.toString()
                    if (!address.isNullOrBlank()) address
                    else if (!desc.isNullOrBlank()) desc
                    else "Slot " + (phoneAccounts.indexOf(handle) + 1)
                }
            },
            icon = Icons.Outlined.SimCard,
            itemIcon = { Icons.Outlined.SimCard },
            isSelected = { handle -> handle?.id == defaultSimId }
        )
    }

    if (showDeleteDialog) {
        FormaConfirmationDialog(
            onDismissRequest = { showDeleteDialog = false },
            onConfirm = {
                val targetId = fullContact?.id?.takeIf { it.isNotBlank() } ?: contactId
                if (targetId != null) {
                    contactsVM.deleteContact(targetId)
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

    if (showNumberSelectionDialog && fullContact != null) {
        val mobileLabel = stringResource(R.string.label_mobile)
        FormaSelectionDialog(
            onDismissRequest = { showNumberSelectionDialog = false },
            title = selectionTitle,
            items = fullContact!!.phoneNumbers,
            itemLabel = { formatPhoneNumber(it) },
            onItemSelected = { pendingSocialAction?.invoke(it) },
            itemSupporting = { mobileLabel },
            icon = Icons.Default.Phone,
            itemIcon = { if (areNumbersEqual(favoriteNumber, it)) Icons.Default.CheckCircle else Icons.Default.Phone },
            isSelected = { areNumbersEqual(favoriteNumber, it) }
        )
    }

    if (showQrDialog) {
        FormaDialog(
            onDismissRequest = { showQrDialog = false },
            title = stringResource(R.string.contact_details_qr_title),
            icon = Icons.Default.QrCode
        ) {
            val vCard = remember(displayName, displayPhone, fullContact?.emails?.firstOrNull()) {
                QrCodeUtils.generateVCard(displayName, displayPhone, fullContact?.emails?.firstOrNull())
            }
            val qrBitmap = remember(vCard) { QrCodeUtils.generateQrCode(vCard, 600) }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                qrBitmap?.let {
                    Image(
                        bitmap = it.asImageBitmap(),
                        contentDescription = stringResource(R.string.contact_details_qr_content_desc),
                        modifier = Modifier
                            .size(240.dp)
                            .background(Color.White, RoundedCornerShape(12.dp))
                            .padding(12.dp)
                    )
                }

                Spacer(Modifier.height(16.dp))
                Text(
                    displayName,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
                Text(
                    formatPhoneNumber(displayPhone),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = {
                        showQrDialog = false
                        shareContact()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = shareContactLabel,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }

    if (showTagDialog && fullContact != null) {
        val availableGroups = remember(allGroups, contactGroupIds) {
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
                if (availableGroups.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        availableGroups.forEach { group ->
                            FormaFilterChip(
                                selected = false,
                                label = group.title,
                                onClick = {
                                    scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                        contactsRepo.addContactToGroup(fullContact!!.id, group.id)
                                        tagRefreshTrigger++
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
                                scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                    val accountName = account?.accountName ?: ""
                                    val accountType = account?.accountType ?: ""
                                    val newGroupId = contactsRepo.createGroup(accountName, accountType, name)
                                    if (newGroupId != null) {
                                        contactsRepo.addContactToGroup(fullContact!!.id, newGroupId)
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

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { },
                navigationIcon = {
                    Surface(
                        onClick = { navigator.navigateUp() },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(start = 12.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.action_back),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                },
                actions = {
                    if (fullContact != null) {
                        val fc = fullContact!!
                        FormaTopBarIconButton(
                            onClick = { showQrDialog = true },
                            icon = Icons.Default.Share,
                            contentDescription = shareContactLabel
                        )
                        Box {
                            FormaTopBarIconButton(
                                onClick = { showOverflowMenu = true },
                                icon = Icons.Default.MoreVert,
                                contentDescription = null
                            )
                            FormaDropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false }
                            ) {
                                FormaDropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_edit)) },
                                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        navigator.navigate(ContactEditScreenDestination(contactId = fc.id))
                                    }
                                )
                                FormaDropdownMenuItem(
                                    text = {
                                        Text(
                                            if (contactBlocked) stringResource(R.string.contact_unblock)
                                            else stringResource(R.string.contact_block)
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            if (contactBlocked) Icons.Default.CheckCircle else Icons.Default.Block,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        contactNumbers.forEach { number ->
                                            if (contactBlocked) {
                                                BlockedNumbersManager.unblock(context, number)
                                            } else {
                                                BlockedNumbersManager.block(context, number)
                                            }
                                        }
                                        blockedVersion++
                                    }
                                )
                                FormaDropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_delete)) },
                                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                                    destructive = true,
                                    onClick = {
                                        showOverflowMenu = false
                                        showDeleteDialog = true
                                    }
                                )
                            }
                        }
                    } else if (phoneNumber != null && phoneNumber != unknownLabel) {
                        FormaTopBarIconButton(
                            onClick = { showQrDialog = true },
                            icon = Icons.Default.Share,
                            contentDescription = shareContactLabel
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            if (isFullLoading) {
                FormaLoadingIndicatorView(modifier = Modifier.fillMaxSize())
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            HestiaAvatar(
                                name = displayName,
                                photoUri = fullContact?.photoUri,
                                iconSize = 64.dp,
                                modifier = Modifier
                                    .size(130.dp)
                                    .clip(CircleShape)
                                    .clickable { showFullScreenPhoto = true },
                                textStyle = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = displayName,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp)
                                    .basicMarquee()
                            )
                            fullContact?.nickname?.let { nickname ->
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = nickname,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    stickyHeader {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
                            shadowElevation = 0.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                            FormaExpressiveButton(
                                icon = Icons.Default.Call,
                                label = stringResource(R.string.contact_details_call),
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                size = 52.dp,
                                iconSize = 22.dp,
                                labelMaxLines = if (fullContact == null) 2 else 1,
                                onClick = {
                                    val num = if (fullContact == null) displayPhone else {
                                        val validNumbers = fullContact?.phoneNumbers?.filter { it.isNotBlank() } ?: emptyList()
                                        val defaultNum = favoriteNumber
                                        val matchingDefault = if (defaultNum != null) validNumbers.find { areNumbersEqual(it, defaultNum) } else null
                                        matchingDefault ?: validNumbers.firstOrNull() ?: displayPhone
                                    }
                                    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(num)}"))
                                    context.startActivity(intent)
                                },
                                modifier = Modifier.weight(1f)
                            )
                            FormaExpressiveButton(
                                icon = Icons.AutoMirrored.Filled.Message,
                                label = stringResource(R.string.action_message),
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                size = 52.dp,
                                iconSize = 22.dp,
                                labelMaxLines = if (fullContact == null) 2 else 1,
                                onClick = {
                                    val num = if (fullContact == null) displayPhone else {
                                        val validNumbers = fullContact?.phoneNumbers?.filter { it.isNotBlank() } ?: emptyList()
                                        val defaultNum = favoriteNumber
                                        val matchingDefault = if (defaultNum != null) validNumbers.find { areNumbersEqual(it, defaultNum) } else null
                                        matchingDefault ?: validNumbers.firstOrNull() ?: displayPhone
                                    }
                                    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(num)}"))
                                    context.startActivity(intent)
                                },
                                modifier = Modifier.weight(1f)
                            )
                            if (fullContact == null) {
                                FormaExpressiveButton(
                                    icon = Icons.Default.PersonAdd,
                                    label = stringResource(R.string.contact_add_to_contacts),
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    size = 52.dp,
                                    iconSize = 22.dp,
                                    labelMaxLines = 2,
                                    onClick = {
                                        addToContactNumber = displayPhone
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                val numberBlocked = isNumberBlocked(displayPhone)
                                FormaExpressiveButton(
                                    icon = if (numberBlocked) Icons.Default.LockOpen else Icons.Default.Block,
                                    label = if (numberBlocked) stringResource(R.string.action_unblock_number) else stringResource(
                                        R.string.action_block_number
                                    ),
                                    containerColor = if (numberBlocked) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
                                    size = 52.dp,
                                    iconSize = 22.dp,
                                    labelMaxLines = 2,
                                    onClick = {
                                        if (numberBlocked) {
                                            BlockedNumbersManager.unblock(context, displayPhone)
                                        } else {
                                            BlockedNumbersManager.block(context, displayPhone)
                                        }
                                        blockedVersion++
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                FormaExpressiveButton(
                                    icon = Icons.Default.VideoCall,
                                    label = stringResource(R.string.contact_details_video),
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    size = 52.dp,
                                    iconSize = 22.dp,
                                    onClick = {
                                        val num = run {
                                            val validNumbers = fullContact?.phoneNumbers?.filter { it.isNotBlank() } ?: emptyList()
                                            val defaultNum = favoriteNumber
                                            val matchingDefault = if (defaultNum != null) validNumbers.find { areNumbersEqual(it, defaultNum) } else null
                                            matchingDefault ?: validNumbers.firstOrNull() ?: displayPhone
                                        }
                                        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(num)}"))
                                        context.startActivity(intent)
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                FormaExpressiveButton(
                                    icon = if (isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                                    label = stringResource(R.string.content_desc_favorite),
                                    containerColor = if (isFavorite) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSecondaryContainer,
                                    size = 52.dp,
                                    iconSize = 22.dp,
                                    onClick = {
                                        fullContact?.let { contact ->
                                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
                                                val newFavorite = !contact.isFavorite
                                                fullContact = contact.copy(isFavorite = newFavorite)
                                                contactsViewModel.toggleFavorite(contact)
                                            } else {
                                                writeContactsLauncher.launch(Manifest.permission.WRITE_CONTACTS)
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                    item {
                        val lastUsed = fullContact?.id?.let { prefs.getLastUsedNumber(it) }
                        val mobileLabel = stringResource(R.string.label_mobile)
                        val bulletFavorite = stringResource(R.string.contact_bullet_favorite)
                        val bulletDefault = stringResource(R.string.contact_bullet_default)
                        val bulletRecent = stringResource(R.string.contact_bullet_recent)
                        FormaExpressiveGroup(
                            title = stringResource(R.string.contact_details_info_title),
                            icon = Icons.Default.Info
                        ) {
                            if (fullContact != null) {
                                val phoneEntries = remember(fullContact) {
                                    val fc = fullContact ?: return@remember emptyList()
                                    if (fc.phones.isNotEmpty()) fc.phones
                                    else deduplicateNumbers(fc.phoneNumbers).map { PhoneNumberEntry(it) }
                                }
                                phoneEntries.forEach { phoneEntry ->
                                    val number = phoneEntry.number
                                    val typeText =
                                        ContactTypeLabels.phoneTypeLabel(context, phoneEntry.type, phoneEntry.label)
                                    val isRecent = lastUsed != null && areNumbersEqual(lastUsed, number)
                                    val isFav = areNumbersEqual(favoriteNumber, number)

                                    item {
                                        var showMenu by remember { mutableStateOf(false) }

                                        Box {
                                            FormaListItem(
                                                headline = formatPhoneNumber(number),
                                                supporting = buildString {
                                                    append(typeText.ifBlank { mobileLabel })
                                                    if (isFav) append(bulletDefault)
                                                    if (isRecent) append(bulletRecent)
                                                },
                                                leadingIcon = Icons.Default.Phone,
                                                trailingIcon = if (isFav) Icons.Default.CheckCircle else if (isRecent) Icons.Default.History else null,
                                                isCompact = true,
                                                onClick = {
                                                    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(number)}"))
                                                    context.startActivity(intent)
                                                },
                                                onLongClick = { showMenu = true }
                                            )

                                            FormaDropdownMenu(
                                                expanded = showMenu,
                                                onDismissRequest = { showMenu = false }
                                            ) {
                                                FormaDropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            if (isFav) stringResource(R.string.contact_clear_default) else stringResource(
                                                                R.string.contact_set_as_default
                                                            )
                                                        )
                                                    },
                                                    onClick = {
                                                        showMenu = false
                                                        fullContact?.id?.let { cid ->
                                                            if (isFav) {
                                                                prefs.setFavoriteNumber(cid, null)
                                                                favoriteNumber = null
                                                            } else {
                                                                prefs.setFavoriteNumber(cid, number)
                                                                favoriteNumber = number
                                                            }
                                                        }
                                                    },
                                                    leadingIcon = {
                                                        Icon(
                                                            if (isFav) Icons.Default.RemoveCircleOutline else Icons.Default.CheckCircle,
                                                            null
                                                        )
                                                    }
                                                )
                                                FormaDropdownMenuItem(
                                                    text = { Text(stringResource(R.string.contact_copy_to_clipboard)) },
                                                    onClick = {
                                                        showMenu = false
                                                        clipboardManager.setText(AnnotatedString(number))
                                                    },
                                                    leadingIcon = { Icon(Icons.Default.ContentCopy, null) }
                                                )
                                                FormaDropdownMenuItem(
                                                    text = { Text(stringResource(R.string.action_message)) },
                                                    onClick = {
                                                        showMenu = false
                                                        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(number)}"))
                                                        context.startActivity(intent)
                                                    },
                                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.Message, null) }
                                                )
                                                val numberBlocked = isNumberBlocked(number)
                                                FormaDropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            if (numberBlocked) stringResource(R.string.action_unblock_number) else stringResource(
                                                                R.string.action_block_number
                                                            )
                                                        )
                                                    },
                                                    onClick = {
                                                        showMenu = false
                                                        if (numberBlocked) {
                                                            BlockedNumbersManager.unblock(context, number)
                                                        } else {
                                                            BlockedNumbersManager.block(context, number)
                                                        }
                                                        blockedVersion++
                                                    },
                                                    leadingIcon = {
                                                        Icon(
                                                            if (numberBlocked) Icons.Default.LockOpen else Icons.Default.Block,
                                                            null
                                                        )
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                                val emailEntries = remember(fullContact) {
                                    val fc = fullContact ?: return@remember emptyList()
                                    if (fc.emailEntries.isNotEmpty()) fc.emailEntries
                                    else fc.emails.map { EmailEntry(it) }
                                }
                                emailEntries.forEach { emailEntry ->
                                    val email = emailEntry.address
                                    val emailTypeText =
                                        ContactTypeLabels.emailTypeLabel(context, emailEntry.type, emailEntry.label)
                                    val isFav = email == favoriteEmail

                                    item {
                                        var showMenu by remember { mutableStateOf(false) }

                                        Box {
                                            FormaListItem(
                                                headline = email,
                                                supporting = emailTypeText.ifBlank { stringResource(R.string.label_email) } + if (isFav) bulletDefault else "",
                                                leadingIcon = Icons.Default.Email,
                                                trailingIcon = if (isFav) Icons.Default.CheckCircle else null,
                                                isCompact = true,
                                                onClick = {
                                                    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${Uri.encode(email)}"))
                                                    context.startActivity(intent)
                                                },
                                                onLongClick = { showMenu = true }
                                            )

                                            FormaDropdownMenu(
                                                expanded = showMenu,
                                                onDismissRequest = { showMenu = false }
                                            ) {
                                                FormaDropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            if (isFav) stringResource(R.string.contact_clear_default) else stringResource(
                                                                R.string.contact_set_as_default
                                                            )
                                                        )
                                                    },
                                                    onClick = {
                                                        showMenu = false
                                                        if (isFav) {
                                                            prefs.setFavoriteEmail(fullContact!!.id, null)
                                                            favoriteEmail = null
                                                        } else {
                                                            prefs.setFavoriteEmail(fullContact!!.id, email)
                                                            favoriteEmail = email
                                                        }
                                                    },
                                                    leadingIcon = {
                                                        Icon(
                                                            if (isFav) Icons.Default.RemoveCircleOutline else Icons.Default.CheckCircle,
                                                            null
                                                        )
                                                    }
                                                )
                                                FormaDropdownMenuItem(
                                                    text = { Text(stringResource(R.string.contact_copy_to_clipboard)) },
                                                    onClick = {
                                                        showMenu = false
                                                        clipboardManager.setText(AnnotatedString(email))
                                                    },
                                                    leadingIcon = { Icon(Icons.Default.ContentCopy, null) }
                                                )
                                            }
                                        }
                                    }
                                }

                                fullContact?.addressEntries?.filter { it.address.isNotBlank() }?.forEach { addressEntry ->
                                    item {
                                        FormaListItem(
                                            headline = addressEntry.address,
                                            supporting = ContactTypeLabels.postalAddressTypeLabel(
                                                context, addressEntry.type, addressEntry.label
                                            ).ifBlank { stringResource(R.string.label_address) },
                                            leadingIcon = Icons.Default.LocationOn,
                                            isCompact = true,
                                            onClick = {
                                                val intent = Intent(
                                                    Intent.ACTION_VIEW,
                                                    Uri.parse("geo:0,0?q=${Uri.encode(addressEntry.address)}")
                                                )
                                                context.startActivity(intent)
                                            }
                                        )
                                    }
                                }

                                fullContact?.events?.filter { it.date.isNotBlank() }?.forEach { event ->
                                    item {
                                        FormaListItem(
                                            headline = event.date,
                                            supporting = ContactTypeLabels.eventTypeLabel(context, event.type, event.label),
                                            leadingIcon = Icons.Default.Cake,
                                            isCompact = true,
                                            onClick = {
                                                fullContact?.let {
                                                    navigator.navigate(ContactEditScreenDestination(contactId = it.id))
                                                }
                                            }
                                        )
                                    }
                                }

                                fullContact?.organizations?.filter { it.company.isNotBlank() }?.forEach { org ->
                                    item {
                                        val orgSupporting = listOfNotNull(
                                            org.title?.takeIf { it.isNotBlank() },
                                            org.department?.takeIf { it.isNotBlank() }
                                        ).joinToString(" \u00b7 ")
                                        FormaListItem(
                                            headline = org.company,
                                            supporting = orgSupporting.ifBlank { stringResource(R.string.contact_edit_organization_header) },
                                            leadingIcon = Icons.Default.Work,
                                            isCompact = true,
                                            onClick = {
                                                fullContact?.let {
                                                    navigator.navigate(ContactEditScreenDestination(contactId = it.id))
                                                }
                                            }
                                        )
                                    }
                                }

                                fullContact?.websites?.filter { it.url.isNotBlank() }
                                    ?.filter { website -> matchedCommunityPrefixes.none { prefix -> website.url.startsWith(prefix, ignoreCase = true) } }
                                    ?.forEach { website ->
                                    item {
                                        FormaListItem(
                                            headline = website.url,
                                            supporting = ContactTypeLabels.websiteTypeLabel(context, website.type, website.label),
                                            leadingIcon = Icons.Default.Language,
                                            isCompact = true,
                                            onClick = {
                                                val intent = Intent(
                                                    Intent.ACTION_VIEW,
                                                    Uri.parse(website.url)
                                                )
                                                context.startActivity(intent)
                                            }
                                        )
                                    }
                                }

                                fullContact?.relations?.filter { it.name.isNotBlank() }?.forEach { relation ->
                                    item {
                                        FormaListItem(
                                            headline = relation.name,
                                            supporting = ContactTypeLabels.relationTypeLabel(context, relation.type, relation.label),
                                            leadingIcon = Icons.Default.Group,
                                            isCompact = true,
                                            onClick = {
                                                fullContact?.let {
                                                    navigator.navigate(ContactEditScreenDestination(contactId = it.id))
                                                }
                                            }
                                        )
                                    }
                                }
                            } else if (phoneNumber != null) {
                                item {
                                    FormaListItem(
                                        headline = formatPhoneNumber(phoneNumber),
                                        supporting = stringResource(R.string.label_mobile),
                                        leadingIcon = Icons.Default.Phone,
                                        isCompact = true,
                                        onClick = {
                                            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(phoneNumber)}"))
                                            context.startActivity(intent)
                                        },
                                        onLongClick = {
                                            clipboardManager.setText(AnnotatedString(phoneNumber))
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.number_copied_toast),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Notes section (contact notes only)
                    val hasContactNotes = fullContact != null && !fullContact!!.notes.isNullOrBlank()
                    if (hasContactNotes) {
                        item {
                            FormaExpressiveGroup(
                                title = stringResource(R.string.notes_and_reminders_title),
                                icon = Icons.Outlined.EditNote
                            ) {
                                item(key = "contact_notes_text") {
                                    val notesText = fullContact!!.notes!!
                                    FormaListItem(
                                        headline = notesText,
                                        supporting = stringResource(R.string.label_notes),
                                        leadingIcon = Icons.AutoMirrored.Filled.Notes,
                                        isCompact = true,
                                        headlineMaxLines = Int.MAX_VALUE,
                                        onClick = {
                                            fullContact?.let {
                                                navigator.navigate(ContactEditScreenDestination(contactId = it.id))
                                            }
                                        },
                                        onLongClick = {
                                            clipboardManager.setText(AnnotatedString(notesText))
                                            Toast.makeText(context, context.getString(R.string.contact_copy_to_clipboard), Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Tags section
                    if (fullContact != null && !fullContact!!.isOwnProfile) {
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
                                                        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                                            contactsRepo.removeContactFromGroup(fullContact!!.id, group.id)
                                                            tagRefreshTrigger++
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

                    // Social / messaging apps section
                    if (availableSocialApps.isNotEmpty()) {
                        item {
                            FormaExpressiveGroup(
                                title = stringResource(R.string.label_social_apps),
                                icon = Icons.AutoMirrored.Filled.Chat
                            ) {
                                item {
                                    val visibleApps = if (isSocialExpanded) availableSocialApps else availableSocialApps.take(4)
                                    val rows = visibleApps.chunked(4)

                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .animateContentSize()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        rows.forEach { rowApps ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                rowApps.forEach { app ->
                                                    val isLinked = app.id in linkedSocialIds
                                                    val isDimmed = socialAppsDisplayMode == 2 && !isLinked && linkedSocialIds.isNotEmpty()
                                                    val painter = rememberAsyncImagePainter(app.iconDrawable ?: app.assetIcon)
                                                    FormaExpressiveButton(
                                                        painter = painter,
                                                        label = app.name,
                                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                        size = 52.dp,
                                                        iconSize = 32.dp,
                                                        onClick = {
                                                            onNumberActionClick({ num -> app.action(context, num) }, app.name)
                                                        },
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .then(if (isDimmed) Modifier.alpha(0.4f) else Modifier)
                                                    )
                                                }
                                                val placeholders = 4 - rowApps.size
                                                repeat(placeholders) {
                                                    Spacer(modifier = Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                }

                                if (availableSocialApps.size > 4) {
                                    item {
                                        TextButton(
                                            onClick = { isSocialExpanded = !isSocialExpanded },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = if (isSocialExpanded) {
                                                    stringResource(R.string.contact_show_less)
                                                } else {
                                                    stringResource(R.string.contact_show_all_social_apps, availableSocialApps.size)
                                                },
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Web Communities section
                    if (matchedCommunities.isNotEmpty()) {
                        item {
                            FormaExpressiveGroup(
                                title = stringResource(R.string.label_web_communities),
                                icon = Icons.Outlined.Forum
                            ) {
                                item {
                                    val rows = matchedCommunities.chunked(4)
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        rows.forEach { rowItems ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                rowItems.forEach { match ->
                                                    val painter = rememberAsyncImagePainter(match.faviconUrl)
                                                    val communityLabel = if (showCommunityScreenName && match.screenName.isNotBlank()) {
                                                        match.screenName
                                                    } else {
                                                        match.community.name
                                                    }
                                                    FormaExpressiveButton(
                                                        painter = painter,
                                                        label = communityLabel,
                                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                        size = 52.dp,
                                                        iconSize = 32.dp,
                                                        onClick = {
                                                            val intent = Intent(
                                                                Intent.ACTION_VIEW,
                                                                Uri.parse(match.contactUrl)
                                                            )
                                                            context.startActivity(intent)
                                                        },
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }
                                                val placeholders = 4 - rowItems.size
                                                repeat(placeholders) {
                                                    Spacer(modifier = Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Personalization section (ringtone, SIM, priority)
                    val fc = fullContact
                    if (fc != null) {
                        item {
                            val defaultRingtoneLabel = stringResource(R.string.ringtone_default)
                            val customRingtoneLabel = stringResource(R.string.ringtone_custom)
                            val selectRingtoneLabel = stringResource(R.string.contact_select_ringtone)

                            val currentRingtone = fc.customRingtone?.let { uriStr ->
                                runCatching {
                                    RingtoneManager.getRingtone(context, Uri.parse(uriStr))?.getTitle(context)
                                }.getOrNull() ?: customRingtoneLabel
                            } ?: defaultRingtoneLabel

                            FormaExpressiveGroup(
                                title = stringResource(R.string.contact_personalization_title),
                                icon = Icons.Default.Tune
                            ) {
                                // Default SIM card (when Dual SIM)
                                if (phoneAccounts.size > 1) {
                                    val selectedHandle = phoneAccounts.find { it.id == defaultSimId }
                                    val unknownSimLabel = stringResource(R.string.sim_picker_unknown_sim)
                                    val promptLabel = stringResource(R.string.sim_ask_every_time)
                                    val simLabel = if (selectedHandle != null) {
                                        val account = telecomMgr.getPhoneAccount(selectedHandle)
                                        account?.label?.toString()?.takeIf { it.isNotBlank() }
                                            ?: ("SIM " + (phoneAccounts.indexOf(selectedHandle) + 1) + " (" + unknownSimLabel + ")")
                                    } else promptLabel

                                    item {
                                        FormaListItem(
                                            headline = stringResource(R.string.contact_default_sim),
                                            supporting = simLabel,
                                            leadingIcon = Icons.Outlined.SimCard,
                                            isCompact = true,
                                            trailingIcon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            onClick = { showSimSelectDialog = true }
                                        )
                                    }
                                }

                                // Custom Ringtone
                                item {
                                    FormaListItem(
                                        headline = stringResource(R.string.contact_custom_ringtone),
                                        supporting = currentRingtone,
                                        leadingIcon = Icons.Default.MusicNote,
                                        isCompact = true,
                                        trailingIcon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        onClick = {
                                            val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                                putExtra(
                                                    RingtoneManager.EXTRA_RINGTONE_TYPE,
                                                    RingtoneManager.TYPE_RINGTONE
                                                )
                                                putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, selectRingtoneLabel)
                                                putExtra(
                                                    RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                                                    fc.customRingtone?.let { Uri.parse(it) })
                                            }
                                            ringtonePickerLauncher.launch(intent)
                                        }
                                    )
                                }

                                // Priority Contact
                                item {
                                    FormaListItem(
                                        headline = stringResource(R.string.priority_contact_title),
                                        supporting = stringResource(R.string.priority_contact_summary),
                                        leadingIcon = if (isPriorityContact) Icons.Filled.NotificationImportant else Icons.Outlined.NotificationImportant,
                                        isCompact = true,
                                        trailingContent = {
                                            FormaSwitch(
                                                checked = isPriorityContact,
                                                onCheckedChange = { checked ->
                                                    isPriorityContact = checked
                                                    prefs.setPriorityContact(fc.id, fc.phoneNumbers.ifEmpty { listOfNotNull(phoneNumber) }, checked)
                                                }
                                            )
                                        },
                                        onClick = {
                                            val newChecked = !isPriorityContact
                                            isPriorityContact = newChecked
                                            prefs.setPriorityContact(fc.id, fc.phoneNumbers.ifEmpty { listOfNotNull(phoneNumber) }, newChecked)
                                        }
                                    )
                                }
                            }
                        }

                    }

                    item { Spacer(modifier = Modifier.height(48.dp)) }
                }
            }

            FormaScrollToTopButton(
                visible = showButton,
                onClick = {
                    scope.launch {
                        listState.animateScrollToItem(0)
                    }
                },
                contentDescription = stringResource(R.string.content_desc_scroll_to_top)
            )
        }

        if (addToContactNumber != null) {
            val targetPhone = addToContactNumber!!
            AddToContactBottomSheet(
                phoneNumber = targetPhone,
                onDismissRequest = { addToContactNumber = null },
                onCreateNewContact = {
                    addToContactNumber = null
                    navigator.navigate(
                        ContactEditScreenDestination(
                            initialPhone = targetPhone
                        )
                    )
                },
                onAddToExistingContact = {
                    addToContactNumber = null
                    navigator.navigate(
                        ContactSelectionScreenDestination(
                            title = context.getString(R.string.action_add_existing_contact),
                            initialPhoneToAssign = targetPhone
                        )
                    )
                }
            )
        }

        if (showFullScreenPhoto) {
            Dialog(
                onDismissRequest = { showFullScreenPhoto = false },
                properties = androidx.compose.ui.window.DialogProperties(
                    usePlatformDefaultWidth = false,
                    decorFitsSystemWindows = false
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                ) {
                    if (fullContact?.photoUri != null) {
                        AsyncImage(
                            model = fullContact?.photoUri,
                            contentDescription = displayName,
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable { showFullScreenPhoto = false },
                            contentScale = ContentScale.Fit
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable { showFullScreenPhoto = false },
                            contentAlignment = Alignment.Center
                        ) {
                            HestiaAvatar(
                                name = displayName,
                                photoUri = null,
                                iconSize = 96.dp,
                                modifier = Modifier.size(200.dp),
                                textStyle = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FormaIconButton(
                            onClick = { showFullScreenPhoto = false },
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            contentColor = Color.White
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
