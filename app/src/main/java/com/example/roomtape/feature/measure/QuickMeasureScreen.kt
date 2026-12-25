package com.example.roomtape.feature.measure

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.GridOff
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.roomtape.ar.api.AnchorId
import com.example.roomtape.ar.api.CaptureResult
import com.example.roomtape.ar.api.HitSource
import com.example.roomtape.ar.api.TrackingStatus
import com.example.roomtape.core.design.ArDebugOverlay
import com.example.roomtape.core.design.CalibrationSheet
import com.example.roomtape.core.design.TrackingStatusPill
import com.example.roomtape.core.design.TrustBadge
import com.example.roomtape.core.geometry.RoomTapeGeometry
import com.example.roomtape.core.model.AccuracyTrialLog
import com.example.roomtape.core.model.AppSettings
import com.example.roomtape.core.model.ArInputMode
import com.example.roomtape.core.model.DimensionSource
import com.example.roomtape.core.model.MeasureMode
import com.example.roomtape.core.model.Quality
import com.example.roomtape.core.model.QuickSave
import com.example.roomtape.core.model.UnitPrefs
import com.example.roomtape.core.model.Vec2
import com.example.roomtape.core.model.Vec3
import com.example.roomtape.core.units.UnitMath
import com.example.ui.theme.RtCautionAmber
import com.example.ui.theme.RtErrorRedDark
import com.example.ui.theme.RtHudBorder
import com.example.ui.theme.RtHudSurface
import com.example.ui.theme.RtHudSurfaceStrong
import com.example.ui.theme.RtHudText
import com.example.ui.theme.RtHudTextMuted
import com.example.ui.theme.RtTealDark
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot

