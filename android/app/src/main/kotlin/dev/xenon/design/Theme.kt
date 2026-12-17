package dev.xenon.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import dev.xenon.shared.R

@Composable
fun XenonTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = schemeOf(if (dark) Look.dark else Look.light, dark),
        typography = InterTypography,
        content = content
    )
}

object XenonTheme {
    // The look's colours for roles Material has no slot for, such as ok.
    val colors: Look.Colors
        @Composable get() = if (isSystemInDarkTheme()) Look.dark else Look.light
}

private fun schemeOf(look: Look.Colors, dark: Boolean) = with(look) {
    (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = strong,
        onPrimary = onStrong,
        primaryContainer = container,
        onPrimaryContainer = ink,
        secondary = strong,
        onSecondary = onStrong,
        secondaryContainer = tonal,
        onSecondaryContainer = ink,
        tertiary = link,
        onTertiary = onLink,
        tertiaryContainer = bubble,
        onTertiaryContainer = onBubble,
        background = canvas,
        onBackground = ink,
        surface = canvas,
        onSurface = ink,
        surfaceVariant = container,
        onSurfaceVariant = quiet,
        surfaceTint = canvas,
        error = fail,
        onError = onFail,
        errorContainer = failContainer,
        onErrorContainer = onFailContainer,
        outline = outline,
        outlineVariant = rule,
        surfaceBright = if (dark) raised else card,
        surfaceDim = if (dark) canvas else raised,
        surfaceContainerLowest = card,
        surfaceContainerLow = card,
        surfaceContainer = card,
        surfaceContainerHigh = container,
        surfaceContainerHighest = raised
    )
}

// One variable font file serves every weight; its licence is in the shared module's res/raw/inter_ofl.txt.
private val Inter = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold)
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
        labelSmall = labelSmall.inInter()
    )
}

private fun TextStyle.inInter() = copy(fontFamily = Inter)
