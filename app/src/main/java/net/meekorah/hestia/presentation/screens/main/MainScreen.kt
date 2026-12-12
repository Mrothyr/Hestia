package net.meekorah.hestia.presentation.screens.main

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import net.meekorah.hestia.presentation.screens.contacts.ContactsViewModel
import org.koin.compose.viewmodel.koinActivityViewModel
import androidx.navigation.NavController
import net.meekorah.hestia.R
import net.meekorah.forma.component.FormaNavigationBar
import net.meekorah.forma.component.FormaNavigationBarItem
import net.meekorah.forma.component.FormaTopBarIconButton
import net.meekorah.hestia.presentation.screens.contacts.ContactScreenContent
import net.meekorah.hestia.presentation.screens.favorites.FavoritesScreenContent
import net.meekorah.hestia.util.PreferenceManager
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.generated.destinations.SettingsScreenDestination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import org.koin.compose.koinInject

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
    var selectedTab by rememberSaveable { mutableIntStateOf(defaultTab) }
    var hasRedirected by rememberSaveable { mutableStateOf(false) }

    // Redirect from empty favorites to contacts after initial load
    LaunchedEffect(isLoading, favoritesCount) {
        if (!isLoading && !hasRedirected && defaultTab == 0 && favoritesCount == 0) {
            selectedTab = 1
            hasRedirected = true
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
                        onClick = { selectedTab = index },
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
        ) {
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "MainTabContent"
            ) { tab ->
                when (tab) {
                    0 -> FavoritesScreenContent(navController, navigator, showTopBar = false)
                    1 -> ContactScreenContent(navigator)
                }
            }
        }
    }
}
