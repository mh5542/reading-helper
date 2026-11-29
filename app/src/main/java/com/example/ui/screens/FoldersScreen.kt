package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.FolderSummary
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalAppThemeSpec
import com.example.ui.viewmodel.MainUiState

@Composable
fun FoldersScreen(
  state: MainUiState,
  onBreadcrumbClick: (Int) -> Unit,
  onEnterFolder: (String) -> Unit,
  onStudyScope: (List<String>) -> Unit,
  onDeleteFolder: () -> Unit,
  onOpenImportTab: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val spec = LocalAppThemeSpec.current
  val scoped = state.scopedQuestions
  val kids = state.folderChildren
  val isRoot = state.currentPath.isEmpty()
  val unseenCount = scoped.count { !it.seen }
  val wrongCount = scoped.count { it.isWrong }
  val masteredCount = scoped.count { it.memorized == 1 }

  LazyColumn(
    modifier = modifier.fillMaxWidth().testTag("folders_lazy_column"),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = "Folders & Files",
          style = MaterialTheme.typography.headlineMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
          text =
            "Select a folder to study all nested subjects together, or tap a specific JSON file to study just that file.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    // Breadcrumb trail
    item {
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        TextButton(
          onClick = { onBreadcrumbClick(-1) },
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
          modifier = Modifier.heightIn(min = 40.dp).testTag("folder_breadcrumb_root"),
        ) {
          Text(
            text = "All Folders",
            fontWeight = if (isRoot) FontWeight.Bold else FontWeight.SemiBold,
          )
        }
        state.currentPath.forEachIndexed { idx, segment ->
          Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
          )
          TextButton(
            onClick = { onBreadcrumbClick(idx) },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            modifier = Modifier.heightIn(min = 40.dp).testTag("folder_breadcrumb_$idx"),
          ) {
            Text(
              text = segment,
              fontWeight =
                if (idx == state.currentPath.lastIndex) FontWeight.Bold else FontWeight.Medium,
            )
          }
        }
      }
    }

    // Current scope summary card + Study CTA
    if (scoped.isNotEmpty()) {
      item {
        ThemedCard(
          containerColor = spec.semantic.tint,
          borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
          modifier = Modifier.fillMaxWidth().testTag("folders_scope_summary_card"),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text =
                if (isRoot) "All Library" else state.currentPath.joinToString(" › "),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text =
                "${scoped.size} questions · $unseenCount unseen · $wrongCount wrong · $masteredCount memorized",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
              onClick = { onStudyScope(state.currentPath) },
              modifier =
                Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("study_selected_folder_btn"),
              shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
            ) {
              Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(8.dp))
              Text(
                text =
                  if (isRoot) "Study All Library (${scoped.size})"
                  else "Study This Folder (${scoped.size})",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }
    } else {
      item {
        ThemedCard(modifier = Modifier.fillMaxWidth()) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Box(
              modifier =
                Modifier.size(56.dp)
                  .clip(CircleShape)
                  .background(spec.semantic.tint),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Filled.FolderOpen,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp),
              )
            }
            Text(
              text = if (isRoot) "No folders imported yet" else "This folder is empty",
              style = MaterialTheme.typography.titleMedium,
            )
            Text(
              text = "Use the Import tab to link your Source Folder, ZIP file, or JSON files.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
              onClick = onOpenImportTab,
              modifier = Modifier.heightIn(min = 48.dp).testTag("folders_empty_import_btn"),
              shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
            ) {
              Text("Go to Import")
            }
          }
        }
      }
    }

    if (kids.isNotEmpty()) {
      item {
        Text(
          text = "FOLDERS & JSON FILES (${kids.size})",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(top = 4.dp),
        )
      }
      items(kids, key = { it.name }) { folder ->
        HierarchicalFolderRow(
          folder = folder,
          onOpenOrDrill = {
            if (folder.hasSubfolders) {
              onEnterFolder(folder.name)
            } else {
              onStudyScope(state.currentPath + folder.name)
            }
          },
          onStudyThisFolder = { onStudyScope(state.currentPath + folder.name) },
        )
      }
    }

    if (!isRoot && scoped.isNotEmpty()) {
      item {
        Spacer(Modifier.height(4.dp))
        OutlinedButton(
          onClick = onDeleteFolder,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("delete_folder_btn"),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = spec.semantic.danger),
          border = BorderStroke(1.dp, spec.semantic.danger.copy(alpha = 0.5f)),
        ) {
          Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text("Remove questions in this folder")
        }
      }
    }
  }
}

@Composable
private fun HierarchicalFolderRow(
  folder: FolderSummary,
  onOpenOrDrill: () -> Unit,
  onStudyThisFolder: () -> Unit,
) {
  val spec = LocalAppThemeSpec.current
  val progress =
    if (folder.totalCount > 0) folder.seenCount.toFloat() / folder.totalCount.toFloat() else 0f

  ThemedCard(
    onClick = onOpenOrDrill,
    modifier = Modifier.fillMaxWidth().testTag("folder_row_${folder.name}"),
    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
        imageVector = if (folder.hasSubfolders) Icons.Filled.Folder else Icons.Filled.Description,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
          text = folder.name,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text =
            if (folder.hasSubfolders) "${folder.totalCount} questions · Tap to open folder"
            else "${folder.totalCount} questions · Tap to study file",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        LinearProgressIndicator(
          progress = { progress },
          modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
          strokeCap = StrokeCap.Round,
          color = MaterialTheme.colorScheme.primary,
          trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
      }
      if (folder.hasSubfolders) {
        FilledTonalButton(
          onClick = onStudyThisFolder,
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
          modifier = Modifier.heightIn(min = 38.dp).testTag("study_folder_${folder.name}"),
          shape = RoundedCornerShape(spec.layout.buttonCornerRadius),
        ) {
          Text("Study", style = MaterialTheme.typography.labelMedium)
        }
      } else {
        Icon(
          imageVector = Icons.Filled.ChevronRight,
          contentDescription = "Study file",
          tint = MaterialTheme.colorScheme.primary,
        )
      }
    }
  }
}
