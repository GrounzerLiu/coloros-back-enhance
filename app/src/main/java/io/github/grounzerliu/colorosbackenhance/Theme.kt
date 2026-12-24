package io.github.grounzerliu.colorosbackenhance

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

// 「ColorOS 返回增强」品牌配色：靛蓝为主色、青绿为辅助色、橙色为第三色，补全 Material 3 的容器层级。
private val LightColors = lightColorScheme(
    primary = Color(0xFF4F46E5),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE0E7FF),
    onPrimaryContainer = Color(0xFF1E1B4B),
    secondary = Color(0xFF0D9488),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = Color(0xFF134E4A),
    tertiary = Color(0xFFEA580C),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFE4CC),
    onTertiaryContainer = Color(0xFF431407),
    background = Color(0xFFF4F6FB),
    onBackground = Color(0xFF111827),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFEEF1F7),
    onSurfaceVariant = Color(0xFF4B5563),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3F5FA),
    surfaceContainer = Color(0xFFEDF0F7),
    surfaceContainerHigh = Color(0xFFE7EBF3),
    surfaceContainerHighest = Color(0xFFE1E6EF),
    outline = Color(0xFF9CA3AF),
    outlineVariant = Color(0xFFDDE2EB),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB4C0FF),
    onPrimary = Color(0xFF1E266E),
    primaryContainer = Color(0xFF3730A3),
    onPrimaryContainer = Color(0xFFE0E7FF),
    secondary = Color(0xFF5EEAD4),
    onSecondary = Color(0xFF00332E),
    secondaryContainer = Color(0xFF115E59),
    onSecondaryContainer = Color(0xFFCCFBF1),
    tertiary = Color(0xFFFDBA8C),
    onTertiary = Color(0xFF4A1D00),
    tertiaryContainer = Color(0xFF7C2D12),
    onTertiaryContainer = Color(0xFFFFE4CC),
    background = Color(0xFF0B0E14),
    onBackground = Color(0xFFE5E7EB),
    surface = Color(0xFF10131A),
    onSurface = Color(0xFFE5E7EB),
    surfaceVariant = Color(0xFF1C212B),
    onSurfaceVariant = Color(0xFFA6ADBA),
    surfaceContainerLowest = Color(0xFF090B10),
    surfaceContainerLow = Color(0xFF12151D),
    surfaceContainer = Color(0xFF171B24),
    surfaceContainerHigh = Color(0xFF1D222C),
    surfaceContainerHighest = Color(0xFF242934),
    outline = Color(0xFF707887),
    outlineVariant = Color(0xFF2B313D),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
)

/** 应用主题：外观模式（跟随系统/浅色/深色）+ 可选动态取色（Android 12+）。 */
@Composable
fun ColorBackTheme(
    mode: AppearanceStore.ThemeMode,
    dynamicColor: Boolean,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (mode) {
        AppearanceStore.ThemeMode.LIGHT -> false
        AppearanceStore.ThemeMode.DARK -> true
        else -> systemDark
    }
    val context = LocalContext.current
    val colors = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        if (dark) DarkColors else LightColors
    }
    MaterialTheme(colorScheme = colors, content = content)
}