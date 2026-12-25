package com.example.roomtape.feature.capture

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoorFront
import androidx.compose.material.icons.filled.GridOff
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.WarningAmber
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.roomtape.ar.api.CaptureResult
import com.example.roomtape.ar.api.TrackingStatus
import com.example.roomtape.core.design.ArDebugOverlay
import com.example.roomtape.core.design.CalibrationSheet
import com.example.roomtape.core.design.RoomPlanThumbnail
import com.example.roomtape.core.design.TrackingStatusPill
import com.example.roomtape.core.geometry.RoomTapeGeometry
import com.example.roomtape.core.model.AppSettings
import com.example.roomtape.core.model.ArInputMode
import com.example.roomtape.core.model.OpeningType
import com.example.roomtape.core.model.Room
import com.example.roomtape.core.model.UnitPrefs
import com.example.roomtape.core.model.Vec2
import com.example.roomtape.core.units.UnitMath
import com.example.roomtape.feature.measure.ArCameraHost
import com.example.roomtape.feature.measure.PrecisionCrosshair
import com.example.roomtape.feature.measure.rememberManagedArEngine
import com.example.ui.theme.RtErrorRedDark
import com.example.ui.theme.RtHudBorder
import com.example.ui.theme.RtHudSurface
import com.example.ui.theme.RtHudSurfaceStrong
import com.example.ui.theme.RtHudText
import com.example.ui.theme.RtHudTextMuted
import com.example.ui.theme.RtTealDark
import kotlinx.coroutines.launch
import kotlin.math.min

