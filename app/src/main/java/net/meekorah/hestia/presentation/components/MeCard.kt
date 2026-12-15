package net.meekorah.hestia.presentation.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import net.meekorah.forma.FormaDesign
import net.meekorah.forma.component.FormaText
import net.meekorah.forma.component.FormaSurface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import net.meekorah.hestia.R
import net.meekorah.hestia.domain.model.Contact

@Composable
fun MeCard(
    profile: Contact?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FormaSurface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(22.dp),
        color = FormaDesign.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier
                .clickable(onClick = onClick)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (profile != null && profile.name.isNotBlank()) {
                HestiaAvatar(
                    name = profile.formattedDisplayName,
                    photoUri = profile.photoUri,
                    modifier = Modifier.size(56.dp),
                    textStyle = FormaDesign.typography.titleLarge
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    FormaText(
                        text = profile.formattedDisplayName,
                        style = FormaDesign.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = FormaDesign.colorScheme.onSurface
                    )
                    val subtitle = profile.phones.firstOrNull()?.number
                        ?: profile.emailEntries.firstOrNull()?.address
                    if (subtitle != null) {
                        FormaText(
                            text = subtitle,
                            style = FormaDesign.typography.bodySmall,
                            color = FormaDesign.colorScheme.onSurfaceVariant
                        )
                    }
                    FormaText(
                        text = stringResource(R.string.me_card_label),
                        style = FormaDesign.typography.labelSmall,
                        color = FormaDesign.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                // Empty state: no profile yet
                HestiaAvatar(
                    name = "",
                    icon = Icons.Outlined.Person,
                    modifier = Modifier.size(56.dp),
                    textStyle = FormaDesign.typography.titleLarge
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    FormaText(
                        text = stringResource(R.string.me_card_setup_title),
                        style = FormaDesign.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = FormaDesign.colorScheme.onSurface
                    )
                    FormaText(
                        text = stringResource(R.string.me_card_setup_description),
                        style = FormaDesign.typography.bodySmall,
                        color = FormaDesign.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
