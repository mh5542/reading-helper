package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

val DisplaySansFamily = FontFamily(Font(R.font.plus_jakarta_sans, FontWeight.Normal))
val DisplaySerifFamily = FontFamily(Font(R.font.playfair_display, FontWeight.Normal))
val BodyInternationalFamily =
  FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.hind_siliguri, FontWeight.Normal),
  )
val BengaliReadableFamily = FontFamily(Font(R.font.hind_siliguri, FontWeight.Normal))
val MonoTelemetryFamily = FontFamily(Font(R.font.jetbrains_mono, FontWeight.Normal))

fun buildAppTypography(useSerifDisplay: Boolean, useMonoMeta: Boolean): Typography {
  val displayFont = if (useSerifDisplay) DisplaySerifFamily else DisplaySansFamily
  val metaFont = if (useMonoMeta) MonoTelemetryFamily else BodyInternationalFamily

  return Typography(
    displaySmall =
      TextStyle(
        fontFamily = displayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.5).sp,
      ),
    headlineLarge =
      TextStyle(
        fontFamily = displayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.3).sp,
      ),
    headlineMedium =
      TextStyle(
        fontFamily = displayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.2).sp,
      ),
    titleLarge =
      TextStyle(
        fontFamily = BengaliReadableFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 29.sp,
      ),
    titleMedium =
      TextStyle(
        fontFamily = DisplaySansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
      ),
    bodyLarge =
      TextStyle(
        fontFamily = BengaliReadableFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
      ),
    bodyMedium =
      TextStyle(
        fontFamily = BodyInternationalFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
      ),
    labelLarge =
      TextStyle(
        fontFamily = DisplaySansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
      ),
    labelMedium =
      TextStyle(
        fontFamily = metaFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.6.sp,
      ),
    labelSmall =
      TextStyle(
        fontFamily = metaFont,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp,
      ),
  )
}
