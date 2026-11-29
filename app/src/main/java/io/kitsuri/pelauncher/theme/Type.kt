package io.kitsuri.pelauncher.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Display type leans on Roboto's Black weight for a chunky, confident header;
// everything else stays regular/medium. One family, two clearly distinct roles.
private val Display = FontFamily(Font(familyName = DeviceFontFamilyName("sans-serif-black"), weight = FontWeight.Black))
private val Body = FontFamily.SansSerif

val LauncherTypography = Typography().let { base ->
    base.copy(
        displayLarge = base.displayLarge.copy(fontFamily = Display, color = TextPrimary),
        displayMedium = base.displayMedium.copy(fontFamily = Display, color = TextPrimary),
        displaySmall = base.displaySmall.copy(fontFamily = Display, color = TextPrimary),
        headlineLarge = base.headlineLarge.copy(fontFamily = Display, color = TextPrimary, letterSpacing = 0.sp),
        headlineMedium = base.headlineMedium.copy(fontFamily = Display, color = TextPrimary, letterSpacing = 0.sp),
        headlineSmall = base.headlineSmall.copy(fontFamily = Display, color = TextPrimary),
        titleLarge = base.titleLarge.copy(fontFamily = Body, fontWeight = FontWeight.SemiBold, color = TextPrimary),
        titleMedium = base.titleMedium.copy(fontFamily = Body, fontWeight = FontWeight.SemiBold, color = TextPrimary),
        titleSmall = base.titleSmall.copy(fontFamily = Body, fontWeight = FontWeight.SemiBold, color = TextMuted),
        bodyLarge = base.bodyLarge.copy(fontFamily = Body, color = TextPrimary),
        bodyMedium = base.bodyMedium.copy(fontFamily = Body, color = TextPrimary),
        bodySmall = base.bodySmall.copy(fontFamily = Body, color = TextMuted),
        labelLarge = base.labelLarge.copy(fontFamily = Body, fontWeight = FontWeight.SemiBold, color = TextPrimary),
        labelMedium = base.labelMedium.copy(fontFamily = Body, color = TextMuted),
        labelSmall = base.labelSmall.copy(fontFamily = Body, color = TextMuted),
    )
}
