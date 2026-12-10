package app.openisland.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import app.openisland.settings.AppThemeMode
import app.openisland.settings.SettingsRepository
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Bg = Color(0xFF0B0B0F)
val Card = Color(0xFF15151B)
val CardHigh = Color(0xFF1E1E26)
val Accent = Color(0xFF8AA4FF)
val TextDim = Color(0xFF9A9AA6)
val Success = Color(0xFF34C759)
val Warning = Color(0xFFFF9F0A)
val Danger = Color(0xFFFF453A)

private val darkScheme = darkColorScheme(
    primary = Accent,
    onPrimary = Color(0xFF0B1033),
    primaryContainer = Color(0xFF26305C),
    onPrimaryContainer = Color(0xFFDDE3FF),
    secondary = Color(0xFFBFC6DC),
    background = Bg,
    onBackground = Color(0xFFF2F2F5),
    surface = Bg,
    onSurface = Color(0xFFF2F2F5),
    surfaceVariant = CardHigh,
    onSurfaceVariant = TextDim,
    surfaceContainerLowest = Color(0xFF070709),
    surfaceContainerLow = Card,
    surfaceContainer = Card,
    surfaceContainerHigh = CardHigh,
    surfaceContainerHighest = Color(0xFF26262F),
    outline = Color(0xFF3A3A44),
    outlineVariant = Color(0xFF26262E),
    error = Danger,
)

private val typography = Typography(
    headlineLarge = TextStyle(fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
)

private val pureBlackScheme = darkScheme.copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0E0E10),
    surfaceContainer = Color(0xFF0E0E10),
    surfaceContainerHigh = Color(0xFF17171B),
    surfaceContainerHighest = Color(0xFF1F1F24),
)

private val lightScheme = lightColorScheme(
    primary = Color(0xFF3D5AFE),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE3FF),
    onPrimaryContainer = Color(0xFF0B1033),
    secondary = Color(0xFF5A5F73),
    background = Color(0xFFF4F4F7),
    onBackground = Color(0xFF111114),
    surface = Color(0xFFF4F4F7),
    onSurface = Color(0xFF111114),
    surfaceVariant = Color(0xFFE6E6EC),
    onSurfaceVariant = Color(0xFF5B5B66),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFEDEDF2),
    surfaceContainerHighest = Color(0xFFE4E4EA),
    outline = Color(0xFFC4C4CC),
    outlineVariant = Color(0xFFE2E2E8),
    error = Danger,
)

/** Whether the settings app should currently be dark. */
@Composable
fun appIsDark(): Boolean {
    val s = SettingsRepository.settings.collectAsState().value
    return when (s.appTheme) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
    }
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val s = SettingsRepository.settings.collectAsState().value
    val scheme = when {
        !appIsDark() -> lightScheme
        s.pureBlack -> pureBlackScheme
        else -> darkScheme
    }
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
