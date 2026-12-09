package net.meekorah.hestia.presentation.theme

import androidx.compose.runtime.Composable
import net.meekorah.forma.FormaTheme
import net.meekorah.forma.provider.rememberSharedFormaConfig

@Composable
fun HestiaTheme(
    darkThemeOverride: Boolean? = null,
    content: @Composable () -> Unit
) {
    val config = rememberSharedFormaConfig()
    FormaTheme(
        config = config,
        darkThemeOverride = darkThemeOverride,
        content = content
    )
}
