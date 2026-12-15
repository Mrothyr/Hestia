package net.meekorah.hestia.presentation.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PersonSearch
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import net.meekorah.forma.FormaDesign
import net.meekorah.forma.component.FormaBottomSheet
import net.meekorah.forma.component.FormaIcon
import net.meekorah.forma.component.FormaIconButton
import net.meekorah.forma.component.FormaSurface
import net.meekorah.forma.component.FormaText
import net.meekorah.hestia.R
import net.meekorah.hestia.util.formatPhoneNumber

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToContactBottomSheet(
    phoneNumber: String,
    onDismissRequest: () -> Unit,
    onCreateNewContact: () -> Unit,
    onAddToExistingContact: () -> Unit
) {
    FormaBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 6.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    FormaSurface(
                        modifier = Modifier.size(46.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = FormaDesign.colorScheme.primaryContainer,
                        contentColor = FormaDesign.colorScheme.onPrimaryContainer
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            FormaIcon(
                                imageVector = Icons.Outlined.PersonAdd,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        FormaText(
                            text = stringResource(R.string.contact_add_to_contacts),
                            style = FormaDesign.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = FormaDesign.colorScheme.onSurface
                        )
                        if (phoneNumber.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                FormaIcon(
                                    imageVector = Icons.Outlined.Phone,
                                    contentDescription = null,
                                    tint = FormaDesign.colorScheme.primary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                FormaText(
                                    text = formatPhoneNumber(phoneNumber),
                                    style = FormaDesign.typography.bodyMedium,
                                    color = FormaDesign.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                FormaIconButton(
                    onClick = onDismissRequest,
                    icon = Icons.Default.Close,
                    modifier = Modifier.size(36.dp),
                    contentDescription = stringResource(R.string.action_close),
                    contentColor = FormaDesign.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Create new contact option
            AddToContactOptionCard(
                title = stringResource(R.string.contact_create_new),
                description = stringResource(R.string.contact_create_new_desc),
                icon = Icons.Outlined.PersonAdd,
                iconContainerColor = FormaDesign.colorScheme.primaryContainer,
                iconContentColor = FormaDesign.colorScheme.onPrimaryContainer,
                onClick = {
                    onCreateNewContact()
                    onDismissRequest()
                }
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Add to existing contact option
            AddToContactOptionCard(
                title = stringResource(R.string.contact_add_to_existing),
                description = stringResource(R.string.contact_add_to_existing_desc),
                icon = Icons.Outlined.PersonSearch,
                iconContainerColor = FormaDesign.colorScheme.secondaryContainer,
                iconContentColor = FormaDesign.colorScheme.onSecondaryContainer,
                onClick = {
                    onAddToExistingContact()
                    onDismissRequest()
                }
            )

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun AddToContactOptionCard(
    title: String,
    description: String,
    icon: ImageVector,
    iconContainerColor: Color,
    iconContentColor: Color,
    onClick: () -> Unit
) {
    FormaSurface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = FormaDesign.colorScheme.surfaceContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FormaSurface(
                modifier = Modifier.size(48.dp),
                shape = RoundedCornerShape(14.dp),
                color = iconContainerColor,
                contentColor = iconContentColor
            ) {
                Box(contentAlignment = Alignment.Center) {
                    FormaIcon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                FormaText(
                    text = title,
                    style = FormaDesign.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = FormaDesign.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                FormaText(
                    text = description,
                    style = FormaDesign.typography.bodyMedium,
                    color = FormaDesign.colorScheme.onSurfaceVariant
                )
            }

            FormaIcon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = FormaDesign.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
