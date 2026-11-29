package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.ThemedCard
import com.example.ui.theme.AppThemeSpec
import com.example.ui.theme.AppThemes
import com.example.ui.theme.CardVariant
import com.example.ui.theme.LocalAppThemeSpec

@Composable
fun ThemeStudioScreen(
  selectedThemeId: String,
  onSelectTheme: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val activeSpec = LocalAppThemeSpec.current

  LazyVerticalGrid(
    columns = GridCells.Adaptive(minSize = 160.dp),
    modifier = modifier.fillMaxWidth().testTag("themes_grid"),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item(span = { GridItemSpan(maxLineSpan) }) {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Palette,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = "THEME STUDIO · 10 UI STYLES",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
          )
        }
        Text(
          text = "Transform Your Workspace",
          style = MaterialTheme.typography.headlineLarge,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
          text =
            "Every theme transforms colors, card geometry, borders, typography, and navigation chrome across the whole app.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        ThemedCard(
          containerColor = activeSpec.semantic.tint,
          modifier = Modifier.testTag("active_theme_banner"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Active: ${activeSpec.name}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = activeSpec.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Surface(
              shape = RoundedCornerShape(20.dp),
              color = MaterialTheme.colorScheme.primary,
            ) {
              Text(
                text = activeSpec.styleBadge,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              )
            }
          }
        }
      }
    }

    items(AppThemes.all, key = { it.id }) { theme ->
      ThemePreviewCard(
        theme = theme,
        isSelected = theme.id == selectedThemeId,
        onClick = { onSelectTheme(theme.id) },
      )
    }
  }
}

@Composable
private fun ThemePreviewCard(
  theme: AppThemeSpec,
  isSelected: Boolean,
  onClick: () -> Unit,
) {
  val cardShape = RoundedCornerShape(theme.layout.cardCornerRadius)
  val borderColor =
    if (isSelected) theme.colorScheme.primary else theme.semantic.borderSubtle
  val borderWidth = if (isSelected) 2.5.dp else theme.layout.cardBorderWidth

  Box(
    modifier =
      Modifier.fillMaxWidth()
        .then(
          if (theme.layout.cardVariant == CardVariant.BRUTALIST_OFFSET)
            Modifier.padding(end = 3.dp, bottom = 3.dp)
          else Modifier
        )
  ) {
    if (theme.layout.cardVariant == CardVariant.BRUTALIST_OFFSET) {
      Box(
        modifier =
          Modifier.matchParentSize()
            .offset(x = 3.dp, y = 3.dp)
            .background(theme.colorScheme.outline, cardShape)
      )
    }

    Surface(
      modifier =
        Modifier.fillMaxWidth()
          .clip(cardShape)
          .clickable(onClick = onClick)
          .testTag("theme_card_${theme.id}"),
      shape = cardShape,
      color = theme.colorScheme.background,
      border = BorderStroke(borderWidth, borderColor),
      tonalElevation = theme.layout.cardElevation,
    ) {
      Column(
        modifier = Modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        // Miniature UI mockup inside the card!
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .height(68.dp)
              .clip(RoundedCornerShape((theme.layout.cardCornerRadius.value * 0.7f).dp))
              .background(
                Brush.linearGradient(
                  listOf(theme.semantic.heroStart, theme.semantic.heroEnd)
                )
              )
              .padding(10.dp)
        ) {
          Column(
            modifier = Modifier.align(Alignment.BottomStart),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Box(
              modifier =
                Modifier.width(46.dp)
                  .height(6.dp)
                  .clip(CircleShape)
                  .background(theme.colorScheme.onPrimary.copy(alpha = 0.9f))
            )
            Box(
              modifier =
                Modifier.width(74.dp)
                  .height(5.dp)
                  .clip(CircleShape)
                  .background(theme.colorScheme.onPrimary.copy(alpha = 0.55f))
            )
          }
          Icon(
            imageVector = if (theme.isDark) Icons.Filled.DarkMode else Icons.Filled.LightMode,
            contentDescription = null,
            tint = theme.colorScheme.onPrimary.copy(alpha = 0.9f),
            modifier = Modifier.size(16.dp).align(Alignment.TopEnd),
          )
        }

        // Miniature surface strip + swatches
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(8.dp))
              .background(theme.colorScheme.surface)
              .border(1.dp, theme.semantic.borderSubtle, RoundedCornerShape(8.dp))
              .padding(horizontal = 8.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Box(
            modifier =
              Modifier.size(12.dp).clip(CircleShape).background(theme.colorScheme.primary)
          )
          Box(
            modifier =
              Modifier.size(12.dp).clip(CircleShape).background(theme.colorScheme.secondary)
          )
          Box(
            modifier =
              Modifier.size(12.dp).clip(CircleShape).background(theme.semantic.success)
          )
          Spacer(Modifier.weight(1f))
          Text(
            text = theme.styleBadge,
            style = MaterialTheme.typography.labelSmall,
            color = theme.colorScheme.onSurfaceVariant,
            maxLines = 1,
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = theme.name,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = theme.colorScheme.onBackground,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = theme.subtitle,
              style = MaterialTheme.typography.labelSmall,
              color = theme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          if (isSelected) {
            Icon(
              imageVector = Icons.Filled.CheckCircle,
              contentDescription = "Selected theme",
              tint = theme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
    }
  }
}
