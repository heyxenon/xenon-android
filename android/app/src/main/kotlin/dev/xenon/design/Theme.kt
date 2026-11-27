package dev.xenon.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.xenon.R

@Composable
fun XenonTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) Night else Day
    MaterialTheme(colorScheme = colors, typography = InterTypography, content = content)
}

object Space {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
}

private val Day = lightColorScheme(
    primary = Color(0xFF2B2E33),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFEFF0F3),
    onPrimaryContainer = Color(0xFF292B31),
    secondary = Color(0xFF2B2E33),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0x17292B30),
    onSecondaryContainer = Color(0xFF292B31),
    tertiary = Color(0xFF265BC4),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFF265BC4),
    onTertiaryContainer = Color(0xFFFFFFFF),
    background = Color(0xFFFAFCFF),
    onBackground = Color(0xFF292B31),
    surface = Color(0xFFFAFCFF),
    onSurface = Color(0xFF292B31),
    surfaceVariant = Color(0xFFEFF0F3),
    onSurfaceVariant = Color(0xFF60636A),
    surfaceTint = Color(0xFFFAFCFF),
    inverseSurface = Color(0xFF1E1F23),
    inverseOnSurface = Color(0xFFE8E9ED),
    inversePrimary = Color(0xFF90B7FF),
    error = Color(0xFFDD2729),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFEBE8),
    onErrorContainer = Color(0xFF580004),
    // Dark enough for field borders to reach 3:1 against the canvas.
    outline = Color(0xFF8A8C90),
    outlineVariant = Color(0xFFDFE1E3),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFE3E5E9),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFEFF0F3),
    surfaceContainerHighest = Color(0xFFE3E5E9),
)

private val Night = darkColorScheme(
    primary = Color(0xFFE8E9ED),
    onPrimary = Color(0xFF0E0F12),
    primaryContainer = Color(0xFF1E1F23),
    onPrimaryContainer = Color(0xFFE8E9ED),
    secondary = Color(0xFFE8E9ED),
    onSecondary = Color(0xFF0E0F12),
    secondaryContainer = Color(0x1AFFFFFF),
    onSecondaryContainer = Color(0xFFE8E9ED),
    tertiary = Color(0xFF90B7FF),
    onTertiary = Color(0xFF131518),
    tertiaryContainer = Color(0xFF1E3A6B),
    onTertiaryContainer = Color(0xFFDCE8FF),
    background = Color(0xFF0E0F12),
    onBackground = Color(0xFFE8E9ED),
    surface = Color(0xFF0E0F12),
    onSurface = Color(0xFFE8E9ED),
    surfaceVariant = Color(0xFF1E1F23),
    onSurfaceVariant = Color(0xFFB6B7BA),
    surfaceTint = Color(0xFF0E0F12),
    inverseSurface = Color(0xFFE8E9ED),
    inverseOnSurface = Color(0xFF292B31),
    inversePrimary = Color(0xFF265BC4),
    error = Color(0xFFF3413C),
    onError = Color(0xFF0F1216),
    errorContainer = Color(0xFF34120F),
    onErrorContainer = Color(0xFFFFE2DE),
    // Light enough for field borders to reach 3:1 against the canvas.
    outline = Color(0xFF76787D),
    outlineVariant = Color(0xFF2C2E33),
    surfaceBright = Color(0xFF2B2D33),
    surfaceDim = Color(0xFF0E0F12),
    surfaceContainerLowest = Color(0xFF17181C),
    surfaceContainerLow = Color(0xFF17181C),
    surfaceContainer = Color(0xFF17181C),
    surfaceContainerHigh = Color(0xFF1E1F23),
    surfaceContainerHighest = Color(0xFF2B2D33),
)

// One variable font file serves every weight; its licence is in res/raw/inter_ofl.txt.
private val Inter = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold),
)

private val InterTypography = Typography().run {
    copy(
        displayLarge = displayLarge.inInter(),
        displayMedium = displayMedium.inInter(),
        displaySmall = displaySmall.inInter(),
        headlineLarge = headlineLarge.inInter(),
        headlineMedium = headlineMedium.inInter(),
        headlineSmall = headlineSmall.inInter(),
        titleLarge = titleLarge.inInter(),
        titleMedium = titleMedium.inInter(),
        titleSmall = titleSmall.inInter(),
        bodyLarge = bodyLarge.inInter(),
        bodyMedium = bodyMedium.inInter(),
        bodySmall = bodySmall.inInter(),
        labelLarge = labelLarge.inInter(),
        labelMedium = labelMedium.inInter(),
        labelSmall = labelSmall.inInter(),
    )
}

private fun TextStyle.inInter() = copy(fontFamily = Inter)
