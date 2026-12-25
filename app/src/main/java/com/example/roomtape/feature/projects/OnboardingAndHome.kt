package com.example.roomtape.feature.projects

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Architecture
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.roomtape.ar.api.ArAvailability
import com.example.roomtape.core.design.RoomPlanThumbnail
import com.example.roomtape.core.model.ProjectSummary
import com.example.roomtape.core.model.QuickSave
import com.example.roomtape.core.model.UnitPrefs
import com.example.roomtape.core.units.UnitMath
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun OnboardingScreen(
    onGetStarted: () -> Unit
) {
    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Architecture,
                            contentDescription = "RoomTape",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
                Text("RoomTape", style = MaterialTheme.typography.displayLarge)
                Text(
                    "Measure anything with the camera, and build editable multi-level floor plans that survive between sessions.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    InfoBullet(
                        icon = Icons.Default.Straighten,
                        title = "Quick Measure",
                        body = "Crosshair + lock button by default, or switch to tap-to-place with a magnifier. Distance, path, area, height, and box."
                    )
                    InfoBullet(
                        icon = Icons.Default.Architecture,
                        title = "Editable Floor Plans",
                        body = "Capture one room at a time, join rooms at doorways, adjust wall thickness, and override any number with a tape value."
                    )
                    InfoBullet(
                        icon = Icons.Default.WarningAmber,
                        title = "Honest Accuracy Limits",
                        body = "Best between ~0.5–5 m in good light on textured surfaces. For planning and furniture fit — not cutting material or legal surveys."
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onGetStarted,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("onboarding_start_button")
                ) {
                    Text("Get started")
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                }
                Text(
                    "Camera permission is requested only when you open an AR screen.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun InfoBullet(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 2.dp)
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    projects: List<ProjectSummary>,
    quickSaves: List<QuickSave>,
    units: UnitPrefs,
    arAvailability: ArAvailability,
    isDebugBuild: Boolean,
    snackbarHostState: SnackbarHostState,
    onOpenQuickMeasure: () -> Unit,
    onOpenAccuracyLab: () -> Unit,
    onCreateProject: (name: String, firstLevel: String) -> Unit,
    onOpenProject: (String) -> Unit,
    onRenameProject: (String, String) -> Unit,
    onDuplicateProject: (String) -> Unit,
    onBackupProjectZip: (String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onImportZip: (Uri) -> Unit,
    onDeleteQuickSave: (String) -> Unit,
    onOpenConverter: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var showNewDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<ProjectSummary?>(null) }

    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportZip(uri)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text("RoomTape", style = MaterialTheme.typography.headlineMedium)
                },
                actions = {
                    IconButton(onClick = { zipPicker.launch(arrayOf("application/zip", "application/octet-stream")) }, modifier = Modifier.testTag("home_import_zip")) {
                        Icon(Icons.Default.FileOpen, contentDescription = "Import project zip")
                    }
                    IconButton(onClick = onOpenConverter, modifier = Modifier.testTag("home_converter_button")) {
                        Icon(Icons.Default.Calculate, contentDescription = "Unit converter")
                    }
                    IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("home_settings_button")) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // AR Availability notice if unsupported on real device
            if (arAvailability != ArAvailability.READY && !isDebugBuild) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Text(
                                text = if (arAvailability == ArAvailability.NEEDS_INSTALL_OR_UPDATE)
                                    "Google Play Services for AR needs installing or updating. Manual floor plans still work."
                                else
                                    "AR camera measuring isn't supported on this device. No simulated readings are shown — drawing, typing dimensions, editing, and export all work.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            // Two primary buttons: Measure & New floor plan
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val arClickable = arAvailability == ArAvailability.READY || isDebugBuild
                    Card(
                        onClick = onOpenQuickMeasure,
                        enabled = arClickable,
                        modifier = Modifier
                            .weight(1f)
                            .height(118.dp)
                            .testTag("home_measure_button"),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(16.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(28.dp))
                            Column {
                                Text("Measure", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    if (arClickable) "Quick AR tools" else "AR unavailable",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }

                    Card(
                        onClick = { showNewDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .height(118.dp)
                            .testTag("home_new_plan_button"),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(16.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                            Column {
                                Text("New floor plan", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    "Multi-level project",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Stage 0 Accuracy Lab shortcut (always accessible in debug builds & for field accuracy validation)
            item {
                OutlinedButton(
                    onClick = onOpenAccuracyLab,
                    enabled = arAvailability == ArAvailability.READY || isDebugBuild,
                    modifier = Modifier.fillMaxWidth().testTag("home_stage0_lab_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.BugReport, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (isDebugBuild) "Stage 0 Accuracy Lab (Debug / Field Test)" else "Field Accuracy Check vs. Tape Measure")
                }
            }

            // Most recent project Continue banner
            val latest = projects.firstOrNull()
            if (latest != null) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            RoomPlanThumbnail(polygons = latest.thumbnailRooms, modifier = Modifier.size(56.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Last edited", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                Text(latest.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                Text(
                                    "${latest.levelCount} ${if (latest.levelCount == 1) "level" else "levels"} · ${UnitMath.formatArea(latest.totalAreaSqM, units.areaUnit)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Button(
                                onClick = { onOpenProject(latest.id) },
                                modifier = Modifier.testTag("home_continue_button")
                            ) {
                                Text("Continue")
                            }
                        }
                    }
                }
            }

            // Projects header
            item {
                Text("Projects", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 4.dp))
            }

            if (projects.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Architecture, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(36.dp))
                            Text("No floor plans yet", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Tap New floor plan to create a multi-level project, or Measure for a quick camera reading.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(projects, key = { it.id }) { proj ->
                    ProjectRowCard(
                        project = proj,
                        units = units,
                        onOpen = { onOpenProject(proj.id) },
                        onRename = { renameTarget = proj },
                        onDuplicate = { onDuplicateProject(proj.id) },
                        onBackup = { onBackupProjectZip(proj.id) },
                        onDelete = { onDeleteProject(proj.id) }
                    )
                }
            }

            // Quick Saves section
            if (quickSaves.isNotEmpty()) {
                item {
                    Text("Quick saves", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 8.dp))
                }
                items(quickSaves.take(10), key = { it.id }) { qs ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(qs.label, style = MaterialTheme.typography.titleMedium)
                                val displayVal = when {
                                    qs.areaSqM != null -> UnitMath.formatArea(qs.areaSqM, units.areaUnit)
                                    qs.volumeCuM != null -> UnitMath.formatVolume(qs.volumeCuM, units.volumeUnit)
                                    else -> UnitMath.formatLength(qs.primaryMetres, units.lengthUnit, units.inchFraction)
                                }
                                Text(
                                    "${qs.mode.label} · ~$displayVal",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(onClick = { onDeleteQuickSave(qs.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete quick save", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewDialog) {
        NewProjectDialog(
            onCreate = { name, level ->
                showNewDialog = false
                onCreateProject(name, level)
            },
            onDismiss = { showNewDialog = false }
        )
    }

    renameTarget?.let { target ->
        RenameProjectDialog(
            currentName = target.name,
            onConfirm = { newName ->
                renameTarget = null
                onRenameProject(target.id, newName)
            },
            onDismiss = { renameTarget = null }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProjectRowCard(
    project: ProjectSummary,
    units: UnitPrefs,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onBackup: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val dateStr = remember(project.updatedAt) {
        SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(project.updatedAt))
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onOpen, onLongClick = { menuExpanded = true })
            .testTag("project_card_${project.id}"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RoomPlanThumbnail(polygons = project.thumbnailRooms, modifier = Modifier.size(60.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(project.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${project.levelCount} ${if (project.levelCount == 1) "level" else "levels"} · ${project.roomCount} ${if (project.roomCount == 1) "room" else "rooms"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "Edited $dateStr · ${UnitMath.formatArea(project.totalAreaSqM, units.areaUnit)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Project options")
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(text = { Text("Rename") }, onClick = { menuExpanded = false; onRename() })
                    DropdownMenuItem(text = { Text("Duplicate") }, onClick = { menuExpanded = false; onDuplicate() })
                    DropdownMenuItem(
                        text = { Text("Back up (.zip)") },
                        leadingIcon = { Icon(Icons.Default.FolderZip, contentDescription = null) },
                        onClick = { menuExpanded = false; onBackup() }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                        onClick = { menuExpanded = false; onDelete() }
                    )
                }
            }
        }
    }
}

@Composable
private fun NewProjectDialog(
    onCreate: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("My Home") }
    var firstLevel by remember { mutableStateOf("Ground") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New floor plan") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Project name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_project_name_input")
                )
                OutlinedTextField(
                    value = firstLevel,
                    onValueChange = { firstLevel = it },
                    label = { Text("First level (e.g. Ground, Basement)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onCreate(name, firstLevel) }, modifier = Modifier.testTag("new_project_confirm")) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun RenameProjectDialog(
    currentName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(currentName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename project") },
        text = {
            OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
        },
        confirmButton = { Button(onClick = { onConfirm(name) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
