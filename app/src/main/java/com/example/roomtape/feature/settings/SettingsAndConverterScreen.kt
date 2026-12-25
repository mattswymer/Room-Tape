package com.example.roomtape.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import com.example.roomtape.core.model.AppSettings
import com.example.roomtape.core.model.ArInputMode
import com.example.roomtape.core.model.AreaUnit
import com.example.roomtape.core.model.InchFraction
import com.example.roomtape.core.model.LengthUnit
import com.example.roomtape.core.model.ThemeMode
import com.example.roomtape.core.model.VolumeUnit
import com.example.roomtape.core.units.UnitMath

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnitConverterScreen(
    settings: AppSettings,
    onBack: () -> Unit
) {
    var inputText by remember { mutableStateOf("12' 6\"") }
    var fallbackUnit by remember { mutableStateOf(settings.defaultUnits.lengthUnit) }
    val parsedMetres = remember(inputText, fallbackUnit) {
        UnitMath.parseLengthToMetres(inputText, fallbackUnit)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Unit Converter", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    label = { Text("Type any length (e.g. 12' 6\", 6 1/2 in, 3.2 m)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("converter_input")
                )
            }
            if (parsedMetres != null) {
                item {
                    Text("Length", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
                }
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            UnitMath.allLengthConversions(parsedMetres, settings.defaultUnits.inchFraction).forEach { (unit, value) ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(unit.label, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                item {
                    Text("As a Square (Area)", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
                }
                item {
                    val sqM = parsedMetres * parsedMetres
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            AreaUnit.entries.forEach { u ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(u.label, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(UnitMath.formatArea(sqM, u), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                item {
                    Text("As a Cube (Volume)", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
                }
                item {
                    val cuM = parsedMetres * parsedMetres * parsedMetres
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            VolumeUnit.entries.forEach { u ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(u.label, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(UnitMath.formatVolume(cuM, u), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            } else {
                item {
                    Text(
                        "Try formats like 12' 6\", 12ft 6.5in, 6 1/2 in, 3.2 m, or 450 cm.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    debugBundlePreview: String,
    arCoreVersion: String,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onOpenAccuracyLab: () -> Unit,
    onShareDebugBundle: () -> Unit,
    onBack: () -> Unit
) {
    var showDebugPreview by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text("Units & Precision", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LengthUnit.entries.forEach { u ->
                        FilterChip(
                            selected = settings.defaultUnits.lengthUnit == u,
                            onClick = { onUpdateSettings { it.copy(defaultUnits = it.defaultUnits.copy(lengthUnit = u)) } },
                            label = { Text(u.shortLabel) }
                        )
                    }
                }
            }
            item {
                Text("Inch Fraction Rounding", style = MaterialTheme.typography.titleMedium)
                Text("Finer display fractions do not increase AR accuracy.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    InchFraction.entries.forEach { f ->
                        FilterChip(
                            selected = settings.defaultUnits.inchFraction == f,
                            onClick = { onUpdateSettings { it.copy(defaultUnits = it.defaultUnits.copy(inchFraction = f)) } },
                            label = { Text(f.label) }
                        )
                    }
                }
            }
            item { HorizontalDivider() }
            item {
                Text("AR Input Mode", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ArInputMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.defaultArInputMode == mode,
                            onClick = { onUpdateSettings { it.copy(defaultArInputMode = mode) } },
                            label = { Text(mode.label) }
                        )
                    }
                }
            }
            item {
                SettingToggleRow(
                    title = "Snap enabled by default",
                    subtitle = "Snap to existing corners, edges, and right angles",
                    checked = settings.snapEnabledDefault,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(snapEnabledDefault = c) } }
                )
            }
            item {
                SettingToggleRow(
                    title = "Calibration prompt on session start",
                    subtitle = "Skippable everyday-item check when opening AR",
                    checked = settings.showCalibrationPromptEachSession,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(showCalibrationPromptEachSession = c) } }
                )
            }
            item { HorizontalDivider() }
            item {
                Text("Appearance", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { t ->
                        FilterChip(
                            selected = settings.themeMode == t,
                            onClick = { onUpdateSettings { it.copy(themeMode = t) } },
                            label = { Text(t.label) }
                        )
                    }
                }
            }
            item {
                SettingToggleRow(
                    title = "Reduced motion",
                    subtitle = "Minimize animations for comfort",
                    checked = settings.reducedMotion,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(reducedMotion = c) } }
                )
            }
            item { HorizontalDivider() }
            item {
                Text("Developer & Diagnostics", style = MaterialTheme.typography.titleMedium)
                SettingToggleRow(
                    title = "AR Debug Overlay",
                    subtitle = "Show tracking, planes, depth, hit source, spread & FPS",
                    checked = settings.debugOverlayEnabled,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(debugOverlayEnabled = c) } }
                )
                Spacer(Modifier.padding(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onOpenAccuracyLab, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.BugReport, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Accuracy Lab")
                    }
                    Button(onClick = { showDebugPreview = true }, modifier = Modifier.weight(1f).testTag("settings_debug_bundle_button")) {
                        Icon(Icons.Default.Share, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Debug bundle")
                    }
                }
                Text(
                    "ARCore installed version: $arCoreVersion",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Accuracy Limits & Privacy", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            "• Depth works best from about 0.5 to 5 m in good light.\n" +
                                "• Blank walls, glass, mirrors, shiny or dark surfaces, and very small objects reduce accuracy.\n" +
                                "• Suitable for planning and furniture fit — not cutting material, ordering countertops, or legal surveys.\n" +
                                "• Everything stays privately on your phone unless you export or share it.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showDebugPreview) {
        AlertDialog(
            onDismissRequest = { showDebugPreview = false },
            title = { Text("Preview debug bundle") },
            text = {
                LazyColumn(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    item {
                        Text(
                            text = debugBundlePreview.take(1800) + if (debugBundlePreview.length > 1800) "\n…(truncated in preview)" else "",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showDebugPreview = false; onShareDebugBundle() }) {
                    Text("Share bundle")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDebugPreview = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