/**
 * Guided room capture wizard driven by CaptureReducer.
 * Supports:
 * - Corner mode + Wall mode (for hidden corners behind furniture)
 * - Snap on/off + explicit Close shape
 * - Crosshair (default) & Tap mode switch
 * - Ceiling height via vertical ray math or typed/default
 * - Doors, open passages, and windows
 * - Review (Square up, adjustable wall thickness, warnings)
 * - Seamless "Continue through this doorway" keeping the active AR session alive!
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RoomCaptureScreen(
    settings: AppSettings,
    defaultCeilingM: Double,
    defaultWallThicknessM: Double,
    units: UnitPrefs,
    onSaveRoom: (room: Room, linkedFromRoomId: String?, linkedFromOpeningId: String?) -> Unit,
    onClose: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val (engine, availability) = rememberManagedArEngine()

    var state by remember {
        mutableStateOf(
            CaptureState(
                roomName = "Living Room",
                defaultCeilingM = defaultCeilingM,
                wallThicknessM = defaultWallThicknessM
            )
        )
    }
    var inputMode by remember(settings.defaultArInputMode) { mutableStateOf(settings.defaultArInputMode) }
    var snapEnabled by remember(settings.snapEnabledDefault) { mutableStateOf(settings.snapEnabledDefault) }
    var showCalSheet by remember { mutableStateOf(false) }
    var calibrationTrials by remember { mutableStateOf(listOf<Double>()) }
    var calibrationReferenceId by remember { mutableStateOf("card") }
    var calibrationCustomLength by remember { mutableStateOf("") }
    var ceilingInput by remember { mutableStateOf(UnitMath.formatLength(defaultCeilingM, units.lengthUnit, units.inchFraction)) }
    var showContinueDoorPicker by remember { mutableStateOf(false) }

    val tracking by (engine?.tracking?.collectAsState() ?: remember { mutableStateOf(TrackingStatus.UNAVAILABLE) })
    val aim by (engine?.aim?.collectAsState() ?: remember { mutableStateOf(null) })
    val telemetry by (engine?.telemetry?.collectAsState() ?: remember { mutableStateOf(com.example.roomtape.ar.api.ArTelemetry()) })

    // React automatically to tracking loss & floor found
    LaunchedEffect(tracking) {
        if (!tracking.isUsable && state.step !is CaptureStep.FindingFloor && state.step !is CaptureStep.Saved && state.step !is CaptureStep.Review) {
            state = CaptureReducer.reduce(state, CaptureAction.OnTrackingLost)
        } else if (tracking.isUsable) {
            if (state.step is CaptureStep.TrackingLost) {
                state = CaptureReducer.reduce(state, CaptureAction.OnTrackingRecovered)
            }
            if (state.step is CaptureStep.FindingFloor && tracking == TrackingStatus.GOOD) {
                state = CaptureReducer.reduce(state, CaptureAction.FloorFound)
            }
        }
    }

    val snapReason = remember(aim, state.cornerPoints2D, snapEnabled) {
        if (!snapEnabled || aim == null || state.cornerPoints2D.isEmpty()) null
        else RoomTapeGeometry.snapToExistingPointsOrRightAngle(RoomTapeGeometry.toPlan2D(aim!!.position), state.cornerPoints2D).second
    }

    fun lockCapturePoint(normX: Float, normY: Float) {
        val e = engine ?: return
        scope.launch {
            if (state.step is CaptureStep.FindingFloor && tracking.isUsable) {
                state = CaptureReducer.reduce(state, CaptureAction.FloorFound)
                return@launch
            }
            when (val res = e.capturePoint(normX, normY)) {
                is CaptureResult.Success -> {
                    val raw2 = RoomTapeGeometry.toPlan2D(res.position)
                    val snapped = if (snapEnabled && state.cornerPoints2D.isNotEmpty()) {
                        RoomTapeGeometry.snapToExistingPointsOrRightAngle(raw2, state.cornerPoints2D).first
                    } else raw2

                    state = when (state.step) {
                        CaptureStep.Corners -> {
                            if (state.cornerMode == CornerCaptureMode.CORNERS) {
                                CaptureReducer.reduce(state, CaptureAction.AddCorner(res.position, snapped))
                            } else {
                                CaptureReducer.reduce(state, CaptureAction.AddWallPoint(snapped))
                            }
                        }
                        CaptureStep.CeilingHeight -> {
                            val base = state.cornerPoints3D.firstOrNull() ?: res.position
                            val curAim = aim
                            val h = if (curAim != null) {
                                RoomTapeGeometry.computeHeightFromRay(base, curAim.cameraOrigin, curAim.aimDirection)
                            } else kotlin.math.abs(res.position.y - base.y)
                            CaptureReducer.reduce(state, CaptureAction.SetCeilingHeight((h ?: defaultCeilingM).coerceIn(1.8, 6.0)))
                        }
                        else -> state
                    }
                }
                is CaptureResult.Failure -> snackbar.showSnackbar(res.reason.message)
            }
        }
    }

    val instruction = when (val st = state.step) {
        CaptureStep.FindingFloor -> "Move your phone slowly over the floor"
        CaptureStep.Corners -> if (state.cornerMode == CornerCaptureMode.CORNERS)
            "Mark corners in order (${state.cornerPoints2D.size} placed)"
        else if (state.pendingWallStart == null) "Wall mode: mark 1st point along a visible wall" else "Wall mode: mark 2nd point along the same wall"
        CaptureStep.CeilingHeight -> "Aim where a wall meets the ceiling, or use default"
        CaptureStep.Openings -> "Select a wall and add doors, open passages, or windows"
        CaptureStep.Review -> "Review outline, square up corners, or fix wall thickness"
        is CaptureStep.Saved -> "${st.room.name} saved! Continue through a doorway or finish."
        is CaptureStep.TrackingLost -> "Tracking lost — aim back at an area already scanned"
    }

    ArCameraHost(engine = engine, availability = availability, onBackToManual = onClose) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (inputMode == ArInputMode.TAP_MAGNIFIER && (state.step == CaptureStep.Corners || state.step == CaptureStep.CeilingHeight)) {
                        Modifier.pointerInput(state.step) {
                            detectTapGestures { off ->
                                lockCapturePoint((off.x / size.width).coerceIn(0f, 1f), (off.y / size.height).coerceIn(0f, 1f))
                            }
                        }
                    } else Modifier
                )
        ) {
            if (inputMode == ArInputMode.CROSSHAIR && (state.step is CaptureStep.Corners || state.step is CaptureStep.CeilingHeight || state.step is CaptureStep.FindingFloor)) {
                PrecisionCrosshair(
                    isSnapped = snapReason != null,
                    snapReason = snapReason,
                    isUsableTracking = tracking.isUsable,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            // Top bar + Minimap
            Column(
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(shape = CircleShape, color = RtHudSurface, border = BorderStroke(1.dp, RtHudBorder)) {
                        IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Close", tint = RtHudText) }
                    }
                    Text(state.roomName, style = MaterialTheme.typography.titleLarge, color = RtHudText)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(shape = CircleShape, color = if (snapEnabled) RtTealDark.copy(alpha = 0.25f) else RtHudSurface, border = BorderStroke(1.dp, if (snapEnabled) RtTealDark else RtHudBorder)) {
                            IconButton(onClick = { snapEnabled = !snapEnabled }) {
                                Icon(if (snapEnabled) Icons.Default.GridOn else Icons.Default.GridOff, contentDescription = "Snap", tint = if (snapEnabled) RtTealDark else RtHudTextMuted)
                            }
                        }
                        Surface(shape = CircleShape, color = RtHudSurface, border = BorderStroke(1.dp, RtHudBorder)) {
                            IconButton(onClick = {
                                inputMode = if (inputMode == ArInputMode.CROSSHAIR) ArInputMode.TAP_MAGNIFIER else ArInputMode.CROSSHAIR
                            }) {
                                Icon(if (inputMode == ArInputMode.CROSSHAIR) Icons.Default.MyLocation else Icons.Default.TouchApp, contentDescription = "Input mode", tint = RtTealDark)
                            }
                        }
                        Surface(shape = CircleShape, color = RtHudSurface, border = BorderStroke(1.dp, RtHudBorder)) {
                            IconButton(onClick = { showCalSheet = true }) {
                                Icon(Icons.Default.Straighten, contentDescription = "Calibrate", tint = RtHudText)
                            }
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(shape = RoundedCornerShape(14.dp), color = RtHudSurface, border = BorderStroke(1.dp, if (state.step is CaptureStep.TrackingLost) RtErrorRedDark else RtHudBorder)) {
                            Text(
                                text = instruction,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (state.step is CaptureStep.TrackingLost) RtErrorRedDark else RtHudText,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                        TrackingStatusPill(status = tracking)
                        if (settings.debugOverlayEnabled) {
                            ArDebugOverlay(telemetry = telemetry)
                        }
                    }
                    // Live Top-Right Minimap
                    if (state.cornerPoints2D.isNotEmpty() || state.roomDraft != null) {
                        CaptureMinimap(
                            points = state.roomDraft?.vertices?.map { Vec2(it.x, it.y) } ?: state.cornerPoints2D,
                            closed = state.roomDraft != null,
                            modifier = Modifier.padding(start = 8.dp).size(104.dp)
                        )
                    }
                }
            }

            // Bottom step controls
            when (val st = state.step) {
                CaptureStep.FindingFloor, CaptureStep.Corners, is CaptureStep.TrackingLost -> {
                    Column(
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (state.step == CaptureStep.Corners) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CornerCaptureMode.entries.forEach { cm ->
                                    FilterChip(
                                        selected = state.cornerMode == cm,
                                        onClick = { state = CaptureReducer.reduce(state, CaptureAction.SetCornerMode(cm)) },
                                        label = { Text(cm.label) }
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(shape = CircleShape, color = RtHudSurface, border = BorderStroke(1.dp, RtHudBorder)) {
                                IconButton(
                                    onClick = { state = CaptureReducer.reduce(state, CaptureAction.UndoPoint) },
                                    modifier = Modifier.size(54.dp)
                                ) { Icon(Icons.Default.Undo, contentDescription = "Undo", tint = RtHudText) }
                            }
                            Surface(
                                onClick = { lockCapturePoint(0.5f, 0.5f) },
                                shape = CircleShape,
                                color = if (tracking.isUsable) RtTealDark else RtHudBorder,
                                modifier = Modifier.size(74.dp).testTag("capture_lock_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Add, contentDescription = "Mark corner", tint = Color(0xFF042F2E), modifier = Modifier.size(34.dp))
                                }
                            }
                            Surface(
                                onClick = { state = CaptureReducer.reduce(state, CaptureAction.CloseShape) },
                                enabled = state.cornerPoints2D.size >= 3,
                                shape = RoundedCornerShape(24.dp),
                                color = if (state.cornerPoints2D.size >= 3) RtHudSurfaceStrong else RtHudSurface,
                                border = BorderStroke(1.dp, if (state.cornerPoints2D.size >= 3) RtTealDark else RtHudBorder),
                                modifier = Modifier.height(54.dp).testTag("capture_close_shape_button")
                            ) {
                                Box(modifier = Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                                    Text("Close shape", color = RtHudText, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }

                CaptureStep.CeilingHeight -> {
                    Surface(
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding(),
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Ceiling height", style = MaterialTheme.typography.titleLarge)
                            OutlinedTextField(
                                value = ceilingInput,
                                onValueChange = { ceilingInput = it },
                                label = { Text("Type height or tap + while aiming at ceiling") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = { state = CaptureReducer.reduce(state, CaptureAction.UseDefaultCeiling) },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Use default") }
                                Button(
                                    onClick = {
                                        val m = UnitMath.parseLengthToMetres(ceilingInput, units.lengthUnit) ?: defaultCeilingM
                                        state = CaptureReducer.reduce(state, CaptureAction.SetCeilingHeight(m))
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Next: Openings") }
                            }
                        }
                    }
                }

                CaptureStep.Openings -> {
                    val draft = state.roomDraft
                    Surface(
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding(),
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Doors, open passages & windows", style = MaterialTheme.typography.titleLarge)
                            if (draft != null) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    draft.walls.forEachIndexed { idx, w ->
                                        FilterChip(
                                            selected = state.selectedWallId == w.id,
                                            onClick = { state = CaptureReducer.reduce(state, CaptureAction.SelectWallForOpening(w.id)) },
                                            label = { Text("W${idx + 1} (${UnitMath.formatDimension(w.length, units)})") }
                                        )
                                    }
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(OpeningType.SINGLE_DOOR, OpeningType.OPEN_PASSAGE, OpeningType.CASED_OPENING, OpeningType.FIXED_WINDOW).forEach { t ->
                                        OutlinedButton(onClick = {
                                            val selWall = draft.walls.firstOrNull { it.id == state.selectedWallId }
                                            val off = ((selWall?.length?.metres ?: 2.0) - t.defaultWidthM).coerceAtLeast(0.0) * 0.5
                                            state = CaptureReducer.reduce(state, CaptureAction.AddOpeningOnSelectedWall(t, off))
                                        }) { Text("+ ${t.label}") }
                                    }
                                }
                            }
                            Button(
                                onClick = { state = CaptureReducer.reduce(state, CaptureAction.FinishOpenings) },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Review room") }
                        }
                    }
                }

                CaptureStep.Review -> {
                    val draft = state.roomDraft
                    Surface(
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding(),
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Review room", style = MaterialTheme.typography.titleLarge)
                            if (state.warnings.isNotEmpty()) {
                                Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        state.warnings.forEach { w ->
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Icon(Icons.Default.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                                Text(w, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                }
                            }
                            if (draft != null) {
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    RoomPlanThumbnail(polygons = listOf(draft.vertices.map { Vec2(it.x, it.y) }), modifier = Modifier.size(92.dp))
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        val area = RoomTapeGeometry.polygonArea(draft.vertices.map { Vec2(it.x, it.y) })
                                        Text(UnitMath.formatAreaDual(area, units), style = MaterialTheme.typography.titleMedium)
                                        OutlinedTextField(
                                            value = state.roomName,
                                            onValueChange = { state = CaptureReducer.reduce(state, CaptureAction.SetRoomName(it)) },
                                            label = { Text("Room name") },
                                            singleLine = true
                                        )
                                    }
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { state = CaptureReducer.reduce(state, CaptureAction.SquareUpDraft) }) {
                                        Text("Square up corners")
                                    }
                                    OutlinedButton(onClick = { state = CaptureReducer.reduce(state, CaptureAction.SetWallThickness(0.1143)) }) {
                                        Text("Wall 4.5\"")
                                    }
                                    OutlinedButton(onClick = { state = CaptureReducer.reduce(state, CaptureAction.SetWallThickness(0.1524)) }) {
                                        Text("Wall 6\"")
                                    }
                                    if (draft.isSquared || draft.calibrationFactor != null) {
                                        OutlinedButton(onClick = { state = CaptureReducer.reduce(state, CaptureAction.RevertDraftToRaw) }) {
                                            Text("Revert to raw")
                                        }
                                    }
                                }
                            }
                            Button(
                                onClick = {
                                    state = CaptureReducer.reduce(state, CaptureAction.ConfirmSave)
                                    val savedRoom = (state.step as? CaptureStep.Saved)?.room
                                    if (savedRoom != null) {
                                        onSaveRoom(savedRoom, state.sourceRoomIdForDoorway, state.sourceOpeningIdForDoorway)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().testTag("capture_save_room_button")
                            ) { Text("Save room") }
                        }
                    }
                }

                is CaptureStep.Saved -> {
                    val doorways = st.room.walls.flatMap { w -> w.openings.filter { !it.type.isWindow }.map { w.id to it } }
                    Surface(
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding(),
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("${st.room.name} saved", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "Continue scanning right through a doorway without restarting AR, or return to the 2D editor.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (doorways.isNotEmpty()) {
                                Button(
                                    onClick = { showContinueDoorPicker = true },
                                    modifier = Modifier.fillMaxWidth().testTag("capture_continue_doorway_button")
                                ) {
                                    Icon(Icons.Default.DoorFront, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Continue through this doorway")
                                }
                            }
                            OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) {
                                Text("Finish to Plan Editor")
                            }
                        }
                    }
                }
            }

            SnackbarHost(hostState = snackbar, modifier = Modifier.align(Alignment.TopCenter).padding(top = 128.dp))
        }
    }

    if (showCalSheet) {
        CalibrationSheet(
            unitPrefs = units,
            lastMeasuredDistanceM = state.roomDraft?.walls?.maxOfOrNull { it.length.metres },
            onApplyCorrection = { f, lbl ->
                state = CaptureReducer.reduce(state, CaptureAction.ApplyDraftCalibration(f, lbl))
                calibrationTrials = emptyList()
            },
            onDismiss = { showCalSheet = false },
            onSkipSession = { showCalSheet = false },
            recordedTrials = calibrationTrials,
            onTrialsChange = { calibrationTrials = it },
            selectedReferenceId = calibrationReferenceId,
            onReferenceIdChange = { calibrationReferenceId = it },
            customLengthInput = calibrationCustomLength,
            onCustomLengthInputChange = { calibrationCustomLength = it }
        )
    }

    if (showContinueDoorPicker) {
        val savedRoom = (state.step as? CaptureStep.Saved)?.room
        val doorways = savedRoom?.walls?.flatMap { w -> w.openings.filter { !it.type.isWindow }.map { w.id to it } }.orEmpty()
        ModalBottomSheet(onDismissRequest = { showContinueDoorPicker = false }) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Which doorway leads to the next room?", style = MaterialTheme.typography.titleLarge)
                doorways.forEachIndexed { idx, (wallId, op) ->
                    Surface(
                        modifier = Modifier.fillMaxWidth().clickable {
                            showContinueDoorPicker = false
                            state = CaptureReducer.reduce(
                                state,
                                CaptureAction.ContinueThroughDoorway(
                                    nextRoomName = "Room ${idx + 2}",
                                    doorwayWallId = wallId,
                                    doorwayOpeningId = op.id,
                                    seedPoint3D = aim?.position
                                )
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Default.DoorFront, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("${op.type.label} (${UnitMath.formatLength(op.widthM, units.lengthUnit, units.inchFraction)})", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CaptureMinimap(
    points: List<Vec2>,
    closed: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = RtHudSurfaceStrong,
        border = BorderStroke(1.dp, RtHudBorder)
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
            if (points.isEmpty()) return@Canvas
            val minX = points.minOf { it.x }
            val maxX = points.maxOf { it.x }
            val minY = points.minOf { it.y }
            val maxY = points.maxOf { it.y }
            val spanX = (maxX - minX).coerceAtLeast(0.5)
            val spanY = (maxY - minY).coerceAtLeast(0.5)
            val scale = min(size.width / spanX, size.height / spanY).toFloat()
            val ox = (size.width - (spanX * scale).toFloat()) * 0.5f - (minX * scale).toFloat()
            val oy = (size.height - (spanY * scale).toFloat()) * 0.5f - (minY * scale).toFloat()

            val path = Path()
            points.forEachIndexed { idx, p ->
                val sx = ox + (p.x * scale).toFloat()
                val sy = oy + (p.y * scale).toFloat()
                if (idx == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
            }
            if (closed && points.size >= 3) {
                path.close()
                drawPath(path, RtTealDark.copy(alpha = 0.25f))
            }
            drawPath(path, RtTealDark, style = Stroke(width = 2.dp.toPx()))
            points.forEach { p ->
                drawCircle(Color.White, 3.dp.toPx(), Offset(ox + (p.x * scale).toFloat(), oy + (p.y * scale).toFloat()))
            }
        }
    }
}
