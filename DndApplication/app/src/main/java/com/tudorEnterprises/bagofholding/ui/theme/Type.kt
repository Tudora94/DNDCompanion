package com.tudorEnterprises.bagofholding.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.tudorEnterprises.bagofholding.R

/** Cinzel (SIL Open Font License; the licence ships in assets/licenses) for headings. Body text stays in the system font. */
val Cinzel = FontFamily(
    Font(R.font.cinzel_regular, FontWeight.Normal),
    Font(R.font.cinzel_semibold, FontWeight.SemiBold),
)

/** The heading style used on cards and section titles: Cinzel, a little letter-spaced. */
val HeadingStyle = TextStyle(fontFamily = Cinzel, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, color = AppColors.Text)

private val default = Typography()

private fun TextStyle.heading() = copy(fontFamily = Cinzel, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp)

/** Display, headline and title styles in Cinzel; body and label styles keep the system font for readability. */
val Typography = Typography(
    displayLarge = default.displayLarge.heading(),
    displayMedium = default.displayMedium.heading(),
    displaySmall = default.displaySmall.heading(),
    headlineLarge = default.headlineLarge.heading(),
    headlineMedium = default.headlineMedium.heading(),
    headlineSmall = default.headlineSmall.heading(),
    titleLarge = default.titleLarge.heading(),
    titleMedium = default.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    titleSmall = default.titleSmall.copy(fontWeight = FontWeight.SemiBold),
)
