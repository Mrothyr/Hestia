package net.meekorah.hestia.presentation.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.meekorah.hestia.R
import net.meekorah.hestia.domain.model.Contact
import net.meekorah.hestia.util.ContactUtils
import net.meekorah.hestia.util.PreferenceManager
import net.meekorah.hestia.util.formatPhoneNumber
import com.ramcosta.composedestinations.generated.destinations.ContactDetailsScreenDestination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import net.meekorah.forma.component.FormaAvatar
import net.meekorah.forma.component.FormaListItem
import net.meekorah.forma.component.FormaSectionHeader
import kotlinx.coroutines.launch

@Composable
@OptIn(ExperimentalFoundationApi::class)
fun AZListScroll(
    contacts: List<Contact>,
    navigator: DestinationsNavigator,
    modifier: Modifier = Modifier,
    listState: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(),
    selectedIds: Set<String> = emptySet(),
    onToggleSelection: (String) -> Unit = {},
    grouped: Map<Char, List<Contact>>? = null,
    header: (@Composable () -> Unit)? = null,
    showLargePhotos: Boolean = false
) {
    val prefs = org.koin.compose.koinInject<PreferenceManager>()
    val settingsState by prefs.settingsChanged.collectAsState()

    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val hapticScrollEnabled = prefs.getBoolean(PreferenceManager.KEY_HAPTIC_LIST_SCROLL, false)
    val displayOrder = remember(settingsState) { prefs.getInt(PreferenceManager.KEY_CONTACT_DISPLAY_ORDER, 0) }

    val showSectionHeaders = remember(settingsState) { prefs.isShowContactSectionHeaders() }

    val finalGrouped = remember(contacts, grouped) {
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

    val surfaceStyle = hestiaSurfaceStyle()
    val showCards = surfaceStyle.showCards

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (header != null) {
                item(key = "header_top") {
                    header()
                }
            }

            finalGrouped.entries.forEachIndexed { groupIndex, (initial, contactsForChar) ->
                if (showSectionHeaders) {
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
                    val shape = if (showSectionHeaders) {
                        hestiaGroupedItemShape(index, contactsForChar.size)
                    } else {
                        val overallIdx = flatContactIndices[contact.id] ?: index
                        hestiaGroupedItemShape(overallIdx, totalFlatCount)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (showCards) Modifier.padding(horizontal = 16.dp) else Modifier)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (showCards) {
                                        Modifier
                                            .clip(shape)
                                            .background(
                                                if (selectedIds.contains(contact.id))
                                                    MaterialTheme.colorScheme.secondaryContainer
                                                else
                                                    MaterialTheme.colorScheme.surfaceContainerLow
                                            )
                                    } else {
                                        if (selectedIds.contains(contact.id))
                                            Modifier.background(MaterialTheme.colorScheme.secondaryContainer)
                                        else
                                            Modifier
                                    }
                                )
                        ) {
                        val displayName = if (contact.name.isNotBlank() && contact.name != stringResource(R.string.label_unknown) && contact.name != "Unnamed") {
                            ContactUtils.formatContactName(contact, displayOrder)
                        } else {
                            contact.emails.firstOrNull()
                                ?: contact.emailEntries.firstOrNull()?.address
                                ?: contact.phoneNumbers.firstOrNull()?.let { formatPhoneNumber(it) }
                                ?: contact.name.ifBlank { stringResource(R.string.label_unknown) }
                        }

                        val avatarNameValue = if (contact.name.isNotBlank() && contact.name != stringResource(R.string.label_unknown) && contact.name != "Unnamed") {
                            contact.name
                        } else {
                            contact.emails.firstOrNull() ?: contact.phoneNumbers.firstOrNull() ?: ""
                        }

                        val isSelected = selectedIds.contains(contact.id)

                        FormaListItem(
                            headline = displayName,
                            supporting = null,
                            avatarName = if (showLargePhotos) null else avatarNameValue,
                            photoUri = if (showLargePhotos) null else contact.photoUri,
                            leadingContent = if (showLargePhotos) { {
                                if (isSelected) {
                                    Surface(
                                        modifier = Modifier.size(64.dp),
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.primary
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }
                                    }
                                } else {
                                    FormaAvatar(
                                        name = avatarNameValue,
                                        photoUri = contact.photoUri,
                                        modifier = Modifier.size(64.dp),
                                        textStyle = MaterialTheme.typography.titleMedium
                                    )
                                }
                            } } else null,
                            trailingContent = {
                                if (contact.isHidden) {
                                    Icon(
                                        imageVector = Icons.Outlined.VisibilityOff,
                                        contentDescription = stringResource(R.string.loc_private_storage_hidden),
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else if (contact.isPrivate) {
                                    Icon(
                                        imageVector = Icons.Outlined.Lock,
                                        contentDescription = stringResource(R.string.loc_private_storage),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            },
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
                        val showDivider = if (showSectionHeaders) {
                            index < contactsForChar.size - 1
                        } else {
                            lastContactId != contact.id
                        }
                        if (!showCards && showDivider) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                            )
                        }
                    }
                }

            }
        }

        AlphabetSideBar(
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

        if (draggingChar != null) {
            Surface(
                modifier = Modifier
                    .size(100.dp)
                    .align(Alignment.Center),
                shape = RoundedCornerShape(40.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                shadowElevation = 8.dp
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = draggingChar.toString(),
                        style = MaterialTheme.typography.displayLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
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

    Surface(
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
                        .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = char.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                }
            }
        }
    }
}
