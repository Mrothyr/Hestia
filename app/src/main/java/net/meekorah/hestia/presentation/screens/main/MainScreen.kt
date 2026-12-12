package net.meekorah.hestia.presentation.screens.main

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.navigation.NavController
import net.meekorah.hestia.R
import net.meekorah.forma.component.FormaNavigationBar
import net.meekorah.forma.component.FormaNavigationBarItem
import net.meekorah.forma.component.FormaTopBarIconButton
import net.meekorah.hestia.presentation.screens.contacts.ContactScreenContent
import net.meekorah.hestia.presentation.screens.favorites.FavoritesScreenContent
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.generated.destinations.SearchScreenDestination
import com.ramcosta.composedestinations.generated.destinations.SettingsScreenDestination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator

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
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    val tabs = listOf(
        NavTab(
            label = stringResource(R.string.nav_contacts),
            selectedIcon = { Icon(Icons.Filled.People, contentDescription = null) },
            unselectedIcon = { Icon(Icons.Outlined.People, contentDescription = null) }
        ),
        NavTab(
            label = stringResource(R.string.nav_favorites),
            selectedIcon = { Icon(Icons.Filled.Star, contentDescription = null) },
            unselectedIcon = { Icon(Icons.Outlined.StarOutline, contentDescription = null) }
        ),
        NavTab(
            label = stringResource(R.string.nav_search),
            selectedIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            unselectedIcon = { Icon(Icons.Outlined.Search, contentDescription = null) }
        )
    )

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = when (selectedTab) {
                            0 -> stringResource(R.string.nav_contacts)
                            1 -> stringResource(R.string.nav_favorites)
                            else -> stringResource(R.string.nav_search)
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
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
                            if (index == 2) {
                                // Search tab: navigate to dedicated SearchScreen
                                navigator.navigate(SearchScreenDestination)
                            } else {
                                selectedTab = index
                            }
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
        ) {
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "MainTabContent"
            ) { tab ->
                when (tab) {
                    0 -> ContactScreenContent(navigator)
                    1 -> FavoritesScreenContent(navController, navigator, showTopBar = false)
                }
            }
        }
    }
}
