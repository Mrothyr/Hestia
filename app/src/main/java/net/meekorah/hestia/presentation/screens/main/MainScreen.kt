package net.meekorah.hestia.presentation.screens.main

import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.awaitEachGesture
import androidx.compose.ui.input.pointer.awaitPointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.navigation.NavController
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.generated.destinations.SettingsScreenDestination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.launch
import net.meekorah.forma.component.FormaNavigationBar
import net.meekorah.forma.component.FormaNavigationBarItem
import net.meekorah.forma.component.FormaTopBarIconButton
import net.meekorah.hestia.R
import net.meekorah.hestia.presentation.screens.contacts.ContactScreenContent
import net.meekorah.hestia.presentation.screens.contacts.ContactsViewModel
import net.meekorah.hestia.presentation.screens.favorites.FavoritesScreenContent
import net.meekorah.hestia.util.PreferenceManager
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinActivityViewModel
import java.util.concurrent.Executors

private data class NavTab(
    val label: String,
    val selectedIcon: @Composable () -> Unit,
    val unselectedIcon: @Composable () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Destination<RootGraph>(start = true)
@Composable
fun MainScreen(
    navController: NavController,
    navigator: DestinationsNavigator
) {
    val prefs = koinInject<PreferenceManager>()
    val contactsVM: ContactsViewModel = koinActivityViewModel()
    val allContacts by contactsVM.allContacts.collectAsState()
    val favoritesCount = remember(allContacts) { allContacts.count { it.isFavorite } }
    val contactsCount = remember(allContacts) { allContacts.size }
    val isLoading by contactsVM.isLoading.collectAsState()
    val defaultTab = remember { prefs.getDefaultStartTab().coerceIn(0, 1) }
    val scope = rememberCoroutineScope()

    // ── Pager state (2 pages: Favorites | Contacts) ─────────────────────
    val pagerState = rememberPagerState(initialPage = defaultTab) { 2 }
    val selectedTab = pagerState.currentPage

    var hasRedirected by rememberSaveable { mutableStateOf(false) }

    // Redirect from empty favorites to contacts after initial load
    LaunchedEffect(isLoading, favoritesCount) {
        if (!isLoading && !hasRedirected && defaultTab == 0 && favoritesCount == 0) {
            pagerState.scrollToPage(1)
            hasRedirected = true
        }
    }

    // ── Unfiltered bypass mode (overscroll on contacts page → auth) ─────
    var bypassFilters by rememberSaveable { mutableStateOf(false) }
    var triggerAuth by remember { mutableStateOf(false) }
    val activity = LocalContext.current as? FragmentActivity
    val executor = remember { Executors.newSingleThreadExecutor() }
    val density = LocalDensity.current
    val overscrollThresholdPx = with(density) { 80.dp.toPx() }

    // Detect leftward swipe on contacts page via passive pointer observation
    // Uses PointerEventPass.Initial to observe raw touch without consuming —
    // HorizontalPager still receives all events normally

    // BiometricPrompt
    LaunchedEffect(triggerAuth) {
        if (!triggerAuth || activity == null) return@LaunchedEffect
        triggerAuth = false

        if (bypassFilters) return@LaunchedEffect // already authenticated

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(activity.getString(R.string.auth_unfiltered_title))
            .setSubtitle(activity.getString(R.string.auth_unfiltered_subtitle))
            .setAllowedAuthenticators(BIOMETRIC_STRONG or BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
            .build()

        activity.runOnUiThread {
            val biometricPrompt = BiometricPrompt(activity, executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        bypassFilters = true
                    }
                }
            )
            biometricPrompt.authenticate(promptInfo)
        }
    }

    val tabs = listOf(
        NavTab(
            label = stringResource(R.string.nav_favorites),
            selectedIcon = { Icon(Icons.Filled.Star, contentDescription = null) },
            unselectedIcon = { Icon(Icons.Outlined.StarOutline, contentDescription = null) }
        ),
        NavTab(
            label = stringResource(R.string.nav_contacts),
            selectedIcon = { Icon(Icons.Filled.People, contentDescription = null) },
            unselectedIcon = { Icon(Icons.Outlined.People, contentDescription = null) }
        )
    )

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = when (selectedTab) {
                                0 -> stringResource(R.string.nav_favorites)
                                else -> stringResource(R.string.nav_contacts)
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        val pillCount = if (selectedTab == 0) favoritesCount else contactsCount
                        if (pillCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            ) {
                                Text(
                                    text = when {
                                        selectedTab == 0 && pillCount == 1 -> stringResource(R.string.favorites_one_pill)
                                        selectedTab == 0 -> stringResource(R.string.favorites_count_pill, pillCount)
                                        pillCount == 1 -> stringResource(R.string.contacts_one_pill)
                                        else -> stringResource(R.string.contacts_count_pill, pillCount)
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                },
                actions = {
                    FormaTopBarIconButton(
                        onClick = { navigator.navigate(SettingsScreenDestination) },
                        icon = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.settings_title)
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        },
        bottomBar = {
            FormaNavigationBar {
                tabs.forEachIndexed { index, tab ->
                    FormaNavigationBarItem(
                        selected = selectedTab == index,
                        onClick = {
                            scope.launch { pagerState.animateScrollToPage(index) }
                        },
                        icon = {
                            if (selectedTab == index) tab.selectedIcon() else tab.unselectedIcon()
                        },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .pointerInput(bypassFilters) {
                    awaitEachGesture {
                        // Wait for finger down (observe only, don't consume)
                        awaitPointerEvent(pass = PointerEventPass.Initial)

                        // Only track when settled on contacts page and not already bypassed
                        if (pagerState.currentPage != 1 || bypassFilters) return@awaitEachGesture

                        var totalX = 0f
                        var totalY = 0f
                        var triggered = false

                        do {
                            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            val change = event.changes.firstOrNull() ?: break

                            if (change.pressed) {
                                val delta = change.positionChange()
                                totalX += delta.x
                                totalY += delta.y

                                // Leftward horizontal swipe past threshold
                                if (totalX < -overscrollThresholdPx &&
                                    kotlin.math.abs(totalX) > kotlin.math.abs(totalY) * 1.5f &&
                                    !triggered
                                ) {
                                    triggered = true
                                    triggerAuth = true
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 1,
                key = { it }
            ) { page ->
                when (page) {
                    0 -> FavoritesScreenContent(navController, navigator, showTopBar = false)
                    1 -> ContactScreenContent(
                        navigator = navigator,
                        bypassFilters = bypassFilters,
                        onDismissBypass = { bypassFilters = false }
                    )
                }
            }
        }
    }
}
