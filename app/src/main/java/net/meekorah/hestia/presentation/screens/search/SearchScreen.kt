package net.meekorah.hestia.presentation.screens.search

import android.Manifest
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.PermissionStatus
import com.google.accompanist.permissions.rememberPermissionState
import net.meekorah.hestia.R
import net.meekorah.hestia.presentation.screens.contacts.ContactsViewModel
import net.meekorah.hestia.util.ContactUtils
import net.meekorah.hestia.util.PreferenceManager
import net.meekorah.hestia.util.formatPhoneNumber
import net.meekorah.hestia.presentation.components.LocalHestiaAvatarStyle
import net.meekorah.hestia.presentation.components.MenuTopAppBar
import net.meekorah.hestia.presentation.components.rememberHestiaAvatarStyle
import net.meekorah.hestia.presentation.components.hestiaSurfaceStyle
import net.meekorah.hestia.presentation.components.hestiaGroupedItemShape
import net.meekorah.forma.component.FormaExpressiveCard
import net.meekorah.forma.component.FormaListItem
import net.meekorah.forma.component.FormaLoadingIndicatorView
import net.meekorah.forma.shape.FormaMaterialShapes
import net.meekorah.forma.component.FormaSectionHeader
import net.meekorah.forma.shape.rememberFormaMorphShape
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.generated.destinations.ContactDetailsScreenDestination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinActivityViewModel
import androidx.compose.runtime.CompositionLocalProvider

@OptIn(ExperimentalPermissionsApi::class)
@Destination<RootGraph>
@Composable
fun SearchScreen(
    navigator: DestinationsNavigator
) {
    val permState = rememberPermissionState(Manifest.permission.READ_CONTACTS)
    val listState = rememberLazyListState()

    val avatarStyle = rememberHestiaAvatarStyle()

    CompositionLocalProvider(LocalHestiaAvatarStyle provides avatarStyle) {
        ContactSearchContent(
            navigator = navigator,
            isGranted = permState.status == PermissionStatus.Granted,
            onRequestPermission = { permState.launchPermissionRequest() },
            listState = listState
        )
    }
}

