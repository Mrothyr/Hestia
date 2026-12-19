package net.meekorah.hestia.presentation.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.meekorah.hestia.R
import net.meekorah.hestia.data.shadow.ConnectorRegistry
import net.meekorah.hestia.domain.model.Contact
import net.meekorah.forma.component.formaSurfaceStyle
import net.meekorah.hestia.util.ContactUtils
import net.meekorah.hestia.util.PreferenceManager
import net.meekorah.hestia.util.formatPhoneNumber
import com.ramcosta.composedestinations.generated.destinations.ContactDetailsScreenDestination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import net.meekorah.forma.FormaDesign
import net.meekorah.forma.LocalCardRoundness
import net.meekorah.forma.component.FormaAvatar
import net.meekorah.forma.component.FormaCircleBadge
import net.meekorah.forma.component.FormaListItem
import net.meekorah.forma.component.FormaSurface
import net.meekorah.forma.component.FormaText
import net.meekorah.forma.component.FormaDivider
import net.meekorah.forma.component.FormaIcon
import net.meekorah.forma.component.FormaGroupedCardContainer
import net.meekorah.forma.component.FormaSectionHeader
import net.meekorah.forma.shape.formaCornerDp
import kotlinx.coroutines.launch

@Composable
@OptIn(ExperimentalFoundationApi::class)
fun ContactListView(
    contacts: List<Contact>,
    navigator: DestinationsNavigator,
    modifier: Modifier = Modifier,
    viewMode: Int = 0,
    listState: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(),
    gridState: LazyGridState = rememberLazyGridState(),
    selectedIds: Set<String> = emptySet(),
    onToggleSelection: (String) -> Unit = {},
    grouped: Map<Char, List<Contact>>? = null,
    header: (@Composable () -> Unit)? = null,
    showLargePhotos: Boolean = false,
    showAlphabetBar: Boolean = true
) {
    val prefs = org.koin.compose.koinInject<PreferenceManager>()
    val settingsState by prefs.settingsChanged.collectAsState()

    val displayOrder = remember(settingsState) { prefs.getInt(PreferenceManager.KEY_CONTACT_DISPLAY_ORDER, 0) }

    if (viewMode == 1) {
        ContactGridContent(
            contacts = contacts,
            navigator = navigator,
            gridState = gridState,
            selectedIds = selectedIds,
            onToggleSelection = onToggleSelection,
            displayOrder = displayOrder,
            header = header,
            modifier = modifier
        )
    } else {
        ContactListContent(
            contacts = contacts,
            navigator = navigator,
            listState = listState,
            selectedIds = selectedIds,
            onToggleSelection = onToggleSelection,
            grouped = grouped,
            header = header,
            showLargePhotos = showLargePhotos,
            showAlphabetBar = showAlphabetBar,
            displayOrder = displayOrder,
            modifier = modifier
        )
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun ContactGridContent(
    contacts: List<Contact>,
    navigator: DestinationsNavigator,
    gridState: LazyGridState,
    selectedIds: Set<String>,
    onToggleSelection: (String) -> Unit,
    displayOrder: Int,
    header: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier
) {
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(108.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 100.dp, top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (header != null) {
            item(
                key = "grid_header",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                header()
            }
        }

        items(
            items = contacts,
            key = { it.id }
        ) { contact ->
            ContactGridCard(
                contact = contact,
                displayOrder = displayOrder,
                isSelected = selectedIds.contains(contact.id),
                onClick = {
                    if (selectedIds.isNotEmpty()) {
                        onToggleSelection(contact.id)
                    } else {
                        navigator.navigate(
                            ContactDetailsScreenDestination(contactId = contact.id)
                        )
                    }
                },
                onLongClick = { onToggleSelection(contact.id) }
            )
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun ContactListContent(
    contacts: List<Contact>,
    navigator: DestinationsNavigator,
    listState: androidx.compose.foundation.lazy.LazyListState,
    selectedIds: Set<String>,
    onToggleSelection: (String) -> Unit,
    grouped: Map<Char, List<Contact>>?,
    header: (@Composable () -> Unit)?,
    showLargePhotos: Boolean,
    showAlphabetBar: Boolean,
    displayOrder: Int,
    modifier: Modifier = Modifier
) {
    val prefs = org.koin.compose.koinInject<PreferenceManager>()
    val settingsState by prefs.settingsChanged.collectAsState()

    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val hapticScrollEnabled = prefs.getBoolean(PreferenceManager.KEY_HAPTIC_LIST_SCROLL, false)

    val showSectionHeaders = remember(settingsState) { prefs.isShowContactSectionHeaders() }

    val finalGrouped = remember(contacts, grouped, showAlphabetBar) {
        if (!showAlphabetBar) return@remember linkedMapOf('\u0000' to contacts)
        if (grouped != null) return@remember grouped

        val mainGroups = contacts.groupBy {
            val sortKey = ContactUtils.getContactSortKey(it, displayOrder)
            val firstChar = sortKey.firstOrNull()?.uppercaseChar() ?: '#'
            if (firstChar.isLetter()) firstChar else '#'
        }.toMutableMap()

        val finalMap = linkedMapOf<Char, List<Contact>>()

        mainGroups.keys.filter { it.isLetter() }.sorted().forEach { char ->
            finalMap[char] = mainGroups[char]!!
        }

        val hashGroup = mainGroups['#']
        if (hashGroup != null) finalMap['#'] = hashGroup

        finalMap
    }

    val (flatContactIndices, totalFlatCount, lastContactId) = remember(finalGrouped) {
        val map = mutableMapOf<String, Int>()
        var idx = 0
        var lastId: String? = null
        finalGrouped.values.forEach { group ->
            group.forEach { contact ->
                map[contact.id] = idx
                idx++
                lastId = contact.id
            }
        }
        Triple(map, idx, lastId)
    }

    val alphabetIndices = remember(finalGrouped, header != null, showSectionHeaders) {
        val map = mutableMapOf<Char, Int>()
        var currentIndex = if (header != null) 1 else 0
        finalGrouped.entries.forEachIndexed { groupIndex, (char, contactsForChar) ->
            map[char] = currentIndex
            if (showSectionHeaders) {
                currentIndex += 1
            }
            currentIndex += contactsForChar.size
        }
        map
    }

    val scope = rememberCoroutineScope()
    var draggingChar by remember { mutableStateOf<Char?>(null) }

    val scrollingChar by remember {
        derivedStateOf {
            val firstVisible = listState.firstVisibleItemIndex
            alphabetIndices.entries
                .filter { it.value <= firstVisible }
                .maxByOrNull { it.value }
                ?.key ?: alphabetIndices.keys.firstOrNull()
        }
    }

    val surfaceStyle = formaSurfaceStyle()
    val showCards = surfaceStyle.showCards

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = if (showCards && showAlphabetBar) 28.dp else 16.dp, top = 4.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(if (showCards) 0.dp else 8.dp)
        ) {
            if (header != null) {
                item(key = "header_top") {
                    header()
                }
            }

            finalGrouped.entries.forEachIndexed { groupIndex, (initial, contactsForChar) ->
                if (showSectionHeaders && showAlphabetBar) {
                    item(key = "header_$initial", contentType = "header") {
                        FormaSectionHeader(
                        title = initial.toString(),
                        modifier = Modifier.padding(
                            start = 16.dp,
                            end = 16.dp,
                            top = if (groupIndex == 0 && header == null) 4.dp else 16.dp,
                            bottom = 4.dp
                        )
                    )
                }
                }

                itemsIndexed(
                    items = contactsForChar,
                    key = { _, contact -> contact.id },
                    contentType = { _, _ -> "contact" }
                ) { index, contact ->
                    val itemIndex = if (showSectionHeaders) index else (flatContactIndices[contact.id] ?: index)
                    val itemTotal = if (showSectionHeaders) contactsForChar.size else totalFlatCount
                    val isSelected = selectedIds.contains(contact.id)

                    val displayName = if (contact.name.isNotBlank() && contact.name != stringResource(R.string.label_unknown) && contact.name != stringResource(R.string.label_unnamed)) {
                        ContactUtils.formatContactName(contact, displayOrder)
                    } else {
                        contact.emails.firstOrNull()
                            ?: contact.emailEntries.firstOrNull()?.address
                            ?: contact.phoneNumbers.firstOrNull()?.let { formatPhoneNumber(it) }
                            ?: contact.name.ifBlank { stringResource(R.string.label_unknown) }
                    }

                    val avatarNameValue = if (contact.name.isNotBlank() && contact.name != stringResource(R.string.label_unknown) && contact.name != stringResource(R.string.label_unnamed)) {
                        contact.name
                    } else {
                        contact.emails.firstOrNull() ?: contact.phoneNumbers.firstOrNull() ?: ""
                    }

                    val avatarSize = if (showLargePhotos) 64.dp else 40.dp

                    val primaryPhone = contact.phoneNumbers.firstOrNull()?.let { formatPhoneNumber(it) }

                    val surfaceColor = FormaDesign.colorScheme.surfaceContainerLow
                    val listContext = LocalContext.current
                    val countryBrush = if (!isSelected)
                        net.meekorah.hestia.util.contactCountryBrush(contact, surfaceColor, listContext)
                    else null

                    val itemContainerColor = if (isSelected)
                        FormaDesign.colorScheme.secondaryContainer
                    else if (countryBrush != null)
                        Color.Transparent
                    else
                        Color.Unspecified

                    val listItem: @Composable () -> Unit = {
                        FormaListItem(
                            headline = displayName,
                            supporting = primaryPhone,
                            containerColor = itemContainerColor,
                            leadingContent = {
                                if (isSelected) {
                                    FormaSurface(
                                        modifier = Modifier.size(avatarSize),
                                        shape = FormaDesign.shapes.medium,
                                        color = FormaDesign.colorScheme.primary
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            FormaIcon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                tint = FormaDesign.colorScheme.onPrimary,
                                                modifier = Modifier.size(if (showLargePhotos) 28.dp else 20.dp)
                                            )
                                        }
                                    }
                                } else {
                                    FormaAvatar(
                                        name = avatarNameValue,
                                        photoUri = contact.photoUri,
                                        modifier = Modifier.size(avatarSize)
                                    )
                                }
                            },
                            trailingContent = null,
                            onClick = {
                                if (selectedIds.isNotEmpty()) {
                                    onToggleSelection(contact.id)
                                } else {
                                    navigator.navigate(ContactDetailsScreenDestination(contactId = contact.id))
                                }
                            },
                            onLongClick = {
                                onToggleSelection(contact.id)
                            },
                            selected = isSelected,
                            isCompact = false
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (showCards) Modifier.padding(horizontal = 16.dp) else Modifier)
                    ) {
                        if (showCards) {
                            FormaGroupedCardContainer(
                                index = itemIndex,
                                total = itemTotal,
                                containerColor = if (isSelected) FormaDesign.colorScheme.secondaryContainer
                                    else if (countryBrush != null) Color.Transparent
                                    else FormaDesign.colorScheme.surfaceContainerLow,
                                modifier = if (countryBrush != null) Modifier.background(countryBrush) else Modifier
                            ) {
                                listItem()
                            }
                        } else {
                            if (countryBrush != null) {
                                Box(modifier = Modifier.background(countryBrush)) {
                                    listItem()
                                }
                            } else {
                                listItem()
                            }

                            val showDivider = if (showSectionHeaders) {
                                index < contactsForChar.size - 1
                            } else {
                                lastContactId != contact.id
                            }
                            if (showDivider) {
                                FormaDivider(Modifier.padding(horizontal = 16.dp))
                            }
                        }
                    }
                }

            }
        }

        if (showAlphabetBar) AlphabetSideBar(
            alphabet = alphabetIndices.keys.toList(),
            selectedChar = draggingChar ?: scrollingChar,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 4.dp),
            onLetterSelected = { char ->
                if (draggingChar != char) {
                    draggingChar = char
                    if (hapticScrollEnabled) {
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                    }
                    val index = alphabetIndices[char] ?: return@AlphabetSideBar
                    scope.launch { listState.scrollToItem(index) }
                }
            },
            onDragEnd = { draggingChar = null }
        )

        if (showAlphabetBar && draggingChar != null) {
            FormaSurface(
                modifier = Modifier
                    .size(100.dp)
                    .align(Alignment.Center),
                shape = RoundedCornerShape(40.dp),
                color = FormaDesign.colorScheme.primaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    FormaText(
                        text = draggingChar.toString(),
                        style = FormaDesign.typography.displayLarge,
                        color = FormaDesign.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ContactGridCard(
    contact: Contact,
    displayOrder: Int,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val roundness = LocalCardRoundness.current
    val cardShape = RoundedCornerShape(formaCornerDp(24, roundness))
    val avatarShape = RoundedCornerShape(formaCornerDp(24, roundness))

    val surfaceColor = FormaDesign.colorScheme.surfaceContainerLow
    val gridContext = LocalContext.current
    val countryBrush = if (!isSelected)
        net.meekorah.hestia.util.contactCountryBrush(contact, surfaceColor, gridContext)
    else null

    val baseColor = if (isSelected)
        FormaDesign.colorScheme.secondaryContainer
    else if (countryBrush != null)
        Color.Transparent
    else
        surfaceColor

    Card(
        shape = cardShape,
        colors = CardDefaults.cardColors(
            containerColor = baseColor
        ),
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (countryBrush != null) Modifier
                    .clip(cardShape)
                    .background(countryBrush)
                else Modifier
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box {
                FormaSurface(
                    shape = avatarShape,
                    color = FormaDesign.colorScheme.primaryContainer,
                    modifier = Modifier.size(84.dp)
                ) {
                    FormaAvatar(
                        name = contact.name,
                        photoUri = contact.photoUri,
                        textStyle = FormaDesign.typography.headlineSmall,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(avatarShape),
                        shape = avatarShape
                    )
                }

                if (isSelected) {
                    FormaCircleBadge(
                        modifier = Modifier
                            .align(Alignment.BottomEnd),
                        size = 24.dp,
                        color = FormaDesign.colorScheme.primary
                    ) {
                        FormaIcon(
                            Icons.Default.Check,
                            contentDescription = null,
                            tint = FormaDesign.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else if (ConnectorRegistry.needsCompanion(contact.accountType)) {
                    FormaCircleBadge(
                        modifier = Modifier
                            .align(Alignment.BottomEnd),
                        size = 18.dp,
                        color = FormaDesign.colorScheme.tertiaryContainer
                    ) {
                        FormaIcon(
                            Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = FormaDesign.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }

            FormaText(
                text = ContactUtils.formatContactName(contact, displayOrder),
                style = FormaDesign.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                color = FormaDesign.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun AlphabetSideBar(
    alphabet: List<Char>,
    selectedChar: Char?,
    modifier: Modifier = Modifier,
    onLetterSelected: (Char) -> Unit,
    onDragEnd: () -> Unit
) {
    var columnHeight by remember { mutableStateOf(0) }

    FormaSurface(
        modifier = modifier
            .width(24.dp)
            .wrapContentHeight()
            .onGloballyPositioned { columnHeight = it.size.height }
            .pointerInput(alphabet) {
                detectVerticalDragGestures(
                    onDragStart = { offset ->
                        if (columnHeight > 0) {
                            val itemHeight = columnHeight.toFloat() / alphabet.size
                            val index = (offset.y / itemHeight).toInt()
                            val char = alphabet.getOrNull(index.coerceIn(0, alphabet.lastIndex))
                            if (char != null) onLetterSelected(char)
                        }
                    },
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragEnd() }
                ) { change, _ ->
                    if (columnHeight > 0) {
                        val itemHeight = columnHeight.toFloat() / alphabet.size
                        val index = (change.position.y / itemHeight).toInt()
                        val char = alphabet.getOrNull(index.coerceIn(0, alphabet.lastIndex))
                        if (char != null) onLetterSelected(char)
                    }
                }
            },
        color = Color.Transparent,
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            alphabet.forEach { char ->
                val isSelected = char == selectedChar

                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) FormaDesign.colorScheme.primary else Color.Transparent),
                    contentAlignment = Alignment.Center
                ) {
                    FormaText(
                        text = char.toString(),
                        style = FormaDesign.typography.labelSmall,
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) FormaDesign.colorScheme.onPrimary
                        else FormaDesign.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                }
            }
        }
    }
}
