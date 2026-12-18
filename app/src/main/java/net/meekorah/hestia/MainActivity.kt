package net.meekorah.hestia

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.util.Log
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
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
import net.meekorah.hestia.presentation.screens.contacts.ContactsViewModel
import net.meekorah.hestia.presentation.theme.HestiaTheme
import net.meekorah.hestia.util.PreferenceManager
import net.meekorah.hestia.util.QrCodeUtils
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel

val LocalIntentTrigger = compositionLocalOf { mutableIntStateOf(0) }

open class MainActivity : FragmentActivity() {
    private val preferenceManager: PreferenceManager by inject()
    private val contactsVM: ContactsViewModel by viewModel()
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
            // VIEW vCard file
            action == Intent.ACTION_VIEW && data != null &&
                    intent.type?.let { it == "text/vcard" || it == "text/x-vcard" } == true -> {
                handleVCardIntent(intent, navController)
            }

            // SEND vCard (shared from other app like Binary Eye)
            action == Intent.ACTION_SEND && intent.type?.let {
                it == "text/vcard" || it == "text/x-vcard"
            } == true -> {
                handleVCardIntent(intent, navController)
            }

            // SEND plain text that might be vCard
            action == Intent.ACTION_SEND && intent.type == "text/plain" &&
                    intent.getStringExtra(Intent.EXTRA_TEXT)?.trimStart()
                        ?.startsWith("BEGIN:VCARD", ignoreCase = true) == true -> {
                handleVCardIntent(intent, navController)
            }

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
                    navController.navigate(MainScreenDestination.route) {
                        launchSingleTop = true
                    }
                } catch (e: Exception) {
                    Log.e("MainActivity", "Error navigating to main screen", e)
                }
            }
        }
    }

    private fun handleVCardIntent(
        intent: Intent,
        navController: androidx.navigation.NavController
    ) {
        try {
            val vCardText = when {
                intent.data != null -> {
                    contentResolver.openInputStream(intent.data!!)?.bufferedReader()?.readText()
                }
                intent.hasExtra(Intent.EXTRA_TEXT) -> {
                    intent.getStringExtra(Intent.EXTRA_TEXT)
                }
                intent.hasExtra(Intent.EXTRA_STREAM) -> {
                    val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(Intent.EXTRA_STREAM)
                    }
                    uri?.let { contentResolver.openInputStream(it)?.bufferedReader()?.readText() }
                }
                else -> null
            }

            if (vCardText.isNullOrBlank()) {
                Log.w("MainActivity", "Empty vCard data")
                return
            }

            val contact = QrCodeUtils.parseVCard(vCardText)
            if (contact == null) {
                Log.w("MainActivity", "Failed to parse vCard")
                Toast.makeText(this, getString(R.string.vcard_import_failed), Toast.LENGTH_SHORT).show()
                return
            }

            contactsVM.pendingImportContact = contact
            navController.navigate(
                ContactEditScreenDestination(contactId = null).route
            ) {
                launchSingleTop = true
            }
        } catch (e: Exception) {
            Log.e("MainActivity", "Error handling vCard intent", e)
            Toast.makeText(this, getString(R.string.vcard_import_failed), Toast.LENGTH_SHORT).show()
        }
    }
}
