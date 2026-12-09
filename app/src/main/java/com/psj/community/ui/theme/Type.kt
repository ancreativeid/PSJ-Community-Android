package com.psj.community.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.psj.community.R

val PSJFontFamily = FontFamily(
    Font(R.font.poppins_regular, FontWeight.Normal),
    Font(R.font.poppins_medium, FontWeight.Medium),
    Font(R.font.poppins_semibold, FontWeight.SemiBold),
    Font(R.font.poppins_bold, FontWeight.Bold)
)
private fun psjText(weight: FontWeight, size: Int, line: Int) = TextStyle(fontFamily = PSJFontFamily, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)
val Typography = Typography(
    displayLarge = psjText(FontWeight.Bold, 57, 64), displayMedium = psjText(FontWeight.Bold, 45, 52), displaySmall = psjText(FontWeight.SemiBold, 36, 44),
    headlineLarge = psjText(FontWeight.Bold, 32, 40), headlineMedium = psjText(FontWeight.SemiBold, 28, 36), headlineSmall = psjText(FontWeight.SemiBold, 24, 32),
    titleLarge = psjText(FontWeight.SemiBold, 22, 28), titleMedium = psjText(FontWeight.SemiBold, 16, 24), titleSmall = psjText(FontWeight.Medium, 14, 20),
    bodyLarge = psjText(FontWeight.Normal, 16, 24), bodyMedium = psjText(FontWeight.Normal, 14, 22), bodySmall = psjText(FontWeight.Normal, 12, 18),
    labelLarge = psjText(FontWeight.SemiBold, 14, 20), labelMedium = psjText(FontWeight.Medium, 12, 16), labelSmall = psjText(FontWeight.Medium, 11, 16)
)
