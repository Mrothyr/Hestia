@file:Suppress("unused")
package net.meekorah.hestia.presentation.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.graphics.shapes.RoundedPolygon
import net.meekorah.forma.LocalFormaAvatarStyle
import net.meekorah.forma.component.FormaAvatar
import net.meekorah.forma.component.FormaAvatarColors
import net.meekorah.forma.component.FormaAvatarDefaults
import net.meekorah.forma.FormaAvatarStyle
import net.meekorah.forma.component.FormaElevation
import net.meekorah.forma.component.formaAvatarColors
import net.meekorah.forma.component.formaAvatarHueIndex
import net.meekorah.forma.component.formaAvatarStyle
import net.meekorah.forma.shape.FormaMaterialShapes
import net.meekorah.forma.shape.FORMA_AVATAR_SHAPE_SQUIRCLE
import net.meekorah.forma.shape.formaAvatarShape
import net.meekorah.hestia.util.PreferenceManager
import org.koin.compose.koinInject

// Type aliases
typealias HestiaAvatarStyle = FormaAvatarStyle
typealias HestiaAvatarColors = FormaAvatarColors

// Object aliases
val HestiaAvatarDefaults = FormaAvatarDefaults
val HestiaElevation = FormaElevation
val LocalHestiaAvatarStyle = LocalFormaAvatarStyle

// Function wrappers
fun hestiaAvatarHueIndex(name: String): Int = formaAvatarHueIndex(name)

@Composable
fun hestiaAvatarColors(name: String, colorful: Boolean = true): HestiaAvatarColors =
    formaAvatarColors(name, colorful)

@Composable
fun hestiaAvatarStyle(): HestiaAvatarStyle = formaAvatarStyle()

fun gradientAvatarBrush(name: String): Brush =
    net.meekorah.forma.component.gradientAvatarBrush(name)

// App-specific: reads avatar preferences from Koin-injected PreferenceManager
@Composable
fun rememberHestiaAvatarStyle(prefs: PreferenceManager = koinInject()): HestiaAvatarStyle {
    val settingsVersion by prefs.settingsChanged.collectAsState()
    val showPicture = remember(settingsVersion) {
        prefs.getBoolean(PreferenceManager.KEY_SHOW_PICTURE, true)
    }
    val showFirstLetter = remember(settingsVersion) {
        prefs.getBoolean(PreferenceManager.KEY_SHOW_FIRST_LETTER, true)
    }
    val colorful = remember(settingsVersion) {
        prefs.getBoolean(PreferenceManager.KEY_COLORFUL_AVATARS, true)
    }
    val gradient = remember(settingsVersion) {
        prefs.getBoolean(PreferenceManager.KEY_GRADIENT_AVATARS, false)
    }
    val shapeIndex = remember(settingsVersion) {
        prefs.getInt(PreferenceManager.KEY_AVATAR_SHAPE, FORMA_AVATAR_SHAPE_SQUIRCLE)
    }
    val shape = formaAvatarShape(shapeIndex)
    return remember(showPicture, showFirstLetter, colorful, gradient, shape) {
        HestiaAvatarStyle(showPicture, showFirstLetter, colorful, gradient, shape)
    }
}

// Composable delegation
@Composable
fun HestiaAvatar(
    name: String,
    photoUri: String? = null,
    icon: ImageVector? = null,
    iconSize: Dp? = null,
    modifier: Modifier = Modifier,
    shape: Shape? = null,
    badgeIcon: ImageVector? = null,
    badgeColor: Color? = null,
    textStyle: TextStyle = androidx.compose.material3.MaterialTheme.typography.titleLarge,
    style: HestiaAvatarStyle = hestiaAvatarStyle(),
    contentDescription: String? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    morphOnPress: Boolean = false,
    morphSelected: Boolean = false,
    morphStart: RoundedPolygon = FormaMaterialShapes.AvatarMorphStart,
    morphEnd: RoundedPolygon = FormaMaterialShapes.AvatarMorphEnd
) {
    FormaAvatar(
        name = name,
        photoUri = photoUri,
        icon = icon,
        iconSize = iconSize,
        modifier = modifier,
        shape = shape,
        badgeIcon = badgeIcon,
        badgeColor = badgeColor,
        textStyle = textStyle,
        style = style,
        contentDescription = contentDescription,
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        morphOnPress = morphOnPress,
        morphSelected = morphSelected,
        morphStart = morphStart,
        morphEnd = morphEnd
    )
}
