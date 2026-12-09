package net.meekorah.hestia

import android.content.Intent
import android.os.Bundle
import android.provider.ContactsContract
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.ramcosta.composedestinations.DestinationsNavHost
import com.ramcosta.composedestinations.generated.NavGraphs
import com.ramcosta.composedestinations.generated.destinations.ContactDetailsScreenDestination
import com.ramcosta.composedestinations.generated.destinations.ContactEditScreenDestination
import com.ramcosta.composedestinations.generated.destinations.MainScreenDestination
import com.ramcosta.composedestinations.generated.destinations.SearchScreenDestination
import net.meekorah.hestia.presentation.theme.HestiaTheme
import net.meekorah.hestia.util.PreferenceManager
import org.koin.android.ext.android.inject

val LocalIntentTrigger = compositionLocalOf { mutableIntStateOf(0) }

open class MainActivity : ComponentActivity() {
    private val preferenceManager: PreferenceManager by inject()
    protected var intentState by mutableStateOf<Intent?>(null)
    private var intentTrigger by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        intentState = intent

        setContent {
            val intentTriggerState = mutableIntStateOf(intentTrigger)
            val navController = rememberNavController()

            HestiaTheme {
                CompositionLocalProvider(
                    LocalIntentTrigger provides intentTriggerState
                ) {
                    DestinationsNavHost(
                        navGraph = NavGraphs.root,
                        navController = navController
                    )

                    val currentBackStackEntry by navController.currentBackStackEntryAsState()
                    val canPopBack = remember(currentBackStackEntry) {
                        navController.previousBackStackEntry != null
                    }

                    BackHandler(enabled = canPopBack) {
                        navController.popBackStack()
                    }

                    LaunchedEffect(intentState, intentTrigger) {
                        handleIntent(intentState, navController)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intentState = intent
        intentTrigger++
    }

    private fun handleIntent(
        intent: Intent?,
        navController: androidx.navigation.NavController
    ) {
        intent ?: return
        if ((intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return

        val data = intent.data
        val action = intent.action

        when {
            // VIEW contact by URI
            action == Intent.ACTION_VIEW && data != null &&
                    data.authority?.contains("contacts") == true -> {
                val contactId = data.lastPathSegment
                if (!contactId.isNullOrBlank()) {
                    try {
                        navController.navigate(
                            ContactDetailsScreenDestination(contactId = contactId).route
                        ) {
                            launchSingleTop = true
                        }
                    } catch (e: Exception) {
                        Log.e("MainActivity", "Error navigating to contact details", e)
                    }
                }
            }

            // INSERT new contact
            action == Intent.ACTION_INSERT &&
                    intent.type == ContactsContract.Contacts.CONTENT_TYPE -> {
                try {
                    navController.navigate(
                        ContactEditScreenDestination(
                            initialPhone = intent.getStringExtra(ContactsContract.Intents.Insert.PHONE),
                            initialName = intent.getStringExtra(ContactsContract.Intents.Insert.NAME)
                        ).route
                    ) {
                        launchSingleTop = true
                    }
                } catch (e: Exception) {
                    Log.e("MainActivity", "Error navigating to contact edit", e)
                }
            }

            // EDIT existing contact
            action == Intent.ACTION_EDIT && data != null &&
                    data.authority?.contains("contacts") == true -> {
                val contactId = data.lastPathSegment
                if (!contactId.isNullOrBlank()) {
                    try {
                        navController.navigate(
                            ContactEditScreenDestination(contactId = contactId).route
                        ) {
                            launchSingleTop = true
                        }
                    } catch (e: Exception) {
                        Log.e("MainActivity", "Error navigating to contact edit", e)
                    }
                }
            }

            // SEARCH contacts
            action == Intent.ACTION_SEARCH ||
                    action == "com.android.contacts.action.FILTER_CONTACTS" -> {
                try {
                    navController.navigate(SearchScreenDestination.route) {
                        launchSingleTop = true
                    }
                } catch (e: Exception) {
                    Log.e("MainActivity", "Error navigating to search", e)
                }
            }
        }
    }
}
