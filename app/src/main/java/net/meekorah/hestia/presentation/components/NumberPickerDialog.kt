@file:Suppress("unused")
package net.meekorah.hestia.presentation.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Phone
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import net.meekorah.forma.component.FormaNumberPickerDialog

@Composable
fun NumberPickerDialog(
    numbers: List<String>,
    onDismissRequest: () -> Unit,
    onNumberSelected: (String) -> Unit,
    title: String,
    icon: ImageVector = Icons.Default.Phone,
    numberIcon: (String) -> ImageVector = { icon },
    numberSupporting: ((String) -> String)? = null,
    isSelected: (String) -> Boolean = { false }
) {
    FormaNumberPickerDialog(
        numbers = numbers,
        onDismissRequest = onDismissRequest,
        onNumberSelected = onNumberSelected,
        title = title,
        icon = icon,
        numberIcon = numberIcon,
        numberSupporting = numberSupporting,
        isSelected = isSelected
    )
}