data class CapturedPoint(
    val anchorId: AnchorId,
    val worldPos: Vec3,
    val screenNormX: Float,
    val screenNormY: Float,
    val source: HitSource,
    val spreadM: Double,
    val quality: Quality
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickMeasureScreen(
    settings: AppSettings,
    isAccuracyLabMode: Boolean = false,
    accuracyTrials: List<AccuracyTrialLog> = emptyList(),
    onSaveQuickSave: (QuickSave) -> Unit,
    onCopyPhotoUri: suspend (Uri) -> String?,
    onLogAccuracyTrial: (AccuracyTrialLog) -> Unit,
    onShareTrialsCsv: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val (engine, availability) = rememberManagedArEngine()

    var units by remember(settings.defaultUnits) { mutableStateOf(settings.defaultUnits) }
    var inputMode by remember(settings.defaultArInputMode) { mutableStateOf(settings.defaultArInputMode) }
    var snapEnabled by remember(settings.snapEnabledDefault) { mutableStateOf(settings.snapEnabledDefault) }
    var mode by remember { mutableStateOf(MeasureMode.DISTANCE) }
    var shapeClosed by remember { mutableStateOf(false) }
    var showDebug by remember(settings.debugOverlayEnabled, isAccuracyLabMode) {
        mutableStateOf(settings.debugOverlayEnabled || isAccuracyLabMode)
    }

    // Skippable session-start calibration prompt
    var showCalibrationSheet by remember {
        mutableStateOf(settings.showCalibrationPromptEachSession && !isAccuracyLabMode)
    }
    var calibrationFactor by remember { mutableStateOf<Double?>(null) }
    var calibrationLabel by remember { mutableStateOf<String?>(null) }
    var calibrationTrials by remember { mutableStateOf(listOf<Double>()) }
    var calibrationReferenceId by remember { mutableStateOf("card") }
    var calibrationCustomLength by remember { mutableStateOf("") }

    var points by remember { mutableStateOf(listOf<CapturedPoint>()) }
    var showResultSheet by remember { mutableStateOf(false) }
    var activeLoupePos by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var draggingPointIndex by remember { mutableStateOf<Int?>(null) }

    // Stage 0 Accuracy Lab state
    var tapeTruthInput by remember { mutableStateOf("2.0 m") }
    var showTrialsDialog by remember { mutableStateOf(false) }

    val tracking by (engine?.tracking?.collectAsState() ?: remember { mutableStateOf(TrackingStatus.UNAVAILABLE) })
    val aim by (engine?.aim?.collectAsState() ?: remember { mutableStateOf(null) })
    val telemetry by (engine?.telemetry?.collectAsState() ?: remember { mutableStateOf(com.example.roomtape.ar.api.ArTelemetry()) })

    LaunchedEffect(engine) { engine?.setAimNormalized(0.5f, 0.5f) }

    fun hapticTick() {
        val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vib?.vibrate(VibrationEffect.createOneShot(18, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    val scaleFactor = calibrationFactor ?: 1.0

    // Compute live readings
    val breakdown = remember(points, aim, mode, scaleFactor) {
        if (points.isNotEmpty() && mode == MeasureMode.DISTANCE) {
            val b = if (points.size >= 2) points[1].worldPos else aim?.position
            if (b != null) {
                val raw = RoomTapeGeometry.distanceBreakdown(points[0].worldPos, b)
                raw.copy(
                    straightM = raw.straightM * scaleFactor,
                    horizontalM = raw.horizontalM * scaleFactor,
                    verticalM = raw.verticalM * scaleFactor
                )
            } else null
        } else null
    }

    val heightEstimateM = remember(points, aim, mode, scaleFactor) {
        if (mode == MeasureMode.HEIGHT && points.isNotEmpty()) {
            val curAim = aim ?: return@remember null
            val h = if (points.size >= 2) {
                abs(points[1].worldPos.y - points[0].worldPos.y)
            } else {
                RoomTapeGeometry.computeHeightFromRay(points[0].worldPos, curAim.cameraOrigin, curAim.aimDirection)
            }
            h?.let { abs(it) * scaleFactor }
        } else null
    }

    val pathTotalM = remember(points, mode, scaleFactor) {
        if (mode == MeasureMode.PATH && points.size >= 2) {
            var sum = 0.0
            for (i in 0 until points.size - 1) sum += RoomTapeGeometry.distance3D(points[i].worldPos, points[i + 1].worldPos)
            sum * scaleFactor
        } else 0.0
    }

    val areaMetrics = remember(points, shapeClosed, mode, scaleFactor) {
        // An area is a closed polygon. Don't show a final area/perimeter readout until
        // the user explicitly closes the shape; otherwise the preview's area and open
        // perimeter would describe different geometries.
        if (mode == MeasureMode.AREA && points.size >= 3 && shapeClosed) {
            val p3 = points.map { it.worldPos }
            val a = RoomTapeGeometry.polygonArea3D(p3) * scaleFactor * scaleFactor
            val perim = RoomTapeGeometry.polygonPerimeter3D(p3, closed = true) * scaleFactor
            a to perim
        } else null
    }

    val boxMetrics = remember(points, mode, scaleFactor) {
        if (mode == MeasureMode.BOX && points.size >= 2) {
            val p0 = points[0].worldPos
            val p1 = points[1].worldPos
            val len = hypot(p1.x - p0.x, p1.z - p0.z) * scaleFactor
            val width = if (points.size >= 3) hypot(points[2].worldPos.x - p1.x, points[2].worldPos.z - p1.z) * scaleFactor else len * 0.65
            val height = if (points.size >= 4) abs(points[3].worldPos.y - p0.y) * scaleFactor else (len * 0.5).coerceAtLeast(0.3)
            Triple(len, width, height)
        } else null
    }

    val primarySpanM = when (mode) {
        MeasureMode.DISTANCE -> breakdown?.straightM
        MeasureMode.PATH -> pathTotalM.takeIf { it > 0.0 }
        MeasureMode.HEIGHT -> heightEstimateM
        MeasureMode.BOX -> boxMetrics?.first
        MeasureMode.AREA -> areaMetrics?.second
    }

    val snapResult = remember(aim, points, snapEnabled) {
        if (!snapEnabled || aim == null || points.isEmpty()) null
        else {
            val existing2 = points.map { RoomTapeGeometry.toPlan2D(it.worldPos) }
            val cand = RoomTapeGeometry.toPlan2D(aim!!.position)
            val (_, reason) = RoomTapeGeometry.snapToExistingPointsOrRightAngle(cand, existing2)
            reason
        }
    }

    fun lockPoint(normX: Float, normY: Float) {
        val e = engine ?: return
        scope.launch {
            if (mode == MeasureMode.DISTANCE && points.size >= 2) {
                points.forEach { e.release(it.anchorId) }
                points = emptyList()
                shapeClosed = false
            }
            when (val res = e.capturePoint(normX, normY)) {
                is CaptureResult.Success -> {
                    hapticTick()
                    var finalPos = res.position
                    if (snapEnabled && points.isNotEmpty()) {
                        val existing2 = points.map { RoomTapeGeometry.toPlan2D(it.worldPos) }
                        val (snapped2, _) = RoomTapeGeometry.snapToExistingPointsOrRightAngle(RoomTapeGeometry.toPlan2D(res.position), existing2)
                        finalPos = Vec3(snapped2.x, res.position.y, snapped2.y)
                    }
                    points = points + CapturedPoint(
                        anchorId = res.anchor,
                        worldPos = finalPos,
                        screenNormX = normX,
                        screenNormY = normY,
                        source = res.source,
                        spreadM = res.spreadMetres,
                        quality = res.quality
                    )
                }
                is CaptureResult.Failure -> {
                    snackbar.showSnackbar(res.reason.message)
                }
            }
        }
    }

    val instructionText = when {
        !tracking.isUsable -> tracking.guidance
        mode == MeasureMode.DISTANCE && points.isEmpty() -> "Aim at start point A"
        mode == MeasureMode.DISTANCE && points.size == 1 -> "Aim at end point B"
        mode == MeasureMode.PATH -> "Mark points along the path (${points.size} placed)"
        mode == MeasureMode.AREA && !shapeClosed -> if (points.size < 3) "Mark at least 3 corners around the area" else "Keep adding corners or tap Close shape"
        mode == MeasureMode.HEIGHT && points.isEmpty() -> "Mark the base of the object or wall"
        mode == MeasureMode.HEIGHT -> "Tilt up to the top and lock (no ceiling needed)"
        mode == MeasureMode.BOX && points.size < 2 -> "Mark two base corners of the box"
        mode == MeasureMode.BOX && points.size == 2 -> "Mark the box depth corner"
        mode == MeasureMode.BOX && points.size == 3 -> "Tilt up to mark height"
        else -> "Tap result to save, copy, or attach a photo"
    }

    ArCameraHost(
        engine = engine,
        availability = availability,
        onBackToManual = onClose
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val wPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val hPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

            // Direct Tap + Magnifier + Drag gesture layer (only active in TAP_MAGNIFIER mode)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (inputMode == ArInputMode.TAP_MAGNIFIER) {
                            Modifier
                                .pointerInput(mode, shapeClosed, points.size) {
                                    detectTapGestures { offset ->
                                        val nx = (offset.x / wPx).coerceIn(0f, 1f)
                                        val ny = (offset.y / hPx).coerceIn(0f, 1f)
                                        engine?.setAimNormalized(nx, ny)
                                        lockPoint(nx, ny)
                                    }
                                }
                                .pointerInput(points) {
                                    detectDragGestures(
                                        onDragStart = { start ->
                                            activeLoupePos = start.x to start.y
                                            draggingPointIndex = points.indexOfFirst { pt ->
                                                hypot(pt.screenNormX * wPx - start.x, pt.screenNormY * hPx - start.y) < 60f
                                            }.takeIf { it >= 0 }
                                        },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            val nx = (change.position.x / wPx).coerceIn(0f, 1f)
                                            val ny = (change.position.y / hPx).coerceIn(0f, 1f)
                                            activeLoupePos = change.position.x to change.position.y
                                            engine?.setAimNormalized(nx, ny)
                                            val idx = draggingPointIndex
                                            if (idx != null && idx in points.indices) {
                                                val updated = points.toMutableList()
                                                updated[idx] = updated[idx].copy(screenNormX = nx, screenNormY = ny)
                                                points = updated
                                            }
                                        },
                                        onDragEnd = {
                                            val idx = draggingPointIndex
                                            val loupe = activeLoupePos
                                            activeLoupePos = null
                                            draggingPointIndex = null
                                            if (idx != null && loupe != null && engine != null) {
                                                val nx = (loupe.first / wPx).coerceIn(0f, 1f)
                                                val ny = (loupe.second / hPx).coerceIn(0f, 1f)
                                                scope.launch {
                                                    val res = engine.capturePoint(nx, ny)
                                                    if (res is CaptureResult.Success && idx in points.indices) {
                                                        val updated = points.toMutableList()
                                                        updated[idx] = updated[idx].copy(
                                                            anchorId = res.anchor,
                                                            worldPos = res.position,
                                                            screenNormX = nx,
                                                            screenNormY = ny,
                                                            source = res.source,
                                                            spreadM = res.spreadMetres,
                                                            quality = res.quality
                                                        )
                                                        points = updated
                                                        hapticTick()
                                                    }
                                                }
                                            }
                                        },
                                        onDragCancel = { activeLoupePos = null; draggingPointIndex = null }
                                    )
                                }
                        } else Modifier
                    )
            ) {
                // Draw locked points and lines
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val dash = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))
                    if (points.size >= 2) {
                        val path = Path()
                        points.forEachIndexed { idx, p ->
                            val sx = p.screenNormX * size.width
                            val sy = p.screenNormY * size.height
                            if (idx == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
                        }
                        if (shapeClosed && points.size >= 3) {
                            path.close()
                            drawPath(path, RtTealDark.copy(alpha = 0.2f))
                        }
                        drawPath(path, RtTealDark, style = Stroke(width = 3.dp.toPx(), pathEffect = dash))
                    }
                    // Live rubber-band line from last point to crosshair
                    if (inputMode == ArInputMode.CROSSHAIR && points.isNotEmpty() && !shapeClosed) {
                        val last = points.last()
                        drawLine(
                            color = Color.White.copy(alpha = 0.8f),
                            start = Offset(last.screenNormX * size.width, last.screenNormY * size.height),
                            end = Offset(size.width * 0.5f, size.height * 0.5f),
                            strokeWidth = 2.dp.toPx(),
                            pathEffect = dash
                        )
                    }
                    points.forEachIndexed { idx, p ->
                        val c = Offset(p.screenNormX * size.width, p.screenNormY * size.height)
                        drawCircle(Color.White, 9.dp.toPx(), c)
                        drawCircle(if (idx == 0) RtCautionAmber else RtTealDark, 6.dp.toPx(), c)
                    }
                }
            }

            // Magnifier loupe during press-and-drag in Tap mode
            activeLoupePos?.let { (fx, fy) ->
                val readout = primarySpanM?.let { UnitMath.formatLength(it, units.lengthUnit, units.inchFraction) } ?: "Aim"
                TapMagnifierLoupe(fingerX = fx, fingerY = fy, readout = readout)
            }

            // Centre crosshair (only in Crosshair mode)
            if (inputMode == ArInputMode.CROSSHAIR) {
                PrecisionCrosshair(
                    isSnapped = snapResult != null,
                    snapReason = snapResult,
                    isUsableTracking = tracking.isUsable,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            // Live dimension readout & trust indicator right below centre
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(top = 128.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val mainReadout = when {
                    mode == MeasureMode.AREA && areaMetrics != null ->
                        "~${UnitMath.formatArea(areaMetrics.first, units.areaUnit)}"
                    mode == MeasureMode.BOX && boxMetrics != null -> {
                        val (l, w, h) = boxMetrics
                        "~${UnitMath.formatVolume(l * w * h, units.volumeUnit)}"
                    }
                    primarySpanM != null ->
                        "~${UnitMath.formatLength(primarySpanM, units.lengthUnit, units.inchFraction)}"
                    else -> null
                }
                if (mainReadout != null) {
                    Surface(
                        onClick = { showResultSheet = true },
                        shape = RoundedCornerShape(16.dp),
                        color = RtHudSurfaceStrong,
                        border = BorderStroke(1.5.dp, RtTealDark),
                        modifier = Modifier.testTag("measure_live_readout")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = mainReadout,
                                style = MaterialTheme.typography.headlineMedium,
                                color = RtHudText,
                                fontWeight = FontWeight.Bold
                            )
                            if (mode == MeasureMode.DISTANCE && breakdown != null) {
                                Text(
                                    text = "H ${UnitMath.formatLength(breakdown.horizontalM, units.lengthUnit, units.inchFraction)}  ·  V ${UnitMath.formatLength(breakdown.verticalM, units.lengthUnit, units.inchFraction)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RtHudTextMuted
                                )
                            } else if (mode == MeasureMode.AREA && areaMetrics != null) {
                                Text(
                                    text = "Perim ${UnitMath.formatLength(areaMetrics.second, units.lengthUnit, units.inchFraction)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RtHudTextMuted
                                )
                            } else if (mode == MeasureMode.BOX && boxMetrics != null) {
                                val (l, w, h) = boxMetrics
                                Text(
                                    text = "${UnitMath.formatLength(l, units.lengthUnit, units.inchFraction)} × ${UnitMath.formatLength(w, units.lengthUnit, units.inchFraction)} × ${UnitMath.formatLength(h, units.lengthUnit, units.inchFraction)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RtHudTextMuted
                                )
                            }
                            TrustBadge(
                                source = DimensionSource.AR_ESTIMATED,
                                quality = points.lastOrNull()?.quality ?: aim?.quality ?: Quality.FAIR,
                                onDarkHud = true
                            )
                        }
                    }
                }
                TrackingStatusPill(status = tracking)
            }

            // Top bar
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(shape = CircleShape, color = RtHudSurface, border = BorderStroke(1.dp, RtHudBorder)) {
                        IconButton(onClick = onClose, modifier = Modifier.testTag("measure_close_button")) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = RtHudText)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        // Unit cycle pill
                        Surface(
                            onClick = { units = units.copy(lengthUnit = units.lengthUnit.next()) },
                            shape = RoundedCornerShape(16.dp),
                            color = RtHudSurface,
                            border = BorderStroke(1.dp, RtHudBorder),
                            modifier = Modifier.testTag("measure_unit_toggle")
                        ) {
                            Text(
                                text = units.lengthUnit.shortLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = RtHudText,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                        // Snap on/off toggle
                        Surface(
                            onClick = { snapEnabled = !snapEnabled },
                            shape = CircleShape,
                            color = if (snapEnabled) RtTealDark.copy(alpha = 0.25f) else RtHudSurface,
                            border = BorderStroke(1.dp, if (snapEnabled) RtTealDark else RtHudBorder),
                            modifier = Modifier.testTag("measure_snap_toggle")
                        ) {
                            IconButton(onClick = { snapEnabled = !snapEnabled }) {
                                Icon(
                                    imageVector = if (snapEnabled) Icons.Default.GridOn else Icons.Default.GridOff,
                                    contentDescription = if (snapEnabled) "Snap on" else "Snap off",
                                    tint = if (snapEnabled) RtTealDark else RtHudTextMuted
                                )
                            }
                        }
                        // Input mode toggle: Crosshair <-> Tap + Magnifier
                        Surface(
                            shape = CircleShape,
                            color = RtHudSurface,
                            border = BorderStroke(1.dp, RtHudBorder),
                            modifier = Modifier.testTag("measure_input_mode_toggle")
                        ) {
                            IconButton(
                                onClick = {
                                    inputMode = if (inputMode == ArInputMode.CROSSHAIR) ArInputMode.TAP_MAGNIFIER else ArInputMode.CROSSHAIR
                                }
                            ) {
                                Icon(
                                    imageVector = if (inputMode == ArInputMode.CROSSHAIR) Icons.Default.MyLocation else Icons.Default.TouchApp,
                                    contentDescription = "Switch input mode",
                                    tint = RtTealDark
                                )
                            }
                        }
                        // Calibrate ruler button
                        Surface(
                            shape = CircleShape,
                            color = if (calibrationFactor != null) RtTealDark.copy(alpha = 0.25f) else RtHudSurface,
                            border = BorderStroke(1.dp, if (calibrationFactor != null) RtTealDark else RtHudBorder),
                            modifier = Modifier.testTag("measure_calibrate_button")
                        ) {
                            IconButton(onClick = { showCalibrationSheet = true }) {
                                Icon(
                                    Icons.Default.Straighten,
                                    contentDescription = "Calibrate",
                                    tint = if (calibrationFactor != null) RtTealDark else RtHudText
                                )
                            }
                        }
                    }
                }

                // Single plain-language instruction pill
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = RtHudSurface,
                    border = BorderStroke(1.dp, if (!tracking.isUsable) RtErrorRedDark else RtHudBorder),
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text(
                        text = instructionText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (!tracking.isUsable) RtErrorRedDark else RtHudText,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }

                if (calibrationLabel != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = RtTealDark.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, RtTealDark),
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text(
                            text = "Calibrated · $calibrationLabel (${"%.3f".format(scaleFactor)}×)",
                            style = MaterialTheme.typography.labelSmall,
                            color = RtTealDark,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }

                if (showDebug) {
                    ArDebugOverlay(telemetry = telemetry)
                }
            }

            // Bottom third one-handed controls
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Stage 0 Accuracy Lab strip (log AR vs Tape Measure at 0.5m, 2m, 5m)
                if (isAccuracyLabMode) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = RtHudSurfaceStrong,
                        border = BorderStroke(1.dp, RtTealDark),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = tapeTruthInput,
                                onValueChange = { tapeTruthInput = it },
                                label = { Text("Tape truth", color = RtHudTextMuted) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    val truth = UnitMath.parseLengthToMetres(tapeTruthInput, units.lengthUnit)
                                    val arVal = primarySpanM
                                    if (truth == null || arVal == null) {
                                        scope.launch { snackbar.showSnackbar("Enter tape length and measure A→B first.") }
                                        return@Button
                                    }
                                    val errPct = ((arVal - truth) / truth) * 100.0
                                    onLogAccuracyTrial(
                                        AccuracyTrialLog(
                                            tapeTruthM = truth,
                                            arMeasuredM = arVal,
                                            errorPercent = errPct,
                                            hitSource = points.lastOrNull()?.source?.name ?: "NONE",
                                            inputMode = inputMode,
                                            spreadM = points.lastOrNull()?.spreadM ?: 0.0,
                                            calibrated = calibrationFactor != null
                                        )
                                    )
                                    scope.launch { snackbar.showSnackbar("Logged: ${"%.2f".format(errPct)}% error") }
                                },
                                modifier = Modifier.testTag("stage0_log_trial_button")
                            ) {
                                Text("Log")
                            }
                            IconButton(onClick = { showTrialsDialog = true }) {
                                Icon(Icons.Default.BugReport, contentDescription = "View trials", tint = RtTealDark)
                            }
                        }
                    }
                }

                // Undo / Large + Lock Button / Close Shape or Done
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(shape = CircleShape, color = RtHudSurface, border = BorderStroke(1.dp, RtHudBorder)) {
                        IconButton(
                            onClick = {
                                if (points.isNotEmpty()) {
                                    engine?.release(points.last().anchorId)
                                    points = points.dropLast(1)
                                    shapeClosed = false
                                }
                            },
                            enabled = points.isNotEmpty(),
                            modifier = Modifier.size(54.dp).testTag("measure_undo_button")
                        ) {
                            Icon(Icons.Default.Undo, contentDescription = "Undo", tint = RtHudText)
                        }
                    }

                    // Large primary + lock button (centre crosshair lock or tap-mode quick confirm)
                    Surface(
                        onClick = {
                            if (inputMode == ArInputMode.CROSSHAIR) {
                                lockPoint(0.5f, 0.5f)
                            } else if (primarySpanM != null) {
                                showResultSheet = true
                            }
                        },
                        shape = CircleShape,
                        color = RtTealDark,
                        modifier = Modifier.size(74.dp).testTag("measure_lock_plus_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (inputMode == ArInputMode.CROSSHAIR) Icons.Default.Add else Icons.Default.Check,
                                contentDescription = if (inputMode == ArInputMode.CROSSHAIR) "Lock point" else "Done",
                                tint = Color(0xFF042F2E),
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }

                    // Explicit Close Shape (Area) or Done / Save
                    Surface(
                        onClick = {
                            if (mode == MeasureMode.AREA && points.size >= 3 && !shapeClosed) {
                                shapeClosed = true
                            } else if (primarySpanM != null || areaMetrics != null || boxMetrics != null) {
                                showResultSheet = true
                            }
                        },
                        shape = RoundedCornerShape(24.dp),
                        color = RtHudSurfaceStrong,
                        border = BorderStroke(1.dp, RtHudBorder),
                        modifier = Modifier.height(54.dp).testTag("measure_done_or_close_button")
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = if (mode == MeasureMode.AREA && points.size >= 3 && !shapeClosed) "Close shape" else "Done",
                                style = MaterialTheme.typography.labelLarge,
                                color = RtHudText
                            )
                        }
                    }
                }

                // Mode strip (Quick Measure only)
                if (!isAccuracyLabMode) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = RtHudSurface,
                        border = BorderStroke(1.dp, RtHudBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            MeasureMode.entries.forEach { m ->
                                val selected = mode == m
                                Surface(
                                    onClick = {
                                        mode = m
                                        points.forEach { engine?.release(it.anchorId) }
                                        points = emptyList()
                                        shapeClosed = false
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (selected) RtTealDark else Color.Transparent,
                                    modifier = Modifier.testTag("mode_chip_${m.name}")
                                ) {
                                    Text(
                                        text = m.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) Color(0xFF042F2E) else RtHudText,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            SnackbarHost(hostState = snackbar, modifier = Modifier.align(Alignment.TopCenter).padding(top = 132.dp))
        }
    }

    // Skippable everyday-item calibration sheet
    if (showCalibrationSheet) {
        CalibrationSheet(
            unitPrefs = units,
            lastMeasuredDistanceM = primarySpanM,
            isSessionStartPrompt = points.isEmpty(),
            onApplyCorrection = { factor, label ->
                calibrationFactor = factor
                calibrationLabel = label
                calibrationTrials = emptyList()
            },
            onDismiss = { showCalibrationSheet = false },
            onSkipSession = { showCalibrationSheet = false },
            recordedTrials = calibrationTrials,
            onTrialsChange = { calibrationTrials = it },
            selectedReferenceId = calibrationReferenceId,
            onReferenceIdChange = { calibrationReferenceId = it },
            customLengthInput = calibrationCustomLength,
            onCustomLengthInputChange = { calibrationCustomLength = it }
        )
    }

    // Result detail bottom sheet (rename, photo via PickVisualMedia, copy, save)
    if (showResultSheet) {
        ResultDetailSheet(
            mode = mode,
            units = units,
            primaryM = primarySpanM ?: 0.0,
            areaSqM = areaMetrics?.first,
            volumeCuM = boxMetrics?.let { it.first * it.second * it.third },
            quality = points.lastOrNull()?.quality ?: Quality.FAIR,
            onCopyPhotoUri = onCopyPhotoUri,
            onSave = { label, photoPath ->
                onSaveQuickSave(
                    QuickSave(
                        label = label.ifBlank { "${mode.label} reading" },
                        mode = mode,
                        primaryMetres = primarySpanM ?: 0.0,
                        areaSqM = areaMetrics?.first,
                        volumeCuM = boxMetrics?.let { it.first * it.second * it.third },
                        quality = points.lastOrNull()?.quality ?: Quality.FAIR,
                        source = DimensionSource.AR_ESTIMATED,
                        photoPath = photoPath
                    )
                )
                showResultSheet = false
                scope.launch { snackbar.showSnackbar("Saved to Quick saves") }
            },
            onDismiss = { showResultSheet = false }
        )
    }

    // Stage 0 Accuracy Trials dialog
    if (showTrialsDialog) {
        AlertDialog(
            onDismissRequest = { showTrialsDialog = false },
            title = { Text("Stage 0 Accuracy Log (${accuracyTrials.size})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (accuracyTrials.isEmpty()) {
                        Text("No trials yet. Measure a known tape length at 0.5 m, 2 m, or 5 m and tap Log.")
                    } else {
                        accuracyTrials.take(8).forEach { t ->
                            Text(
                                text = "Tape ${"%.2f".format(t.tapeTruthM)}m · AR ${"%.2f".format(t.arMeasuredM)}m · ${"%.2f".format(t.errorPercent)}% (${t.hitSource}, ${t.inputMode.name})",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showTrialsDialog = false; onShareTrialsCsv() }, enabled = accuracyTrials.isNotEmpty()) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share CSV")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTrialsDialog = false }) { Text("Close") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ResultDetailSheet(
    mode: MeasureMode,
    units: UnitPrefs,
    primaryM: Double,
    areaSqM: Double?,
    volumeCuM: Double?,
    quality: Quality,
    onCopyPhotoUri: suspend (Uri) -> String?,
    onSave: (label: String, photoPath: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var label by remember { mutableStateOf(mode.label) }
    var attachedPhotoPath by remember { mutableStateOf<String?>(null) }

    // Zero-permission Android Photo Picker
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch { attachedPhotoPath = onCopyPhotoUri(uri) }
        }
    }

    val displayText = when {
        areaSqM != null -> UnitMath.formatAreaDual(areaSqM, units)
        volumeCuM != null -> UnitMath.formatVolume(volumeCuM, units.volumeUnit)
        else -> UnitMath.formatLengthDual(primaryM, units)
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(displayText, style = MaterialTheme.typography.headlineMedium)
            TrustBadge(source = DimensionSource.AR_ESTIMATED, quality = quality)
            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text("Label (e.g. Sofa width, Entryway)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cb.setPrimaryClip(ClipData.newPlainText("RoomTape", displayText))
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copy")
                }
                OutlinedButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (attachedPhotoPath != null) "Photo added" else "Attach photo")
                }
            }
            Button(
                onClick = { onSave(label, attachedPhotoPath) },
                modifier = Modifier.fillMaxWidth().testTag("result_save_button")
            ) {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save to Quick saves")
            }
        }
    }
}
