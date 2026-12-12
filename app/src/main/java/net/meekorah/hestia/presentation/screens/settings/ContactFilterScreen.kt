package net.meekorah.hestia.presentation.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import net.meekorah.hestia.R
import net.meekorah.hestia.domain.label.ProviderContext
import net.meekorah.hestia.domain.label.SyntheticLabelEngine
import net.meekorah.hestia.presentation.components.MenuTopAppBar
import net.meekorah.hestia.presentation.screens.contacts.ContactsViewModel
import net.meekorah.hestia.util.PreferenceManager
import net.meekorah.forma.component.FormaExpressiveGroup
import net.meekorah.forma.component.FormaListItem
import net.meekorah.forma.component.FormaSelectionDialog
import net.meekorah.forma.component.FormaSwitchListItem
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinActivityViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Destination<RootGraph>
@Composable
fun ContactFilterScreen(navigator: DestinationsNavigator) {
    val prefs = koinInject<PreferenceManager>()
    val labelEngine = koinInject<SyntheticLabelEngine>()
    val contactsVM: ContactsViewModel = koinActivityViewModel()
    val listState = rememberLazyListState()

    val settingsState by prefs.settingsChanged.collectAsState()
    val contacts by contactsVM.allContacts.collectAsState()
    val webCommunities = remember(settingsState) { prefs.getWebCommunities() }
    val providerCtx = remember(webCommunities) { ProviderContext(webCommunities) }
    val tagOverrides = remember(settingsState) { prefs.getTagOverrides() }

    val filterMode = remember(settingsState) { prefs.getPersistentTagFilterMode() }
    val filterIds = remember(settingsState) { prefs.getPersistentTagFilterIds() }

    val availableLabels = remember(contacts, providerCtx, tagOverrides) {
        labelEngine.getAvailableLabels(contacts, providerCtx, tagOverrides)
    }

    var showModeDialog by remember { mutableStateOf(false) }

    val modeLabels = listOf(
        stringResource(R.string.contact_filter_mode_off),
        stringResource(R.string.contact_filter_mode_include),
        stringResource(R.string.contact_filter_mode_exclude)
    )

    Scaffold(
        topBar = {
            MenuTopAppBar(
                text = stringResource(R.string.contact_filter_title),
                navigator = navigator
            )
        },
        containerColor = MaterialTheme.colorScheme.surface
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Filter mode section
            item {
                FormaExpressiveGroup(
                    title = stringResource(R.string.contact_filter_mode_label),
                    icon = Icons.Outlined.FilterAlt
                ) {
                    item {
                        FormaListItem(
                            headline = stringResource(R.string.contact_filter_mode_label),
                            supporting = modeLabels.getOrElse(filterMode) { modeLabels[0] },
                            leadingIcon = Icons.Outlined.FilterAlt,
                            onClick = { showModeDialog = true }
                        )
                    }
                }
            }

            // Tag selection section (only visible when mode != off)
            if (filterMode != 0 && availableLabels.isNotEmpty()) {
                item {
                    FormaExpressiveGroup(
                        title = stringResource(R.string.contact_filter_select_tags),
                        icon = Icons.Outlined.FilterAlt
                    ) {
                        for (label in availableLabels) {
                            item {
                                val isSelected = label.id in filterIds
                                FormaSwitchListItem(
                                    headline = label.displayName,
                                    checked = isSelected,
                                    onCheckedChange = { checked ->
                                        val newIds = if (checked) {
                                            filterIds + label.id
                                        } else {
                                            filterIds - label.id
                                        }
                                        prefs.setPersistentTagFilterIds(newIds)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showModeDialog) {
        FormaSelectionDialog(
            onDismissRequest = { showModeDialog = false },
            title = stringResource(R.string.contact_filter_mode_label),
            items = modeLabels,
            itemLabel = { it },
            onItemSelected = { selected ->
                val newMode = modeLabels.indexOf(selected)
                if (newMode >= 0) {
                    prefs.setPersistentTagFilterMode(newMode)
                }
                showModeDialog = false
            },
            icon = Icons.Outlined.FilterAlt,
            isSelected = { it == modeLabels[filterMode] }
        )
    }
}
