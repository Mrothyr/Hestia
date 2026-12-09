package net.meekorah.hestia.presentation.screens.contacts

import net.meekorah.forma.LocalCardRoundness
import net.meekorah.forma.shape.formaCornerDp

import androidx.compose.material.icons.outlined.MergeType
import net.meekorah.forma.component.FormaFloatingActionButton

import android.Manifest
import android.accounts.Account
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import net.meekorah.hestia.domain.model.Contact
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import net.meekorah.hestia.R
import net.meekorah.hestia.util.PreferenceManager
import net.meekorah.hestia.util.ContactUtils
import net.meekorah.hestia.presentation.components.AZListScroll
import net.meekorah.forma.component.FormaConfirmationDialog
import net.meekorah.forma.component.FormaDialog
import net.meekorah.forma.component.FormaDialogAction
import net.meekorah.forma.component.FormaFilterChip
import net.meekorah.forma.component.FormaFullScreenLoadingIndicator
import net.meekorah.forma.component.FormaPullToRefreshIndicator
import net.meekorah.forma.component.FormaScrollToTopButton
import net.meekorah.forma.component.LocalScrollToTopBottomPadding
import net.meekorah.hestia.presentation.components.LocalHestiaAvatarStyle
import net.meekorah.hestia.presentation.components.MeCard
import net.meekorah.hestia.presentation.components.rememberHestiaAvatarStyle
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.generated.destinations.*
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinActivityViewModel


@OptIn(ExperimentalPermissionsApi::class, ExperimentalMaterial3Api::class)
@Destination<RootGraph>
@Composable
fun ContactScreen(navigator: DestinationsNavigator) {
    ContactScreenContent(navigator)
}