private enum class SearchTabFilter {
    ALL, CONTACTS, FAVORITES
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactSearchContent(
    navigator: DestinationsNavigator,
    isGranted: Boolean,
    onRequestPermission: () -> Unit,
    listState: androidx.compose.foundation.lazy.LazyListState
) {
    if (!isGranted) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.surface,
            topBar = {
                MenuTopAppBar(
                    text = stringResource(R.string.search_contacts_permission_title),
                    navigator = navigator
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.search_contacts_permission_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.search_contacts_permission_description),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    androidx.compose.material3.Button(
                        onClick = onRequestPermission,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(stringResource(R.string.action_grant_permission))
                    }
                }
            }
        }
        return
    }

    val contactsVM: ContactsViewModel = koinActivityViewModel()
    val contacts by contactsVM.allContacts.collectAsState()
    val isContactsLoading by contactsVM.isLoading.collectAsState()

    val prefs = koinInject<PreferenceManager>()
    val settingsState by prefs.settingsChanged.collectAsState()
    val displayOrder = remember(settingsState) { prefs.getInt(PreferenceManager.KEY_CONTACT_DISPLAY_ORDER, 0) }

    var query by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(SearchTabFilter.ALL) }

    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        contactsVM.fetchContacts()
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    val favoritesCount = remember(contacts) { contacts.count { it.isFavorite } }

    val filteredContacts = remember(query, contacts, selectedFilter, displayOrder) {
        val baseContacts = if (selectedFilter == SearchTabFilter.FAVORITES) {
            contacts.asSequence().filter { it.isFavorite }
        } else {
            contacts.asSequence()
        }

        if (query.isBlank()) {
            if (selectedFilter == SearchTabFilter.CONTACTS || selectedFilter == SearchTabFilter.FAVORITES) {
                baseContacts.take(100).toList()
            } else {
                emptyList()
            }
        } else {
            val cleanQuery = query.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
            baseContacts.filter {
                ContactUtils.matchesContact(it, query, cleanQuery, displayOrder)
            }.take(50).toList()
        }
    }

    val showContacts = selectedFilter == SearchTabFilter.ALL ||
        selectedFilter == SearchTabFilter.CONTACTS ||
        selectedFilter == SearchTabFilter.FAVORITES
    val totalResultsCount = if (showContacts) filteredContacts.size else 0
    val isFilterOrQueryActive = query.isNotBlank() || selectedFilter != SearchTabFilter.ALL

    val placeholderText = when (selectedFilter) {
        SearchTabFilter.CONTACTS -> "Search contacts\u2026"
        SearchTabFilter.FAVORITES -> "Search favorites\u2026"
        SearchTabFilter.ALL -> stringResource(R.string.search_contacts_placeholder)
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .padding(end = 12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (query.isEmpty()) {
                                    Text(
                                        text = placeholderText,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(focusRequester)
                                )
                            }
                            if (query.isNotEmpty() || selectedFilter != SearchTabFilter.ALL) {
                                Surface(
                                    onClick = {
                                        if (query.isNotEmpty()) {
                                            query = ""
                                        } else {
                                            selectedFilter = SearchTabFilter.ALL
                                        }
                                    },
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = stringResource(R.string.action_clear),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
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
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.action_back),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Filter chips when query or quick filter is active
                if (isFilterOrQueryActive) {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            FilterChip(
                                selected = selectedFilter == SearchTabFilter.ALL,
                                onClick = { selectedFilter = SearchTabFilter.ALL },
                                label = {
                                    val countSuffix = if (query.isNotBlank()) " (${filteredContacts.size})" else ""
                                    Text(stringResource(R.string.loc_all_countsuffix, countSuffix))
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedFilter == SearchTabFilter.CONTACTS,
                                onClick = {
                                    selectedFilter = if (selectedFilter == SearchTabFilter.CONTACTS && query.isBlank()) {
                                        SearchTabFilter.ALL
                                    } else {
                                        SearchTabFilter.CONTACTS
                                    }
                                },
                                label = {
                                    val count = if (selectedFilter == SearchTabFilter.CONTACTS || query.isNotBlank()) filteredContacts.size else contacts.size
                                    Text(stringResource(R.string.loc_contacts_count, count))
                                },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Contacts, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedFilter == SearchTabFilter.FAVORITES,
                                onClick = {
                                    selectedFilter = if (selectedFilter == SearchTabFilter.FAVORITES && query.isBlank()) {
                                        SearchTabFilter.ALL
                                    } else {
                                        SearchTabFilter.FAVORITES
                                    }
                                },
                                label = {
                                    val count = if (selectedFilter == SearchTabFilter.FAVORITES) filteredContacts.size else favoritesCount
                                    Text(stringResource(R.string.loc_favorites_count, count))
                                },
                                leadingIcon = {
                                    Icon(Icons.Outlined.StarOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    AnimatedContent(
                        targetState = when {
                            !isFilterOrQueryActive -> 1
                            isContactsLoading && contacts.isEmpty() -> 0
                            totalResultsCount == 0 -> 2
                            else -> 3
                        },
                        transitionSpec = {
                            fadeIn() togetherWith fadeOut()
                        },
                        label = "SearchContentState"
                    ) { state ->
                        when (state) {
                            0 -> FormaLoadingIndicatorView()
                            1 -> {
                                // Welcome Screen
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    item {
                                        FormaExpressiveCard {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(20.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                                            ) {
                                                Surface(
                                                    shape = rememberFormaMorphShape(FormaMaterialShapes.Cookie12Sided, FormaMaterialShapes.Circle) { 0.25f },
                                                    color = MaterialTheme.colorScheme.primaryContainer,
                                                    modifier = Modifier.size(56.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            Icons.Default.Search,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                            modifier = Modifier.size(28.dp)
                                                        )
                                                    }
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = stringResource(R.string.search_contacts_title),
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                    Text(
                                                        text = stringResource(R.string.search_type_to_start),
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    item {
                                        Text(
                                            text = stringResource(R.string.search_quick_filters),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                                        )
                                    }

                                    item {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Surface(
                                                onClick = {
                                                    selectedFilter = SearchTabFilter.CONTACTS
                                                    focusRequester.requestFocus()
                                                    keyboardController?.show()
                                                },
                                                shape = RoundedCornerShape(16.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(14.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Contacts,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(24.dp)
                                                    )
                                                    Spacer(modifier = Modifier.height(6.dp))
                                                    Text(
                                                        text = stringResource(R.string.search_contacts_action),
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        textAlign = TextAlign.Center
                                                    )
                                                }
                                            }

                                            Surface(
                                                onClick = {
                                                    selectedFilter = SearchTabFilter.FAVORITES
                                                    focusRequester.requestFocus()
                                                    keyboardController?.show()
                                                },
                                                shape = RoundedCornerShape(16.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(14.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.StarOutline,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.secondary,
                                                        modifier = Modifier.size(24.dp)
                                                    )
                                                    Spacer(modifier = Modifier.height(6.dp))
                                                    Text(
                                                        text = stringResource(R.string.search_favorites_action),
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        textAlign = TextAlign.Center
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            2 -> {
                                // No Results State
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    FormaExpressiveCard {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(28.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Surface(
                                                shape = rememberFormaMorphShape(FormaMaterialShapes.Cookie9Sided, FormaMaterialShapes.Circle) { 0.25f },
                                                color = MaterialTheme.colorScheme.surfaceVariant,
                                                modifier = Modifier.size(64.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.SearchOff,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(32.dp)
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(16.dp))
                                            Text(
                                                text = stringResource(R.string.search_no_results_title),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                textAlign = TextAlign.Center
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = stringResource(R.string.search_no_results_hint),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }
                            3 -> {
                                val surfaceStyle = hestiaSurfaceStyle()
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    if (showContacts && filteredContacts.isNotEmpty()) {
                                        item {
                                            val headerTitle = if (selectedFilter == SearchTabFilter.FAVORITES) {
                                                "Favorites (${filteredContacts.size})"
                                            } else {
                                                "${stringResource(R.string.nav_contacts)} (${filteredContacts.size})"
                                            }
                                            FormaSectionHeader(
                                                title = headerTitle,
                                                modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
                                                contentPadding = PaddingValues(horizontal = 4.dp)
                                            )
                                        }

                                        val showCards = surfaceStyle.showCards
                                        itemsIndexed(
                                            filteredContacts,
                                            key = { _, c -> "contact_${c.id}" },
                                            contentType = { _, _ -> "contact" }
                                        ) { index, contact ->
                                            val shape = hestiaGroupedItemShape(index, filteredContacts.size)
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                Surface(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    shape = if (showCards) shape else androidx.compose.ui.graphics.RectangleShape,
                                                    color = if (showCards) MaterialTheme.colorScheme.surfaceContainerLow else Color.Transparent
                                                ) {
                                                    val displayName = if (contact.name.isNotBlank() && contact.name != stringResource(R.string.label_unknown) && contact.name != "Unnamed") {
                                                        ContactUtils.formatContactName(contact, displayOrder)
                                                    } else {
                                                        contact.emails.firstOrNull()
                                                            ?: contact.emailEntries.firstOrNull()?.address
                                                            ?: contact.phoneNumbers.firstOrNull()?.let { formatPhoneNumber(it) }
                                                            ?: contact.name.ifBlank { stringResource(R.string.label_unknown) }
                                                    }
                                                    FormaListItem(
                                                        headline = displayName,
                                                        supporting = buildString {
                                                            contact.nickname?.let { append("$it \u2022 ") }
                                                            contact.phoneNumbers.firstOrNull()?.let { append(formatPhoneNumber(it)) }
                                                        }.ifEmpty { null },
                                                        avatarName = displayName,
                                                        photoUri = contact.photoUri,
                                                        onClick = {
                                                            navigator.navigate(ContactDetailsScreenDestination(contactId = contact.id))
                                                        }
                                                    )
                                                }
                                                if (!showCards && index < filteredContacts.size - 1) {
                                                    HorizontalDivider(
                                                        modifier = Modifier.padding(horizontal = 16.dp),
                                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
