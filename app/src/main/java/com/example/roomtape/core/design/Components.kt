package com.example.roomtape.core.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.roomtape.ar.api.ArTelemetry
import com.example.roomtape.ar.api.TrackingStatus
import com.example.roomtape.core.geometry.CalibrationOutcome
import com.example.roomtape.core.geometry.CalibrationReference
import com.example.roomtape.core.geometry.RoomTapeGeometry
import com.example.roomtape.core.model.DimensionSource
import com.example.roomtape.core.model.Quality
import com.example.roomtape.core.model.UnitPrefs
import com.example.roomtape.core.model.Vec2
import com.example.roomtape.core.units.UnitMath
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.RtCautionAmber
import com.example.ui.theme.RtErrorRedDark
import com.example.ui.theme.RtHudBorder
import com.example.ui.theme.RtHudSurface
import com.example.ui.theme.RtHudText
import com.example.ui.theme.RtHudTextMuted
import com.example.ui.theme.RtTealDark
import kotlin.math.min

/**
 * Trust badge pairing icon + text (never color alone).
 */
@Composable
fun TrustBadge(
    source: DimensionSource,
    quality: Quality,
    onDarkHud: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isVerified = source == DimensionSource.USER_VERIFIED
    val icon = when {
        isVerified -> Icons.Default.CheckCircle
        quality == Quality.GOOD -> Icons.Default.Info
        quality == Quality.FAIR -> Icons.Default.WarningAmber
        else -> Icons.Default.ErrorOutline
    }
    val label = when {
        isVerified -> "Verified"
        quality == Quality.GOOD -> "~ Est · Good"
        quality == Quality.FAIR -> "~ Est · Fair"
        else -> "~ Est · Poor"
    }
    val tint = when {
        isVerified -> if (onDarkHud) RtTealDark else MaterialTheme.colorScheme.primary
        quality == Quality.POOR -> if (onDarkHud) RtErrorRedDark else MaterialTheme.colorScheme.error
        quality == Quality.FAIR -> RtCautionAmber
        else -> if (onDarkHud) RtHudTextMuted else MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = tint)
    }
}

@Composable
fun TrackingStatusPill(
    status: TrackingStatus,
    modifier: Modifier = Modifier
) {
    val tint = when {
        status == TrackingStatus.GOOD -> RtTealDark
        status == TrackingStatus.FAIR -> RtCautionAmber
        status == TrackingStatus.SEARCHING || status == TrackingStatus.INITIALIZING -> RtHudTextMuted
        else -> RtErrorRedDark
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = RtHudSurface,
        border = BorderStroke(1.dp, RtHudBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(tint, CircleShape)
            )
            Text(
                text = status.label,
                style = MaterialTheme.typography.labelSmall,
                color = RtHudText
            )
        }
    }
}