@OptIn(ExperimentalPermissionsApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ContactScreenContent(
    navigator: DestinationsNavigator,
    onSelectionStateChange: ((Boolean, (@Composable () -> Unit)?) -> Unit)? = null
) {
    val permState = rememberMultiplePermissionsState(
        listOf(
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.WRITE_CONTACTS
        )
    )
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val contactsVM: ContactsViewModel = koinActivityViewModel()

    var selectedIds by remember { mutableStateOf(setOf<String>()) }

    BackHandler(enabled = selectedIds.isNotEmpty()) {
        selectedIds = emptySet()
    }

    val showButton by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 2
        }
    }

    val availableAccounts by contactsVM.availableAccounts.collectAsState()
    val contacts by contactsVM.filteredContacts.collectAsState()
    val isSelecting = selectedIds.isNotEmpty()
    val allSelected = contacts.isNotEmpty() && selectedIds.size >= contacts.size

    val batchActionBar: @Composable () -> Unit = {
        BatchActionBar(
            selectedCount = selectedIds.size,
            onClear = { selectedIds = emptySet() },
            onSelectAll = if (contacts.isNotEmpty()) {
                {
                    selectedIds = if (allSelected) emptySet() else contacts.map { it.id }.toSet()
                }
            } else null,
            allSelected = allSelected,
            onDelete = {
                contactsVM.deleteContacts(selectedIds.toList())
                selectedIds = emptySet()
            },
            onMove = { account ->
                contactsVM.moveContacts(selectedIds.toList(), account)
                selectedIds = emptySet()
            },
            onMoveToPrivate = {
                contactsVM.moveContacts(
                    selectedIds.toList(),
                    android.accounts.Account("private", "net.meekorah.hestia.private")
                )
                selectedIds = emptySet()
            },
            availableAccounts = availableAccounts
        )
    }

    LaunchedEffect(isSelecting, selectedIds.size, availableAccounts, allSelected) {
        onSelectionStateChange?.invoke(isSelecting, if (isSelecting) batchActionBar else null)
    }

    val avatarStyle = rememberHestiaAvatarStyle()

    CompositionLocalProvider(LocalHestiaAvatarStyle provides avatarStyle) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
        topBar = {
            if (onSelectionStateChange != null) {
                if (!isSelecting) {
                    AccountFilterBar(contactsVM)
                }
            } else {
                Column {
                    AnimatedContent(
                        targetState = isSelecting,
                        transitionSpec = {
                            (fadeIn() + expandVertically()) togetherWith (fadeOut() + shrinkVertically())
                        },
                        label = "TopBarTransition"
                    ) { selecting ->
                        if (!selecting) {
                            AccountFilterBar(contactsVM)
                        } else {
                            batchActionBar()
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            if (selectedIds.isEmpty()) {
                val fabBottomPadding = LocalScrollToTopBottomPadding.current
                FormaFloatingActionButton(
                    onClick = {
                        navigator.navigate(ContactEditScreenDestination())
                    },
                    modifier = Modifier.padding(bottom = fabBottomPadding)
                ) {
                    Icon(Icons.Default.PersonAdd, stringResource(R.string.action_add_contact))
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0)
    ) { innerPadding ->
        Box (
            modifier = Modifier.padding(innerPadding).fillMaxSize()
        ) {
            ContactContent(
                navigator = navigator,
                isGranted = permState.allPermissionsGranted,
                onRequestPermission = { permState.launchMultiplePermissionRequest() },
                listState = listState,
                selectedIds = selectedIds,
                onToggleSelection = { id ->
                    selectedIds = if (selectedIds.contains(id)) {
                        selectedIds - id
                    } else {
                        selectedIds + id
                    }
                }
            )

            FormaScrollToTopButton(
                visible = showButton && selectedIds.isEmpty(),
                onClick = {
                    scope.launch {
                        listState.animateScrollToItem(0)
                    }
                }
            )
        }
    }
}
}

@Composable
fun AccountFilterBar(viewModel: ContactsViewModel) {
    val accounts by viewModel.availableAccounts.collectAsState()
    val selectedAccount by viewModel.selectedAccount.collectAsState()
    val showPrivateOnly by viewModel.showPrivateOnly.collectAsState()
    val showLocalOnly by viewModel.showLocalOnly.collectAsState()

    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            FormaFilterChip(stringResource(R.string.filter_all), selectedAccount == null && !showPrivateOnly && !showLocalOnly, {
                viewModel.selectAccount(null)
                viewModel.setShowPrivateOnly(false)
                viewModel.setShowLocalOnly(false)
            }, isAllFilter = true)
        }
        item {
            FormaFilterChip(stringResource(R.string.label_local_memory), showLocalOnly, {
                viewModel.setShowLocalOnly(!showLocalOnly)
            })
        }
        item {
            FormaFilterChip(stringResource(R.string.contact_filter_private), showPrivateOnly, {
                viewModel.setShowPrivateOnly(!showPrivateOnly)
            })
        }
        items(accounts) { account ->
            FormaFilterChip(ContactUtils.getFriendlyAccountName(LocalContext.current, account), selectedAccount == account, {
                viewModel.selectAccount(if (selectedAccount == account) null else account)
            })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchActionBar(
    selectedCount: Int,
    onClear: () -> Unit,
    onDelete: () -> Unit,
    onMove: (Account?) -> Unit,
    onMoveToPrivate: () -> Unit,
    availableAccounts: List<Account>,
    onSelectAll: (() -> Unit)? = null,
    allSelected: Boolean = false
) {
    var showMoveDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(
                WindowInsets.statusBars
                    .union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClear) {
                Icon(Icons.Default.Close, stringResource(R.string.action_clear_selection))
            }
            Text(
                text = pluralStringResource(R.plurals.selection_count_selected, selectedCount, selectedCount),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f).padding(start = 8.dp)
            )
            if (onSelectAll != null) {
                IconButton(onClick = onSelectAll) {
                    Icon(
                        imageVector = if (allSelected) Icons.Default.Deselect else Icons.Default.SelectAll,
                        contentDescription = stringResource(
                            if (allSelected) R.string.action_select_none else R.string.action_select_all
                        )
                    )
                }
            }
            IconButton(onClick = { showMoveDialog = true }) {
                Icon(Icons.AutoMirrored.Filled.DriveFileMove, stringResource(R.string.content_desc_move))
            }
            IconButton(onClick = { showDeleteConfirmDialog = true }) {
                Icon(Icons.Default.Delete, stringResource(R.string.action_delete))
            }
        }
    }

    if (showDeleteConfirmDialog) {
        FormaConfirmationDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            onConfirm = {
                showDeleteConfirmDialog = false
                onDelete()
            },
            title = stringResource(R.string.contact_delete_dialog_title),
            message = pluralStringResource(R.plurals.selection_count_selected, selectedCount, selectedCount),
            confirmLabel = stringResource(R.string.action_delete),
            dismissLabel = stringResource(R.string.action_cancel),
            icon = Icons.Default.Delete,
            isDestructive = true
        )
    }

    if (showMoveDialog) {
        FormaDialog(
            onDismissRequest = { showMoveDialog = false },
            title = stringResource(R.string.contact_move_to_storage),
            icon = Icons.AutoMirrored.Filled.DriveFileMove,
            dismissAction = FormaDialogAction(
                label = stringResource(R.string.action_cancel),
                onClick = { showMoveDialog = false }
            )
        ) {
            Surface(
                onClick = {
                    onMoveToPrivate()
                    showMoveDialog = false
                },
                shape = RoundedCornerShape(16.dp),
                color = Color.Transparent,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.size(40.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Lock, null, modifier = Modifier.size(20.dp))
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(
                            stringResource(R.string.contact_move_private_storage_title),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            stringResource(R.string.contact_move_private_storage_supporting),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Surface(
                onClick = {
                    onMove(null)
                    showMoveDialog = false
                },
                shape = RoundedCornerShape(16.dp),
                color = Color.Transparent,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.size(40.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.CloudOff, null, modifier = Modifier.size(20.dp))
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(
                            stringResource(R.string.label_local_memory),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            stringResource(R.string.contact_move_local_memory_supporting),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            availableAccounts.forEachIndexed { index, account ->
                Surface(
                    onClick = {
                        onMove(account)
                        showMoveDialog = false
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Transparent,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier.size(40.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(ContactUtils.getAccountIcon(account), null, modifier = Modifier.size(20.dp))
                            }
                        }
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text(
                                ContactUtils.getFriendlyAccountName(LocalContext.current, account),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                account.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactContent(
    navigator: DestinationsNavigator,
    isGranted: Boolean,
    onRequestPermission: () -> Unit,
    listState: androidx.compose.foundation.lazy.LazyListState,
    selectedIds: Set<String>,
    onToggleSelection: (String) -> Unit
) {
    val contactsVM: ContactsViewModel = koinActivityViewModel()
    val prefs = koinInject<PreferenceManager>()
    val settingsState by prefs.settingsChanged.collectAsState()
    val isContactCardEnabled = remember(settingsState) { prefs.isContactManagementCardEnabled() }

    val isLoading by contactsVM.isLoading.collectAsState()
    val contacts by contactsVM.filteredContacts.collectAsState()
    val groupedContacts by contactsVM.groupedContacts.collectAsState()
    val duplicateGroups by contactsVM.duplicateGroups.collectAsState()
    val isMerging by contactsVM.isMerging.collectAsState()
    val ownProfile by contactsVM.ownProfile.collectAsState()
    val isProfileSyncEnabled = remember(settingsState) { prefs.isOwnProfileSyncEnabled() }

    var showMergeAllDialog by remember { mutableStateOf(false) }

    LaunchedEffect(isGranted) {
        if (isGranted && contacts.isEmpty()) {
            contactsVM.fetchContacts()
        }
    }

    val pullToRefreshState = rememberPullToRefreshState()

    val showTopCard = selectedIds.isEmpty() && isContactCardEnabled
    val topCardHeader: (@Composable () -> Unit)? = if (showTopCard || isProfileSyncEnabled) {
        {
            if (isProfileSyncEnabled && selectedIds.isEmpty()) {
                MeCard(
                    profile = ownProfile,
                    onClick = {
                        val profileId = ownProfile?.id
                        if (profileId != null) {
                            navigator.navigate(ContactDetailsScreenDestination(contactId = profileId))
                        } else {
                            navigator.navigate(ContactEditScreenDestination())
                        }
                    }
                )
            }
            if (showTopCard) {
                ContactManagementTopCard(
                    duplicateGroups = duplicateGroups,
                    isMerging = isMerging,
                    onOpenManagement = {
                        navigator.navigate(ContactManagementScreenDestination)
                    },
                    onMergeAll = {
                        showMergeAllDialog = true
                    },
                    onHideCard = {
                        prefs.setContactManagementCardEnabled(false)
                    }
                )
            }
        }
    } else null

    PullToRefreshBox(
        isRefreshing = isLoading && contacts.isNotEmpty(),
        onRefresh = { contactsVM.fetchContacts() },
        modifier = Modifier.fillMaxSize(),
        state = pullToRefreshState,
        indicator = {
            FormaPullToRefreshIndicator(
                state = pullToRefreshState,
                isRefreshing = isLoading && contacts.isNotEmpty()
            )
        }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (isGranted) {
                if (isLoading && contacts.isEmpty()) {
                    FormaFullScreenLoadingIndicator(modifier = Modifier.fillMaxSize())
                } else if (contacts.isEmpty()) {
                    EmptyContactsState()
                } else {
                    AZListScroll(
                        contacts = contacts,
                        navigator = navigator,
                        listState = listState,
                        selectedIds = selectedIds,
                        onToggleSelection = onToggleSelection,
                        grouped = groupedContacts,
                        header = topCardHeader
                    )
                }
            } else {
                PermissionRequiredState(onRequestPermission)
            }
        }
    }

    if (showMergeAllDialog) {
        FormaConfirmationDialog(
            onDismissRequest = { showMergeAllDialog = false },
            onConfirm = {
                showMergeAllDialog = false
                contactsVM.mergeAllDuplicates()
            },
            title = stringResource(R.string.contact_management_merge_all_confirm_title),
            message = stringResource(R.string.contact_management_merge_all_confirm_msg, duplicateGroups.size),
            confirmLabel = stringResource(R.string.contact_management_merge_all),
            dismissLabel = stringResource(R.string.action_cancel),
            icon = Icons.Outlined.MergeType
        )
    }
}

@Composable
fun EmptyContactsState() {
    val roundness = LocalCardRoundness.current
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(formaCornerDp(32, roundness)),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.size(120.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    modifier = Modifier.size(64.dp),
                    imageVector = Icons.Default.PersonSearch,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.contacts_empty_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = stringResource(R.string.empty_state_try_clearing_filters),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp)
        )
    }
}

@Composable
fun PermissionRequiredState(onRequestPermission: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.size(120.dp),
            shadowElevation = 0.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    modifier = Modifier.size(64.dp),
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            modifier = Modifier.padding(horizontal = 32.dp),
            textAlign = TextAlign.Center,
            text = stringResource(R.string.contacts_permission_rationale),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(32.dp))
        Button(
            onClick = onRequestPermission,
            shape = RoundedCornerShape(24.dp),
            elevation = ButtonDefaults.buttonElevation(0.dp)
        ) {
            Text(stringResource(R.string.action_grant_permission_lower))
        }
    }
}

@Composable
fun ContactManagementTopCard(
    duplicateGroups: List<List<Contact>>,
    onOpenManagement: () -> Unit,
    onMergeAll: () -> Unit,
    modifier: Modifier = Modifier,
    isMerging: Boolean = false,
    onHideCard: (() -> Unit)? = null
) {
    val totalDuplicates = duplicateGroups.sumOf { it.size }
    val totalSets = duplicateGroups.size
    val hasDuplicates = duplicateGroups.isNotEmpty()

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = if (hasDuplicates) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f))
        } else null
    ) {
        Column(
            modifier = Modifier
                .clickable(onClick = onOpenManagement)
                .padding(14.dp)
        ) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(
                            color = if (hasDuplicates) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.8f)
                            else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (hasDuplicates) Icons.Outlined.MergeType else Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = if (hasDuplicates) MaterialTheme.colorScheme.onErrorContainer
                        else MaterialTheme.colorScheme.primary
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (hasDuplicates) stringResource(R.string.contact_management_duplicates_title)
                            else stringResource(R.string.contact_management_card_clean),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (hasDuplicates) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurface
                        )
                        if (hasDuplicates) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            ) {
                                Text(
                                    text = stringResource(R.string.loc_totalduplicates, totalDuplicates),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (hasDuplicates) {
                            stringResource(R.string.contact_management_duplicates_found, totalDuplicates, totalSets)
                        } else {
                            stringResource(R.string.contact_management_card_clean_sub)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (onHideCard != null) {
                    IconButton(
                        onClick = onHideCard,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.loc_dismiss),
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (hasDuplicates) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onOpenManagement,
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.contact_management_card_review),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Button(
                        onClick = onMergeAll,
                        enabled = !isMerging,
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        )
                    ) {
                        if (isMerging) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = MaterialTheme.colorScheme.onError,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                Icons.Outlined.MergeType,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.contact_management_merge_all),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.loc_manage_storage_tools),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        Icons.Default.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}
