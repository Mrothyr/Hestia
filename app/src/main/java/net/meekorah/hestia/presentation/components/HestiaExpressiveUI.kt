@file:Suppress("unused")
package net.meekorah.hestia.presentation.components

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import net.meekorah.forma.LocalFormaSurfaceStyle
import net.meekorah.forma.component.FormaGroupScope
import net.meekorah.forma.component.FormaGroupedCardContainer
import net.meekorah.forma.component.FormaListItemDefaults
import net.meekorah.forma.FormaSurfaceStyle
import net.meekorah.forma.component.FormaIconTileSize
import net.meekorah.forma.component.FormaPreviewTileDefaults
import net.meekorah.forma.component.formaGroupedItemShape
import net.meekorah.forma.component.formaSurfaceStyle
import net.meekorah.forma.component.FormaFilterChip
import net.meekorah.forma.shape.formaCornerDp
import net.meekorah.forma.LocalCardRoundness

// ---------------------------------------------------------------------------
// Compat / bridge file: re-exports forma symbols under Hestia* names.
// Callers should gradually migrate to net.meekorah.forma.component.* imports.
// ---------------------------------------------------------------------------

// --- Type aliases for data classes / enums / objects ---

typealias HestiaSurfaceStyle = FormaSurfaceStyle
typealias HestiaGroupScope = FormaGroupScope
typealias HestiaIconTileSize = FormaIconTileSize

// Object aliases (HestiaElevation already in HestiaAvatar.kt compat)
val HestiaListItemDefaults = FormaListItemDefaults
val HestiaPreviewTileDefaults = FormaPreviewTileDefaults

// CompositionLocal alias
@Suppress("UNCHECKED_CAST")
val LocalHestiaSurfaceStyle: ProvidableCompositionLocal<FormaSurfaceStyle?> =
    LocalFormaSurfaceStyle

// ---------------------------------------------------------------------------
// rememberHestiaSurfaceStyle / hestiaSurfaceStyle
// ---------------------------------------------------------------------------

@Composable
fun rememberHestiaSurfaceStyle(): FormaSurfaceStyle = formaSurfaceStyle()

@Composable
fun hestiaSurfaceStyle(): FormaSurfaceStyle = formaSurfaceStyle()

// ---------------------------------------------------------------------------
// hestiaGroupedItemShape() -> formaGroupedItemShape()
// ---------------------------------------------------------------------------

fun hestiaGroupedItemShape(
    index: Int,
    total: Int,
    cornerRadius: Dp = 20.dp,
    innerCorner: Dp = 4.dp
): Shape = formaGroupedItemShape(index, total, cornerRadius, innerCorner)

@Composable
fun hestiaGroupedItemShape(
    index: Int,
    total: Int,
    roundness: Int = LocalCardRoundness.current,
    baseCorner: Int = 20,
    innerCorner: Int = 4
): Shape = formaGroupedItemShape(index, total, roundness, baseCorner, innerCorner)

// ---------------------------------------------------------------------------
// HestiaGroupedCardContainer() -> FormaGroupedCardContainer()
// ---------------------------------------------------------------------------

@Composable
fun HestiaGroupedCardContainer(
    index: Int,
    total: Int,
    modifier: Modifier = Modifier,
    containerColor: Color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow,
    cornerRadius: Dp = formaCornerDp(20, LocalCardRoundness.current),
    innerCorner: Dp = formaCornerDp(4, LocalCardRoundness.current),
    content: @Composable BoxScope.() -> Unit
) = FormaGroupedCardContainer(index, total, modifier, containerColor, cornerRadius, innerCorner, content)

@Composable
fun HestiaGroupedCardContainer(
    shape: Shape,
    modifier: Modifier = Modifier,
    containerColor: Color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow,
    content: @Composable BoxScope.() -> Unit
) = FormaGroupedCardContainer(shape, modifier, containerColor, content)

// ---------------------------------------------------------------------------
// HestiaFilterChip() -> FormaFilterChip()
// ---------------------------------------------------------------------------

@Composable
fun HestiaFilterChip(
    label: String,
    selected: Boolean,
    onClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    isAllFilter: Boolean = false,
    leadingIcon: @Composable (() -> Unit)? = null,
    enabled: Boolean = true
) = FormaFilterChip(label, selected, onClick, modifier, isAllFilter, leadingIcon, enabled)

// ---------------------------------------------------------------------------
// hestiaSwatchPalette() -> formaSwatchPalette()
// ---------------------------------------------------------------------------

@Composable
fun hestiaSwatchPalette(count: Int = 12): List<Color> =
    net.meekorah.forma.component.formaSwatchPalette(count)
