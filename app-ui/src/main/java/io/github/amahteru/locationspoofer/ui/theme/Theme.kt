package io.github.amahteru.locationspoofer.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppTheme(isDark: Boolean, content: @Composable () -> Unit) {
    MaterialExpressiveTheme(
        colorScheme = appColorScheme(isDark),
        content = content,
    )
}

@Composable
fun appColorScheme(isDark: Boolean): ColorScheme = appColorScheme(LocalContext.current, isDark)
