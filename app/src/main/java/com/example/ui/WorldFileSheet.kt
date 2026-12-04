package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.physics.SavedWorldSummary
import com.example.ui.theme.ApexCyan
import com.example.ui.theme.ApexOrange
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.BrakeCrimson
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.TelemetrySurfaceGlass
import com.example.ui.theme.ThrottleEmerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun WorldFileSheet(
    state: RacingUiState,
    onDismiss: () -> Unit,
    onMapNameChanged: (String) -> Unit,
    onSaveToAppLibrary: (String) -> Unit,
    onExportDeviceFile: (String) -> Unit,
    onImportDeviceFile: () -> Unit,
    onLoadSavedWorld: (String) -> Unit,
    onDeleteSavedWorld: (String) -> Unit,
    onLoadSampleTestBlock: () -> Unit
) {
    BackHandler(onBack = onDismiss)

    var nameInput by remember(state.currentMapName) { mutableStateOf(state.currentMapName) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xA6070B12))
            .clickable(onClick = onDismiss)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 560.dp)
                .fillMaxHeight(0.90f)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xF2101722))
                .border(1.4.dp, ApexCyan.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
                .clickable(enabled = false, onClick = {})
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "WORLD MAP FILES & EXPORT",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = CrispWhite
                    )
                    Text(
                        text = "Current: ${state.customWorld.roads.size} roads • ${state.customWorld.intersections.size} stops • ${state.customWorld.buildings.size} buildings",
                        fontSize = 11.sp,
                        color = MutedSlate
                    )
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(TelemetrySurfaceGlass)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                        .clickable(onClick = onDismiss)
                        .testTag("close_world_file_sheet"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close map file menu",
                        tint = CrispWhite
                    )
                }
            }

            // Status message banner
            if (!state.fileStatusMessage.isNullOrBlank()) {
                val isError = state.fileStatusMessage.startsWith("Import failed") ||
                    state.fileStatusMessage.startsWith("Could not")
                val bannerColor = if (isError) BrakeCrimson else ThrottleEmerald
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(bannerColor.copy(alpha = 0.22f))
                        .border(1.dp, bannerColor, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = state.fileStatusMessage,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CrispWhite
                    )
                }
            }

            // Map Name Input + Save / Export / Import Actions
            OutlinedTextField(
                value = nameInput,
                onValueChange = {
                    nameInput = it
                    onMapNameChanged(it)
                },
                label = { Text("Map File Name", fontSize = 11.sp) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ApexCyan,
                    unfocusedBorderColor = BorderSubtle,
                    focusedTextColor = CrispWhite,
                    unfocusedTextColor = CrispWhite,
                    focusedLabelColor = ApexCyan,
                    unfocusedLabelColor = MutedSlate
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("world_map_name_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FileActionButton(
                    icon = Icons.Rounded.Save,
                    label = "SAVE MAP",
                    accent = ThrottleEmerald,
                    tag = "save_map_local_button",
                    modifier = Modifier.weight(1f),
                    onClick = { onSaveToAppLibrary(nameInput) }
                )
                FileActionButton(
                    icon = Icons.Rounded.FileUpload,
                    label = "EXPORT FILE",
                    accent = ApexCyan,
                    tag = "export_map_file_button",
                    modifier = Modifier.weight(1f),
                    onClick = { onExportDeviceFile(nameInput) }
                )
                FileActionButton(
                    icon = Icons.Rounded.FileDownload,
                    label = "LOAD FILE",
                    accent = ApexOrange,
                    tag = "import_map_file_button",
                    modifier = Modifier.weight(1f),
                    onClick = onImportDeviceFile
                )
            }

            // Quick Sample Test Buildings Layout button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ApexOrange.copy(alpha = 0.16f))
                    .border(1.dp, ApexOrange.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                    .clickable(onClick = onLoadSampleTestBlock)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("load_test_buildings_district_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Apartment,
                    contentDescription = "Load sample test buildings block",
                    tint = ApexOrange,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "LOAD TEST BUILDINGS BLOCK",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = CrispWhite
                    )
                    Text(
                        text = "Populate a quick starter grid of roads, stops, and test buildings",
                        fontSize = 10.sp,
                        color = MutedSlate
                    )
                }
            }

            Text(
                text = "SAVED WORLD MAPS (${state.savedWorlds.size})",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = MutedSlate
            )

            if (state.savedWorlds.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x660B1018))
                        .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            tint = MutedSlate,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "No saved maps yet. Tap SAVE MAP or EXPORT FILE.",
                            fontSize = 11.sp,
                            color = MutedSlate
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(state.savedWorlds, key = { it.fileName }) { summary ->
                        SavedWorldRow(
                            summary = summary,
                            onLoad = { onLoadSavedWorld(summary.fileName) },
                            onDelete = { onDeleteSavedWorld(summary.fileName) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedWorldRow(
    summary: SavedWorldSummary,
    onLoad: () -> Unit,
    onDelete: () -> Unit
) {
    val dateLabel = remember(summary.savedAtMs) {
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(summary.savedAtMs))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(TelemetrySurfaceGlass)
            .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
            .clickable(onClick = onLoad)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = summary.mapName,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = CrispWhite
            )
            Text(
                text = "${summary.roadCount} roads • ${summary.buildingCount} bldgs • $dateLabel",
                fontSize = 10.sp,
                color = MutedSlate
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 56.dp, minHeight = 40.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(ThrottleEmerald.copy(alpha = 0.22f))
                    .border(1.dp, ThrottleEmerald, RoundedCornerShape(9.dp))
                    .clickable(onClick = onLoad)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("LOAD", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = CrispWhite)
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(BrakeCrimson.copy(alpha = 0.20f))
                    .border(1.dp, BrakeCrimson.copy(alpha = 0.7f), RoundedCornerShape(9.dp))
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Delete ${summary.mapName}",
                    tint = BrakeCrimson,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun FileActionButton(
    icon: ImageVector,
    label: String,
    accent: Color,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(accent.copy(alpha = 0.22f))
            .border(1.2.dp, accent, RoundedCornerShape(11.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = CrispWhite,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.size(5.dp))
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = CrispWhite
        )
    }
}
