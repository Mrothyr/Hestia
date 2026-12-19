package net.meekorah.hestia.presentation.screens.contacts

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Save
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import net.meekorah.forma.FormaDesign
import net.meekorah.forma.component.FormaCheckbox
import net.meekorah.forma.component.FormaIcon
import net.meekorah.forma.component.FormaListItem
import net.meekorah.forma.component.FormaScaffold
import net.meekorah.forma.component.FormaText
import net.meekorah.forma.component.FormaTopAppBar
import net.meekorah.forma.component.FormaTonalIconButton
import net.meekorah.hestia.R
import net.meekorah.hestia.domain.model.Contact
import net.meekorah.hestia.util.PreferenceManager
import net.meekorah.hestia.util.QrCodeUtils
import net.meekorah.hestia.util.VCardField
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinActivityViewModel

@Destination<RootGraph>
@Composable
fun QrShareScreen(
    contactId: String,
    navigator: DestinationsNavigator
) {
    val prefs = koinInject<PreferenceManager>()
    val contactsVM: ContactsViewModel = koinActivityViewModel()
    var contact by remember { mutableStateOf<Contact?>(null) }

    LaunchedEffect(contactId) {
        contact = contactsVM.getFullContactById(contactId)
    }

    val c = contact ?: return

    val availableFields = remember(c) { QrCodeUtils.availableFields(c) }
    val defaultFields = remember { prefs.getQrDefaultFields() }
    var selectedFields by remember(availableFields) {
        mutableStateOf(availableFields.filter { it in defaultFields }.toSet())
    }

    val vCard = remember(c, selectedFields) {
        QrCodeUtils.generateVCard(c, selectedFields)
    }
    val qrBitmap = remember(vCard) { QrCodeUtils.generateQrCode(vCard, 800) }

    FormaScaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0),
        topBar = {
            FormaTopAppBar(
                titleContent = { FormaText(stringResource(R.string.qr_share_title), style = FormaDesign.typography.titleLarge, fontWeight = FontWeight.Bold) },
                onBack = { navigator.navigateUp() },
                backContentDescription = stringResource(R.string.action_back),
                actions = {
                    FormaTonalIconButton(
                        onClick = {
                            prefs.setQrDefaultFields(selectedFields)
                        },
                        icon = Icons.Outlined.Save,
                        contentDescription = stringResource(R.string.qr_save_defaults),
                        containerColor = FormaDesign.colorScheme.surfaceContainerHigh,
                        iconSize = 20.dp,
                        modifier = Modifier.size(40.dp)
                    )
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(16.dp))

            qrBitmap?.let {
                Image(
                    bitmap = it.asImageBitmap(),
                    contentDescription = stringResource(R.string.contact_details_qr_content_desc),
                    modifier = Modifier
                        .size(260.dp)
                        .background(Color.White, RoundedCornerShape(16.dp))
                        .padding(16.dp)
                )
            }

            Spacer(Modifier.height(12.dp))
            FormaText(
                c.formattedDisplayName,
                style = FormaDesign.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            FormaText(
                stringResource(R.string.qr_share_subtitle),
                style = FormaDesign.typography.bodySmall,
                color = FormaDesign.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp)
            )

            Spacer(Modifier.height(24.dp))

            FormaText(
                stringResource(R.string.qr_fields_header),
                style = FormaDesign.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )
            Spacer(Modifier.height(8.dp))

            availableFields.forEach { field ->
                val isSelected = field in selectedFields
                val isName = field == VCardField.NAME
                FormaListItem(
                    headline = fieldLabel(field),
                    leadingIcon = fieldIcon(field),
                    onClick = if (isName) null else {{
                        selectedFields = if (isSelected) selectedFields - field
                        else selectedFields + field
                    }},
                    enabled = !isName,
                    trailingContent = {
                        FormaCheckbox(
                            checked = isSelected,
                            onCheckedChange = if (isName) null else { checked ->
                                selectedFields = if (checked) selectedFields + field
                                else selectedFields - field
                            },
                            enabled = !isName
                        )
                    }
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun fieldLabel(field: VCardField): String = when (field) {
    VCardField.NAME -> stringResource(R.string.qr_field_name)
    VCardField.PHONES -> stringResource(R.string.contact_edit_phone_numbers_header)
    VCardField.EMAILS -> stringResource(R.string.qr_field_emails)
    VCardField.ADDRESSES -> stringResource(R.string.qr_field_addresses)
    VCardField.ORGANIZATION -> stringResource(R.string.contact_edit_organization_header)
    VCardField.WEBSITES -> stringResource(R.string.contact_edit_websites_header)
    VCardField.EVENTS -> stringResource(R.string.qr_field_events)
    VCardField.NOTES -> stringResource(R.string.contact_edit_notes_header)
    VCardField.NICKNAME -> stringResource(R.string.contact_edit_nickname)
    VCardField.RELATIONS -> stringResource(R.string.contact_edit_relations_header)
    VCardField.GROUPS -> stringResource(R.string.contact_edit_groups_header)
    VCardField.FAVORITE -> stringResource(R.string.action_add_to_favorites)
    VCardField.COMPANION_DATA -> stringResource(R.string.qr_field_name)
}

private fun fieldIcon(field: VCardField): ImageVector = when (field) {
    VCardField.NAME -> Icons.Default.Person
    VCardField.PHONES -> Icons.Default.Phone
    VCardField.EMAILS -> Icons.Default.Email
    VCardField.ADDRESSES -> Icons.Default.Home
    VCardField.ORGANIZATION -> Icons.Default.Work
    VCardField.WEBSITES -> Icons.Default.Language
    VCardField.EVENTS -> Icons.Default.Event
    VCardField.NOTES -> Icons.Default.Notes
    VCardField.NICKNAME -> Icons.Outlined.Badge
    VCardField.RELATIONS -> Icons.Default.People
    VCardField.GROUPS -> Icons.Default.Group
    VCardField.FAVORITE -> Icons.Default.Star
    VCardField.COMPANION_DATA -> Icons.Default.Storage
}
