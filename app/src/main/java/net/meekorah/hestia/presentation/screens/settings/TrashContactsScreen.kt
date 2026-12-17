package net.meekorah.hestia.presentation.screens.settings
import net.meekorah.forma.FormaDesign
import net.meekorah.forma.component.FormaCircleBadge
import net.meekorah.forma.component.FormaMenuTopAppBar
import net.meekorah.forma.component.FormaScaffold
import net.meekorah.forma.component.FormaSurface
import net.meekorah.forma.component.FormaIcon
import net.meekorah.forma.component.FormaIconButton
import net.meekorah.forma.component.FormaText
import net.meekorah.forma.component.FormaTopBarIconButton

import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import net.meekorah.hestia.R
import net.meekorah.hestia.presentation.screens.contacts.ContactsViewModel
import net.meekorah.hestia.data.shadow.ShadowContact
import net.meekorah.hestia.presentation.components.HestiaAvatar
import net.meekorah.forma.component.FormaConfirmationDialog
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import org.koin.compose.viewmodel.koinActivityViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Destination<RootGraph>
@Composable
fun TrashContactsScreen(
    navigator: DestinationsNavigator
) {
    val context = LocalContext.current
    val viewModel: ContactsViewModel = koinActivityViewModel()
    val trashedContacts by viewModel.trashedContacts.collectAsState()

    var showEmptyTrashDialog by remember { mutableStateOf(false) }
    var contactToDeletePermanently by remember { mutableStateOf<ShadowContact?>(null) }

    LaunchedEffect(Unit) {
        viewModel.fetchTrashedContacts()
    }

    FormaScaffold(
        topBar = {
            FormaMenuTopAppBar(
                text = stringResource(R.string.loc_trash_contacts),
                onBackClick = { navigator.navigateUp() },
                actions = {
                    if (trashedContacts.isNotEmpty()) {
                        FormaTopBarIconButton(
                            onClick = { showEmptyTrashDialog = true },
                            icon = Icons.Outlined.DeleteSweep,
                            contentDescription = stringResource(R.string.contacts_trash_empty_all),
                            tint = FormaDesign.colorScheme.error
                        )
                    }
                }
            )
        }
    ) { padding ->
        if (trashedContacts.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    FormaCircleBadge(
                        size = 72.dp,
                        color = FormaDesign.colorScheme.surfaceContainerHigh
                    ) {
                        FormaIcon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = null,
                            modifier = Modifier.size(36.dp),
                            tint = FormaDesign.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    FormaText(
                        text = stringResource(R.string.contacts_trash_empty_title),
                        style = FormaDesign.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FormaText(
                        text = stringResource(R.string.contacts_trash_empty_desc),
                        style = FormaDesign.typography.bodyMedium,
                        color = FormaDesign.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 48.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    FormaSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = FormaDesign.colorScheme.surfaceContainerLow
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FormaIcon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = null,
                                tint = FormaDesign.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            FormaText(
                                text = stringResource(R.string.contacts_trash_header_hint),
                                style = FormaDesign.typography.bodySmall,
                                color = FormaDesign.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                items(trashedContacts, key = { it.rawContactId }) { item ->
                    val contact = item.contact
                    val trashedAt = remember(item.metadata) {
                        item.metadata["trashed_at"]?.toLongOrNull() ?: item.createdAt ?: System.currentTimeMillis()
                    }
                    val daysRemaining = remember(trashedAt) {
                        val thirtyDaysMs = 30L * 24 * 60 * 60 * 1000L
                        val diff = (trashedAt + thirtyDaysMs) - System.currentTimeMillis()
                        (diff / (24 * 60 * 60 * 1000L)).coerceAtLeast(0)
                    }
                    val deletedDateStr = remember(trashedAt) {
                        SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(trashedAt))
                    }

                    FormaSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = FormaDesign.colorScheme.surfaceContainerLow
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HestiaAvatar(
                                name = contact.formattedDisplayName,
                                photoUri = contact.photoUri,
                                modifier = Modifier.size(48.dp)
                            )

                            Spacer(modifier = Modifier.width(14.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                FormaText(
                                    text = contact.formattedDisplayName.ifBlank { stringResource(R.string.label_unnamed) },
                                    style = FormaDesign.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                val subtitle = contact.phoneNumbers.firstOrNull() ?: deletedDateStr
                                FormaText(
                                    text = subtitle,
                                    style = FormaDesign.typography.bodySmall,
                                    color = FormaDesign.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                FormaText(
                                    text = pluralStringResource(R.plurals.contacts_trash_days_remaining, daysRemaining.toInt(), daysRemaining.toInt()),
                                    style = FormaDesign.typography.labelSmall,
                                    color = FormaDesign.colorScheme.secondary,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                FormaIconButton(
                                    onClick = {
                                        viewModel.restoreTrashedContact(item.rawContactId) {
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.contacts_trash_restored_toast, contact.formattedDisplayName),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    icon = Icons.Default.Restore,
                                    contentDescription = stringResource(R.string.contacts_trash_restore_action),
                                    contentColor = FormaDesign.colorScheme.primary
                                )

                                FormaIconButton(
                                    onClick = {
                                        contactToDeletePermanently = item
                                    },
                                    icon = Icons.Default.DeleteForever,
                                    contentDescription = stringResource(R.string.contacts_trash_delete_action),
                                    contentColor = FormaDesign.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEmptyTrashDialog) {
        FormaConfirmationDialog(
            onDismissRequest = { showEmptyTrashDialog = false },
            onConfirm = {
                viewModel.emptyTrash()
                showEmptyTrashDialog = false
            },
            title = stringResource(R.string.contacts_trash_empty_all_confirm_title),
            message = stringResource(R.string.contacts_trash_empty_all_confirm_msg, trashedContacts.size),
            confirmLabel = stringResource(R.string.contacts_trash_empty_all),
            icon = Icons.Default.DeleteForever,
            isDestructive = true
        )
    }

    contactToDeletePermanently?.let { item ->
        FormaConfirmationDialog(
            onDismissRequest = { contactToDeletePermanently = null },
            onConfirm = {
                viewModel.permanentlyDeleteTrashedContact(item.rawContactId)
                contactToDeletePermanently = null
            },
            title = stringResource(R.string.contacts_trash_delete_action),
            message = stringResource(R.string.contacts_trash_delete_confirm_msg, item.contact.formattedDisplayName),
            confirmLabel = stringResource(R.string.action_delete),
            icon = Icons.Default.DeleteForever,
            isDestructive = true
        )
    }
}