@Composable
fun ArDebugOverlay(
    telemetry: ArTelemetry,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.testTag("ar_debug_overlay"),
        shape = RoundedCornerShape(10.dp),
        color = Color(0xCC06090C),
        border = BorderStroke(1.dp, if (telemetry.isSimulated) RtCautionAmber else RtHudBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (telemetry.isSimulated) {
                Text(
                    text = "DEBUG FAKE ENGINE (NOT REAL AR)",
                    color = RtCautionAmber,
                    fontFamily = JetBrainsMonoFont,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "AR ${telemetry.arCoreVersion} · ${telemetry.fps} fps",
                color = RtTealDark,
                fontFamily = JetBrainsMonoFont,
                fontSize = 10.sp
            )
            Text(
                text = "Track: ${telemetry.tracking.name} · Planes: ${telemetry.planeCount}",
                color = RtHudText,
                fontFamily = JetBrainsMonoFont,
                fontSize = 10.sp
            )
            Text(
                text = "Depth: ${if (telemetry.depthEnabled) "ON" else "OFF"} · Hit: ${telemetry.hitSource?.name ?: "NONE"}",
                color = RtHudText,
                fontFamily = JetBrainsMonoFont,
                fontSize = 10.sp
            )
            Text(
                text = "Spread: ${"%.1f".format(telemetry.sampleSpreadM * 1000.0)} mm",
                color = RtHudTextMuted,
                fontFamily = JetBrainsMonoFont,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
fun RoomPlanThumbnail(
    polygons: List<List<Vec2>>,
    modifier: Modifier = Modifier
) {
    val strokeColor = MaterialTheme.colorScheme.primary
    val fillColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    val bgColor = MaterialTheme.colorScheme.surfaceVariant
    Canvas(
        modifier = modifier
            .background(bgColor, RoundedCornerShape(10.dp))
    ) {
        val allPts = polygons.flatten()
        if (allPts.isEmpty()) {
            // Simple empty drafting grid icon lines
            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            drawRect(
                color = strokeColor.copy(alpha = 0.35f),
                topLeft = Offset(size.width * 0.22f, size.height * 0.26f),
                size = androidx.compose.ui.geometry.Size(size.width * 0.56f, size.height * 0.48f),
                style = Stroke(width = 1.5.dp.toPx(), pathEffect = dash)
            )
            return@Canvas
        }
        val minX = allPts.minOf { it.x }
        val maxX = allPts.maxOf { it.x }
        val minY = allPts.minOf { it.y }
        val maxY = allPts.maxOf { it.y }
        val spanX = (maxX - minX).coerceAtLeast(0.5)
        val spanY = (maxY - minY).coerceAtLeast(0.5)
        val pad = 8.dp.toPx()
        val scale = min((size.width - pad * 2) / spanX, (size.height - pad * 2) / spanY).toFloat()
        val ox = (size.width - (spanX * scale).toFloat()) * 0.5f - (minX * scale).toFloat()
        val oy = (size.height - (spanY * scale).toFloat()) * 0.5f - (minY * scale).toFloat()

        polygons.forEach { poly ->
            if (poly.size < 3) return@forEach
            val path = Path()
            poly.forEachIndexed { idx, p ->
                val sx = ox + (p.x * scale).toFloat()
                val sy = oy + (p.y * scale).toFloat()
                if (idx == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
            }
            path.close()
            drawPath(path, fillColor)
            drawPath(path, strokeColor, style = Stroke(width = 1.8.dp.toPx()))
        }
    }
}

/**
 * Reusable everyday-item calibration sheet:
 * - Bank card, US Letter, A4: may apply a cautious correction after repeatability checks; longer references are more reliable.
 * - Tape measure or custom known length: 3-trial median scaling correction.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalibrationSheet(
    unitPrefs: UnitPrefs,
    lastMeasuredDistanceM: Double?,
    onApplyCorrection: (factor: Double, label: String) -> Unit,
    onDismiss: () -> Unit,
    onSkipSession: () -> Unit,
    recordedTrials: List<Double>,
    onTrialsChange: (List<Double>) -> Unit,
    selectedReferenceId: String,
    onReferenceIdChange: (String) -> Unit,
    customLengthInput: String,
    onCustomLengthInputChange: (String) -> Unit,
    isSessionStartPrompt: Boolean = false
) {
    val selectedRef = RoomTapeGeometry.STANDARD_CALIBRATION_REFS.firstOrNull { it.id == selectedReferenceId }
        ?: RoomTapeGeometry.STANDARD_CALIBRATION_REFS.first()
    val customInput = customLengthInput
    val useCustom = customInput.isNotBlank()
    val trials = recordedTrials
    var outcome by remember { mutableStateOf<CalibrationOutcome?>(null) }

    val activeTrueLengthM = if (useCustom) {
        UnitMath.parseLengthToMetres(customInput, unitPrefs.lengthUnit)
    } else selectedRef.lengthM
    val activeLabel = if (useCustom) "Custom (${customInput.ifBlank { "reference" }})" else selectedRef.label

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Default.Straighten, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text(
                        text = if (isSessionStartPrompt) "Quick calibration check" else "Calibrate session",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Short references can correct scale, but endpoint slip matters more. Longer references are preferred.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider()

            Surface(
                modifier = Modifier.fillMaxWidth().testTag("calibration_instructions"),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("How to calibrate", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    Text(
                        "1. Choose the exact reference below (card or paper).\n" +
                            "2. Measure its LONG edge in Distance mode: lock one end, then the other. Aim corner-to-corner along the edge.\n" +
                            "3. Return here and tap Use reading. For a 3-trial check, close this sheet, repeat the measurement from scratch, then record the next reading. Your trials are retained.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    val calibrationOutlineColor = MaterialTheme.colorScheme.onSecondaryContainer
                    val calibrationAccentColor = MaterialTheme.colorScheme.primary
                    Canvas(modifier = Modifier.fillMaxWidth().height(68.dp)) {
                        val cardW = size.width * 0.62f
                        val cardH = cardW / 1.586f
                        val left = (size.width - cardW) / 2f
                        val top = (size.height - cardH) / 2f
                        val right = left + cardW
                        val bottom = top + cardH
                        drawRoundRect(
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            topLeft = Offset(left, top),
                            size = androidx.compose.ui.geometry.Size(cardW, cardH),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()),
                            style = Stroke(width = 2.dp.toPx())
                        )
                        val lineY = bottom - 8.dp.toPx()
                        drawLine(MaterialTheme.colorScheme.primary, Offset(left + 8.dp.toPx(), lineY), Offset(right - 8.dp.toPx(), lineY), 2.dp.toPx())
                        drawCircle(MaterialTheme.colorScheme.primary, 5.dp.toPx(), Offset(left + 8.dp.toPx(), lineY))
                        drawCircle(MaterialTheme.colorScheme.primary, 5.dp.toPx(), Offset(right - 8.dp.toPx(), lineY))
                    }
                    Text("A  ← measure the long edge →  B", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }

            RoomTapeGeometry.STANDARD_CALIBRATION_REFS.forEach { ref ->
                val isSelected = !useCustom && selectedRef.id == ref.id
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onReferenceIdChange(ref.id)
                            onCustomLengthInputChange("")
                            onTrialsChange(emptyList())
                            outcome = null
                        },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ref.label, style = MaterialTheme.typography.titleMedium)
                            Text(ref.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            text = if (ref.allowsCorrection) "Cautious correction" else "Check only",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (ref.allowsCorrection) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Custom length input
            OutlinedTextField(
                value = customInput,
                onValueChange = {
                    onCustomLengthInputChange(it)
                    onTrialsChange(emptyList())
                    outcome = null
                },
                label = { Text("Custom length (e.g. 1.5 m, 60 in, 4' 6\")") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("calibration_custom_input")
            )

            // Record current AR reading as a trial (never invents numbers!)
            val canRecordTrial = lastMeasuredDistanceM != null && activeTrueLengthM != null && lastMeasuredDistanceM > 0.0
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        val m = lastMeasuredDistanceM ?: return@Button
                        val tLen = activeTrueLengthM ?: return@Button
                        val updated = trials + m
                        onTrialsChange(updated)
                        val needed = if (tLen < RoomTapeGeometry.MIN_CORRECTION_LENGTH_M) 1 else 3
                        if (updated.size >= needed) {
                            outcome = RoomTapeGeometry.evaluateCalibration(activeLabel, tLen, updated)
                        }
                    },
                    enabled = canRecordTrial,
                    modifier = Modifier.weight(1f).testTag("calibration_record_trial")
                ) {
                    val readingStr = lastMeasuredDistanceM?.let {
                        UnitMath.formatLength(it, unitPrefs.lengthUnit, unitPrefs.inchFraction)
                    } ?: "No AR span"
                    Text("Use reading ($readingStr)")
                }
                if (trials.isNotEmpty()) {
                    OutlinedButton(onClick = { onTrialsChange(emptyList()); outcome = null }) {
                        Text("Reset")
                    }
                }
            }

            if (trials.isNotEmpty()) {
                Text(
                    text = "Trials (${trials.size}): " + trials.joinToString(" · ") {
                        UnitMath.formatLength(it, unitPrefs.lengthUnit, unitPrefs.inchFraction)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (lastMeasuredDistanceM == null) {
                Text(
                    text = "Measure the reference item first (Distance mode), then open Calibrate to check or correct.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            outcome?.let { res ->
                val isError = res is CalibrationOutcome.Rejected
                val bg = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer
                val fg = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer
                Surface(shape = RoundedCornerShape(12.dp), color = bg, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = when (res) {
                                is CalibrationOutcome.CheckOnly -> res.message
                                is CalibrationOutcome.CorrectionReady -> res.message
                                is CalibrationOutcome.Rejected -> res.message
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = fg
                        )
                        if (res is CalibrationOutcome.CorrectionReady) {
                            Button(
                                onClick = {
                                    onApplyCorrection(res.factor, activeLabel)
                                    onDismiss()
                                },
                                modifier = Modifier.fillMaxWidth().testTag("calibration_apply_button")
                            ) {
                                Text("Apply correction")
                            }
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (isSessionStartPrompt) {
                    TextButton(onClick = onSkipSession, modifier = Modifier.testTag("calibration_skip_button")) {
                        Text("Skip for now")
                    }
                } else {
                    TextButton(onClick = onDismiss) {
                        Text("Close")
                    }
                }
            }
        }
    }
}
