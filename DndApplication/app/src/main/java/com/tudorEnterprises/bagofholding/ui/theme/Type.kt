package com.tudorEnterprises.bagofholding.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.tudorEnterprises.bagofholding.R

/** Cinzel (SIL Open Font License; the licence ships in assets/licenses) for headings. */
val Cinzel = FontFamily(
    Font(R.font.cinzel_regular, FontWeight.Normal),
    Font(R.font.cinzel_semibold, FontWeight.SemiBold),
)

/** Inter (SIL Open Font License; the licence ships in assets/licenses) for body text, labels and buttons (#176). */
val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
)

/** The heading style used on cards and section titles: Cinzel, a little letter-spaced. */
val HeadingStyle = TextStyle(fontFamily = Cinzel, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, color = AppColors.Text)

/** Small labels above fields and sections: Inter 12, capitals, letter-spaced, muted. Upper-case the text yourself. */
val LabelStyle = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, letterSpacing = 1.4.sp, color = AppColors.Muted)

private val default = Typography()

private fun TextStyle.heading() = copy(fontFamily = Cinzel, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp)
/** Inter as the canvas sets it: no extra letter spacing (Material adds up to 0.5sp). */
private fun TextStyle.body() = copy(fontFamily = Inter, letterSpacing = 0.sp)

/** Display, headline and title-large styles in Cinzel; everything else in Inter, which reads well at the table. */
val Typography = Typography(
    displayLarge = default.displayLarge.heading(),
    displayMedium = default.displayMedium.heading(),
    displaySmall = default.displaySmall.heading(),
    headlineLarge = default.headlineLarge.heading(),
    headlineMedium = default.headlineMedium.heading(),
    headlineSmall = default.headlineSmall.heading(),
    titleLarge = default.titleLarge.heading(),
    titleMedium = default.titleMedium.body().copy(fontWeight = FontWeight.SemiBold),
    titleSmall = default.titleSmall.body().copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = default.bodyLarge.body(),
    bodyMedium = default.bodyMedium.body(),
    bodySmall = default.bodySmall.body(),
    labelLarge = default.labelLarge.body(),
    labelMedium = default.labelMedium.body(),
    labelSmall = default.labelSmall.body(),
)
