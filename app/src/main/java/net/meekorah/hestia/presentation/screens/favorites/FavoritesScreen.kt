package net.meekorah.hestia.presentation.screens.favorites

import net.meekorah.forma.LocalCardRoundness
import net.meekorah.forma.shape.formaCornerDp

import android.Manifest
import android.content.pm.PackageManager
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.navigation.NavController
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.PermissionStatus
import com.google.accompanist.permissions.rememberPermissionState
import net.meekorah.hestia.R
import net.meekorah.hestia.presentation.screens.contacts.ContactsViewModel
import net.meekorah.hestia.util.ContactUtils
import net.meekorah.hestia.util.PreferenceManager
import net.meekorah.hestia.util.formatPhoneNumber
import net.meekorah.hestia.domain.model.Contact
import net.meekorah.forma.component.FormaAvatar
import net.meekorah.forma.component.FormaTonalIconButton
import net.meekorah.forma.component.rememberGridDragDropState
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.generated.destinations.ContactDetailsScreenDestination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinActivityViewModel

@OptIn(ExperimentalPermissionsApi::class)
@Destination<RootGraph>
@Composable
fun FavoritesScreen(navController: NavController, navigator: DestinationsNavigator) {
    FavoritesScreenContent(navController, navigator)
}

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun FavoritesScreenContent(
    navController: NavController,
    navigator: DestinationsNavigator,
    showTopBar: Boolean = true
) {
    val permState = rememberPermissionState(Manifest.permission.READ_CONTACTS)
    val isGranted = permState.status == PermissionStatus.Granted

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0)
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            if (!isGranted) {
                EmptyPermissionState(
                    onGrantClick = { permState.launchPermissionRequest() }
                )
            } else {
                FavoritesGridContent(navigator)
            }
        }
    }
}

