package com.example.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

val LocalAppThemeSpec = staticCompositionLocalOf { AppThemes.all.first() }

@Composable
fun McqTrainerTheme(
  themeSpec: AppThemeSpec = AppThemes.all.first(),
  content: @Composable () -> Unit,
) {
  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = (view.context as? Activity)?.window ?: return@SideEffect
      val controller = WindowCompat.getInsetsController(window, view)
      controller.isAppearanceLightStatusBars = !themeSpec.isDark
      controller.isAppearanceLightNavigationBars = !themeSpec.isDark
    }
  }

  val typography =
    buildAppTypography(
      useSerifDisplay = themeSpec.layout.useSerifDisplay,
      useMonoMeta = themeSpec.layout.useMonoMeta,
    )

  CompositionLocalProvider(LocalAppThemeSpec provides themeSpec) {
    MaterialTheme(
      colorScheme = themeSpec.colorScheme,
      typography = typography,
      shapes = themeSpec.shapes,
      content = content,
    )
  }
}
