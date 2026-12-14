package net.meekorah.hestia.presentation.screens.settings

import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import net.meekorah.forma.component.FormaExpressiveGroup
import net.meekorah.forma.component.FormaFullScreenLoadingIndicator
import net.meekorah.forma.component.FormaListItem
import net.meekorah.forma.component.FormaResetButton
import net.meekorah.forma.component.FormaSelectionDialog
import net.meekorah.forma.component.FormaSwitchListItem
import net.meekorah.hestia.R
import net.meekorah.hestia.domain.label.ProviderContext
import net.meekorah.hestia.domain.label.SyntheticLabelEngine
import net.meekorah.hestia.presentation.components.MenuTopAppBar
import net.meekorah.hestia.presentation.screens.contacts.ContactsViewModel
import net.meekorah.hestia.util.ContactUtils
import net.meekorah.hestia.util.PreferenceManager
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinActivityViewModel
import java.util.concurrent.Executors

@OptIn(ExperimentalMaterial3Api::class)
@Destination<RootGraph>
@Composable
fun ContactFilterHubScreen(navigator: DestinationsNavigator) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val executor = remember { Executors.newSingleThreadExecutor() }

    var authenticated by rememberSaveable { mutableStateOf(false) }
    var authRequested by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (authenticated || authRequested || activity == null) return@LaunchedEffect
        authRequested = true

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(activity.getString(R.string.auth_filter_settings_title))
            .setSubtitle(activity.getString(R.string.auth_filter_settings_subtitle))
            .setAllowedAuthenticators(BIOMETRIC_STRONG or BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
            .build()

        activity.runOnUiThread {
            val biometricPrompt = BiometricPrompt(activity, executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        authenticated = true
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        navigator.navigateUp()
                    }
                }
            )
            biometricPrompt.authenticate(promptInfo)
        }
    }

    if (!authenticated) {
        Scaffold(
            topBar = {
                MenuTopAppBar(
                    text = stringResource(R.string.contact_filter_hub_title),
                    navigator = navigator
                )
            },
            containerColor = MaterialTheme.colorScheme.surface
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                FormaFullScreenLoadingIndicator()
            }
        }
        return
    }

    ContactFilterHubContent(navigator)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContactFilterHubContent(navigator: DestinationsNavigator) {
    val context = LocalContext.current
    val prefs = koinInject<PreferenceManager>()
    val labelEngine = koinInject<SyntheticLabelEngine>()
    val contactsVM: ContactsViewModel = koinActivityViewModel()
    val listState = rememberLazyListState()

    val settingsState by prefs.settingsChanged.collectAsState()
    val accounts by contactsVM.availableAccounts.collectAsState()
    val visibleAccounts by contactsVM.visibleAccountsFlow.collectAsState()
    val contacts by contactsVM.allContacts.collectAsState()

    val currentVisible = remember(visibleAccounts, accounts) {
        visibleAccounts ?: (accounts.map { "${it.type}|${it.name}" } + "local|local").toSet()
    }

    fun toggleAccount(key: String, enabled: Boolean) {
        val newSet = if (enabled) currentVisible + key else currentVisible - key
        contactsVM.setVisibleAccounts(newSet)
    }

    val tagFilteringEnabled = remember(settingsState) { prefs.isTagFilteringEnabled() }
    val filterMode = remember(settingsState) { prefs.getPersistentTagFilterMode() }
    val filterIds = remember(settingsState) { prefs.getPersistentTagFilterIds() }
    val webCommunities = remember(settingsState) { prefs.getWebCommunities() }
    val providerCtx = remember(webCommunities) { ProviderContext(webCommunities) }
    val tagOverrides = remember(settingsState) { prefs.getTagOverrides() }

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
                text = stringResource(R.string.contact_filter_hub_title),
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
            // ── Account Visibility ──────────────────────────────────────
            item {
                FormaExpressiveGroup(
                    title = stringResource(R.string.settings_visibility_accounts_header),
                    icon = Icons.Default.Visibility
                ) {
                    item {
                        FormaSwitchListItem(
                            headline = stringResource(R.string.label_local_memory),
                            supporting = stringResource(R.string.settings_visibility_local_memory_supporting),
                            leadingIcon = Icons.Default.CloudOff,
                            checked = currentVisible.contains("local|local"),
                            onCheckedChange = { toggleAccount("local|local", it) }
                        )
                    }

                    accounts.forEach { account ->
                        val key = "${account.type}|${account.name}"
                        item {
                            FormaSwitchListItem(
                                headline = ContactUtils.getFriendlyAccountName(context, account),
                                supporting = account.name,
                                leadingIcon = ContactUtils.getAccountIcon(account),
                                checked = currentVisible.contains(key),
                                onCheckedChange = { toggleAccount(key, it) }
                            )
                        }
                    }
                }
            }

            item {
                FormaResetButton(
                    onClick = { contactsVM.setVisibleAccounts(null) },
                    text = stringResource(R.string.settings_visibility_reset_all),
                    modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
                )
            }

            // ── Tag Filtering ───────────────────────────────────────────
            item {
                FormaExpressiveGroup(
                    title = stringResource(R.string.settings_tag_filtering),
                    icon = Icons.Outlined.FilterList
                ) {
                    item {
                        FormaSwitchListItem(
                            headline = stringResource(R.string.settings_tag_filtering),
                            supporting = stringResource(R.string.settings_tag_filtering_supporting),
                            leadingIcon = Icons.Outlined.FilterList,
                            checked = tagFilteringEnabled,
                            onCheckedChange = { prefs.setTagFilteringEnabled(it) }
                        )
                    }
                }
            }

            // ── Persistent Tag Filter ───────────────────────────────────
            item {
                FormaExpressiveGroup(
                    title = stringResource(R.string.contact_filter_title),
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