@Composable
private fun EmptyPermissionState(onGrantClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val roundness = LocalCardRoundness.current
        Surface(
            shape = RoundedCornerShape(formaCornerDp(32, roundness)),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.size(120.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    modifier = Modifier.size(64.dp),
                    imageVector = Icons.Default.Star,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.favorites_permission_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.favorites_permission_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onGrantClick,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
        ) {
            Text(
                text = stringResource(R.string.action_grant_permission),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavoritesGridContent(navigator: DestinationsNavigator) {
    val contactsVM: ContactsViewModel = koinActivityViewModel()
    val prefs = koinInject<PreferenceManager>()
    val settingsState by prefs.settingsChanged.collectAsState()
    val allContacts by contactsVM.allContacts.collectAsState()
    val gridState = rememberLazyGridState()
    val view = LocalView.current
    var showAddSheet by remember { mutableStateOf(false) }
    var isGridView by rememberSaveable { mutableStateOf(prefs.isFavoritesViewAsGrid()) }
    var query by rememberSaveable { mutableStateOf("") }

    // Scroll direction tracking for grid
    var scrollingUp by remember { mutableStateOf(true) }
    LaunchedEffect(gridState) {
        var previousIndex = gridState.firstVisibleItemIndex
        var previousOffset = gridState.firstVisibleItemScrollOffset
        snapshotFlow { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset }
            .collect { (index, offset) ->
                scrollingUp = if (index != previousIndex) {
                    index < previousIndex
                } else {
                    offset < previousOffset
                }
                previousIndex = index
                previousOffset = offset
            }
    }

    val showSearchBar = scrollingUp || gridState.firstVisibleItemIndex == 0 || query.isNotBlank()

    val context = LocalContext.current
    var pendingFavContact by remember { mutableStateOf<Contact?>(null) }
    val writeContactsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            pendingFavContact?.let {
                contactsVM.toggleFavorite(it)
                pendingFavContact = null
            }
        }
    }

    val toggleFavoriteWithPermission: (Contact) -> Unit = { contact ->
        if (contact.isPrivate || ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            contactsVM.toggleFavorite(contact)
        } else {
            pendingFavContact = contact
            writeContactsLauncher.launch(Manifest.permission.WRITE_CONTACTS)
        }
    }

    LaunchedEffect(Unit) {
        if (allContacts.isEmpty()) {
            contactsVM.fetchContacts()
        }
    }

    val displayOrder = remember(settingsState) {
        prefs.getInt(PreferenceManager.KEY_CONTACT_DISPLAY_ORDER, 0)
    }

    val favorites = remember(allContacts, settingsState) {
        val favContacts = allContacts.filter { it.isFavorite }
        val order = prefs.getFavoritesOrder()
        favContacts.sortedWith(compareBy<Contact> { contact ->
            val index = order.indexOf(contact.id)
            if (index != -1) index else Int.MAX_VALUE
        }.thenBy { it.name })
    }

    val items = remember { mutableStateListOf<Contact>().apply { addAll(favorites) } }
    LaunchedEffect(favorites) {
        if (items.map { it.id }.toSet() != favorites.map { it.id }.toSet()) {
            items.clear()
            items.addAll(favorites)
        } else {
            val byId = favorites.associateBy { it.id }
            for (i in items.indices) byId[items[i].id]?.let { items[i] = it }
        }
    }

    // Filtered items for search
    val filteredItems = remember(items.toList(), query, displayOrder) {
        if (query.isBlank()) items.toList()
        else items.filter { ContactUtils.matchesContact(it, query, displayOrder = displayOrder) }
    }

    var isEditing by remember { mutableStateOf(false) }
    LaunchedEffect(items.isEmpty()) {
        if (items.isEmpty()) isEditing = false
    }

    val dragDropState = rememberGridDragDropState(gridState) { from, to ->
        items.add(to, items.removeAt(from))
    }
    LaunchedEffect(dragDropState) {
        while (true) {
            val diff = dragDropState.scrollChannel.receive()
            gridState.scrollBy(diff)
        }
    }

    if (items.isEmpty()) {
        EmptyFavoritesState(onAddClick = { showAddSheet = true })
        if (showAddSheet) {
            AddFavoriteBottomSheet(
                contacts = allContacts.filter { !it.isFavorite },
                displayOrder = displayOrder,
                onDismiss = { showAddSheet = false },
                onAddFavorite = { contact ->
                    contactsVM.toggleFavorite(contact)
                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                }
            )
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Collapsible search bar
        AnimatedVisibility(
            visible = showSearchBar,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = stringResource(R.string.search_favorites_hint),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = { query = "" },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Default.Clear,
                                contentDescription = stringResource(R.string.action_clear),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 16.dp, top = 6.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isEditing) {
                        stringResource(R.string.favorites_drag_to_reorder)
                    } else {
                        stringResource(R.string.recents_favorites)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                ) {
                    Text(
                        text = if (filteredItems.size == 1) {
                            stringResource(R.string.favorites_one_pill)
                        } else {
                            stringResource(R.string.favorites_count_pill, filteredItems.size)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FormaTonalIconButton(
                    onClick = {
                        isGridView = !isGridView
                        prefs.setFavoritesViewAsGrid(isGridView)
                    },
                    icon = if (isGridView) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                    contentDescription = if (isGridView) stringResource(R.string.favorites_switch_to_list) else stringResource(R.string.favorites_switch_to_grid),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    iconSize = 18.dp,
                    modifier = Modifier.size(36.dp)
                )

                if (!isEditing) {
                    FormaTonalIconButton(
                        onClick = { showAddSheet = true },
                        icon = Icons.Default.Add,
                        contentDescription = stringResource(R.string.favorites_add_action),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.size(36.dp)
                    )
                }

                FormaTonalIconButton(
                    onClick = {
                        if (isEditing) {
                            prefs.setFavoritesOrder(items.map { it.id })
                        }
                        isEditing = !isEditing
                    },
                    icon = if (isEditing) Icons.Default.Check else Icons.Outlined.Edit,
                    contentDescription = if (isEditing) stringResource(R.string.action_done) else stringResource(R.string.action_edit),
                    containerColor = if (isEditing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = if (isEditing) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
                    iconSize = 18.dp,
                    modifier = Modifier.size(36.dp)
                )
            }
        }

        LazyVerticalGrid(
            state = gridState,
            columns = if (isGridView) GridCells.Adaptive(minSize = 108.dp) else GridCells.Fixed(1),
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (isEditing) {
                        Modifier.pointerInput(dragDropState) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { offset -> dragDropState.onDragStart(offset) },
                                onDrag = { change, offset ->
                                    change.consume()
                                    dragDropState.onDrag(offset)
                                },
                                onDragEnd = {
                                    dragDropState.onDragInterrupted()
                                    prefs.setFavoritesOrder(items.map { it.id })
                                },
                                onDragCancel = { dragDropState.onDragInterrupted() }
                            )
                        }
                    } else {
                        Modifier
                    }
                ),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 100.dp),
            horizontalArrangement = Arrangement.spacedBy(if (isGridView) 10.dp else 0.dp),
            verticalArrangement = Arrangement.spacedBy(if (isGridView) 12.dp else 8.dp)
        ) {
            itemsIndexed(
                filteredItems,
                key = { _, contact -> "fav_${contact.id}" },
                contentType = { _, _ -> if (isGridView) "favorite_grid" else "favorite_list" }
            ) { index, contact ->
                val dragging = index == dragDropState.draggingItemIndex
                val itemModifier = if (dragging) {
                    Modifier
                        .zIndex(1f)
                        .graphicsLayer {
                            translationX = dragDropState.draggingItemOffset.x
                            translationY = dragDropState.draggingItemOffset.y
                            scaleX = 1.05f
                            scaleY = 1.05f
                        }
                } else {
                    Modifier.animateItem()
                }

                if (isGridView) {
                    ExpressiveFavoriteCard(
                        modifier = itemModifier,
                        contact = contact,
                        displayOrder = displayOrder,
                        isEditing = isEditing,
                        isDragging = dragging,
                        onUnfavorite = {
                            toggleFavoriteWithPermission(contact)
                            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                        },
                        onOpen = {
                            navigator.navigate(ContactDetailsScreenDestination(contactId = contact.id))
                        }
                    )
                } else {
                    ExpressiveFavoriteListItem(
                        modifier = itemModifier,
                        contact = contact,
                        displayOrder = displayOrder,
                        isEditing = isEditing,
                        isDragging = dragging,
                        onUnfavorite = {
                            toggleFavoriteWithPermission(contact)
                            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                        },
                        onOpen = {
                            navigator.navigate(ContactDetailsScreenDestination(contactId = contact.id))
                        }
                    )
                }
            }
        }
    }

    if (showAddSheet) {
        AddFavoriteBottomSheet(
            contacts = allContacts.filter { !it.isFavorite },
            displayOrder = displayOrder,
            onDismiss = { showAddSheet = false },
            onAddFavorite = { contact ->
                toggleFavoriteWithPermission(contact)
                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            }
        )
    }
}

@Composable
private fun ExpressiveFavoriteCard(
    contact: Contact,
    displayOrder: Int,
    isEditing: Boolean,
    isDragging: Boolean,
    onUnfavorite: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "favoriteWiggle")
    val wiggle by infiniteTransition.animateFloat(
        initialValue = -1.2f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(140, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wiggle"
    )

    val roundness = LocalCardRoundness.current
    val cardShape = RoundedCornerShape(formaCornerDp(24, roundness))
    val avatarShape = RoundedCornerShape(formaCornerDp(24, roundness))

    Card(
        onClick = { if (!isEditing) onOpen() },
        shape = cardShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = 2.dp,
            pressedElevation = 6.dp
        ),
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                if (isEditing && !isDragging) rotationZ = wiggle
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isEditing) {
                    Surface(
                        onClick = onUnfavorite,
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .size(30.dp),
                        shape = RoundedCornerShape(formaCornerDp(12, roundness)),
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        tonalElevation = 2.dp
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Remove,
                                contentDescription = stringResource(R.string.content_desc_remove_favorite),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.width(30.dp))
                }
            }

            Surface(
                shape = avatarShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(84.dp)
            ) {
                FormaAvatar(
                    name = contact.name,
                    photoUri = contact.photoUri,
                    textStyle = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(avatarShape),
                    shape = avatarShape
                )
            }

            Text(
                text = ContactUtils.formatContactName(contact, displayOrder),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun ExpressiveFavoriteListItem(
    contact: Contact,
    displayOrder: Int,
    isEditing: Boolean,
    isDragging: Boolean,
    onUnfavorite: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "favoriteListWiggle")
    val wiggle by infiniteTransition.animateFloat(
        initialValue = -0.8f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(
            animation = tween(140, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "listWiggle"
    )

    val roundness = LocalCardRoundness.current
    val cardShape = RoundedCornerShape(formaCornerDp(20, roundness))
    val avatarShape = RoundedCornerShape(formaCornerDp(16, roundness))

    Card(
        onClick = { if (!isEditing) onOpen() },
        shape = cardShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = 1.dp,
            pressedElevation = 4.dp
        ),
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                if (isEditing && !isDragging) rotationZ = wiggle
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isEditing) {
                Surface(
                    onClick = onUnfavorite,
                    modifier = Modifier.size(32.dp),
                    shape = RoundedCornerShape(formaCornerDp(12, roundness)),
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    tonalElevation = 2.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Remove,
                            contentDescription = stringResource(R.string.content_desc_remove_favorite),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Surface(
                shape = avatarShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(50.dp)
            ) {
                FormaAvatar(
                    name = contact.name,
                    photoUri = contact.photoUri,
                    textStyle = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(avatarShape),
                    shape = avatarShape
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = ContactUtils.formatContactName(contact, displayOrder),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val primaryNumber = contact.phoneNumbers.firstOrNull { it.isNotBlank() }
                if (!primaryNumber.isNullOrBlank()) {
                    Text(
                        text = formatPhoneNumber(primaryNumber),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isEditing) {
                Icon(
                    imageVector = Icons.Default.DragHandle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(end = 4.dp)
                        .size(24.dp)
                )
            }
        }
    }
}

@Composable
private fun EmptyFavoritesState(onAddClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val roundness = LocalCardRoundness.current
        Surface(
            shape = RoundedCornerShape(formaCornerDp(32, roundness)),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.size(120.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    modifier = Modifier.size(64.dp),
                    imageVector = Icons.Default.Star,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.favorites_empty_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.favorites_empty_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onAddClick,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.favorites_add_empty_button),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddFavoriteBottomSheet(
    contacts: List<Contact>,
    displayOrder: Int,
    onDismiss: () -> Unit,
    onAddFavorite: (Contact) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val filteredContacts = remember(contacts, searchQuery, displayOrder) {
        if (searchQuery.isBlank()) {
            contacts.sortedBy { it.name }
        } else {
            contacts.filter { contact ->
                ContactUtils.matchesContact(contact, searchQuery, displayOrder = displayOrder)
            }.sortedBy { it.name }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.favorites_add_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${filteredContacts.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(14.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text(
                        stringResource(R.string.search_contacts),
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = stringResource(R.string.content_desc_clear_search)
                            )
                        }
                    }
                },
                shape = RoundedCornerShape(16.dp),
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedBorderColor = Color.Transparent,
                    focusedBorderColor = MaterialTheme.colorScheme.primary
                )
            )

            Spacer(Modifier.height(14.dp))

            if (filteredContacts.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.favorites_no_contacts_found),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(
                        filteredContacts,
                        key = { _, contact -> "sheet_fav_${contact.id}" },
                        contentType = { _, _ -> "sheet_contact" }
                    ) { _, contact ->
                        Surface(
                            onClick = {
                                onAddFavorite(contact)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                FormaAvatar(
                                    name = contact.name,
                                    photoUri = contact.photoUri,
                                    textStyle = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.size(42.dp)
                                )

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ContactUtils.formatContactName(contact, displayOrder),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val phone = contact.phoneNumbers.firstOrNull() ?: ""
                                    if (phone.isNotBlank()) {
                                        Text(
                                            text = formatPhoneNumber(phone),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                FormaTonalIconButton(
                                    onClick = {
                                        onAddFavorite(contact)
                                        onDismiss()
                                    },
                                    icon = Icons.Default.Add,
                                    contentDescription = stringResource(R.string.action_add_to_favorites),
                                    shape = CircleShape,
                                    iconSize = 18.dp,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
