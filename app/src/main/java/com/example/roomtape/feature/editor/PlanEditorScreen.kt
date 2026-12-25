package com.example.roomtape.feature.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoorFront
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.roomtape.core.design.TrustBadge
import com.example.roomtape.core.geometry.RoomTapeGeometry
import com.example.roomtape.core.geometry.TypedWallResult
import com.example.roomtape.core.model.DimensionSource
import com.example.roomtape.core.model.DoorSwing
import com.example.roomtape.core.model.ExportImageFormat
import com.example.roomtape.core.model.LayerVisibility
import com.example.roomtape.core.model.LevelData
import com.example.roomtape.core.model.ObjectCategory
import com.example.roomtape.core.model.ObjectType
import com.example.roomtape.core.model.Opening
import com.example.roomtape.core.model.OpeningType
import com.example.roomtape.core.model.PlacedObject
import com.example.roomtape.core.model.Quality
import com.example.roomtape.core.model.Room
import com.example.roomtape.core.model.Transform2D
import com.example.roomtape.core.model.UnitPrefs
import com.example.roomtape.core.model.Vec2
import com.example.roomtape.core.units.UnitMath
import com.example.ui.theme.RtErrorRedLight
import com.example.ui.theme.RtGridLight
import com.example.ui.theme.RtRoomFillLight
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlanEditorScreen(
    projectName: String,
    levels: List<LevelData>,
    activeLevelId: String,
    units: UnitPrefs,
    canScanWithAr: Boolean,
    onSelectLevel: (String) -> Unit,
    onAddLevel: (name: String, copyFrom: LevelData?) -> Unit,
    onSaveLevel: (LevelData) -> Unit,
    onOpenRoomScan: (LevelData) -> Unit,
    onExportPdf: () -> Unit,
    onExportImages: (ExportImageFormat) -> Unit,
    onExportZip: () -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val activeLevel = levels.firstOrNull { it.id == activeLevelId } ?: levels.firstOrNull()
    val belowLevel = remember(levels, activeLevel) {
        activeLevel?.let { cur -> levels.filter { it.order < cur.order }.maxByOrNull { it.order } }
    }

    // Undo / Redo stacks of pure LevelData snapshots
    var undoStack by remember(activeLevelId) { mutableStateOf(listOf<LevelData>()) }
    var redoStack by remember(activeLevelId) { mutableStateOf(listOf<LevelData>()) }

    fun applyEdit(next: LevelData) {
        val cur = activeLevel ?: return
        undoStack = (undoStack + cur).takeLast(30)
        redoStack = emptyList()
        onSaveLevel(next)
    }

    // Viewport pan/zoom
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }

    // Selection & modal states
    var selectedRoomId by remember { mutableStateOf<String?>(null) }
    var showAddSheet by remember { mutableStateOf(false) }
    var showTypeRoomDialog by remember { mutableStateOf(false) }
    var showAddLevelDialog by remember { mutableStateOf(false) }
    var showLayersSheet by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showJoinDialogForRoomId by remember { mutableStateOf<String?>(null) }

    val overlaps = remember(activeLevel?.rooms) {
        activeLevel?.let { RoomTapeGeometry.detectOverlappingRooms(it.rooms) }.orEmpty()
    }
    val overlappingRoomIds = remember(overlaps) {
        overlaps.flatMap { listOf(it.roomAId, it.roomBId) }.toSet()
    }

    val tealColor = MaterialTheme.colorScheme.primary
    val inkColor = MaterialTheme.colorScheme.onBackground
    val errorColor = MaterialTheme.colorScheme.error
    val roomFillColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val surfaceBg = MaterialTheme.colorScheme.background

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(projectName, style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        enabled = undoStack.isNotEmpty(),
                        onClick = {
                            val cur = activeLevel ?: return@IconButton
                            val prev = undoStack.last()
                            undoStack = undoStack.dropLast(1)
                            redoStack = redoStack + cur
                            onSaveLevel(prev)
                        },
                        modifier = Modifier.testTag("editor_undo_button")
                    ) { Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo") }
                    IconButton(
                        enabled = redoStack.isNotEmpty(),
                        onClick = {
                            val cur = activeLevel ?: return@IconButton
                            val next = redoStack.last()
                            redoStack = redoStack.dropLast(1)
                            undoStack = undoStack + cur
                            onSaveLevel(next)
                        },
                        modifier = Modifier.testTag("editor_redo_button")
                    ) { Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo") }
                    IconButton(onClick = { showLayersSheet = true }, modifier = Modifier.testTag("editor_layers_button")) {
                        Icon(Icons.Default.Layers, contentDescription = "Layers")
                    }
                    IconButton(onClick = { showExportSheet = true }, modifier = Modifier.testTag("editor_export_button")) {
                        Icon(Icons.Default.Share, contentDescription = "Export")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddSheet = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("editor_add_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add to plan")
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            // Level tabs: Basement | Ground | Upper | +
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                levels.forEach { lvl ->
                    FilterChip(
                        selected = lvl.id == activeLevel?.id,
                        onClick = { onSelectLevel(lvl.id); selectedRoomId = null },
                        label = { Text(lvl.name) }
                    )
                }
                FilterChip(
                    selected = false,
                    onClick = { showAddLevelDialog = true },
                    label = { Text("+ Level") }
                )
            }

            // Overlap warning banner (red + icon, never colour alone)
            if (overlaps.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.WarningAmber, contentDescription = null, tint = errorColor)
                        Text(
                            text = "Overlap detected: ${overlaps.first().roomAName} & ${overlaps.first().roomBName}. Tap a room to nudge or join at a doorway.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = errorColor
                        )
                    }
                }
            }

            // Main 2D Drafting Canvas
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(surfaceBg)
            ) {
                val lvl = activeLevel
                if (lvl == null) {
                    Text("No level selected.", modifier = Modifier.align(Alignment.Center))
                } else {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(lvl.id) {
                                detectTransformGestures { _, panChange, zoomChange, _ ->
                                    zoom = (zoom * zoomChange).coerceIn(0.4f, 4.0f)
                                    pan += panChange
                                }
                            }
                            .pointerInput(lvl.rooms, zoom, pan) {
                                detectTapGestures { tapOffset ->
                                    val baseScale = 52f * zoom
                                    val originX = size.width * 0.5f + pan.x
                                    val originY = size.height * 0.5f + pan.y
                                    val worldX = (tapOffset.x - originX) / baseScale
                                    val worldY = (tapOffset.y - originY) / baseScale
                                    val hit = lvl.rooms.lastOrNull { rm ->
                                        RoomTapeGeometry.pointInPolygon(Vec2(worldX.toDouble(), worldY.toDouble()), RoomTapeGeometry.roomToWorldPolygon(rm))
                                    }
                                    selectedRoomId = hit?.id
                                }
                            }
                    ) {
                        val baseScale = 52f * zoom
                        val originX = size.width * 0.5f + pan.x
                        val originY = size.height * 0.5f + pan.y
                        fun toScreen(p: Vec2) = Offset(originX + (p.x * baseScale).toFloat(), originY + (p.y * baseScale).toFloat())

                        // Subtle drafting grid (1 m lines)
                        val gridStep = baseScale.coerceAtLeast(24f)
                        var gx = originX % gridStep
                        while (gx < size.width) { drawLine(gridColor, Offset(gx, 0f), Offset(gx, size.height), 1f); gx += gridStep }
                        var gy = originY % gridStep
                        while (gy < size.height) { drawLine(gridColor, Offset(0f, gy), Offset(size.width, gy), 1f); gy += gridStep }

                        // Faint underlay of level below
                        if (lvl.layers.underlayBelow && belowLevel != null) {
                            val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
                            belowLevel.rooms.forEach { rm ->
                                val poly = RoomTapeGeometry.roomToWorldPolygon(rm)
                                if (poly.size < 3) return@forEach
                                val path = Path()
                                poly.forEachIndexed { idx, p ->
                                    val sp = toScreen(p)
                                    if (idx == 0) path.moveTo(sp.x, sp.y) else path.lineTo(sp.x, sp.y)
                                }
                                path.close()
                                drawPath(path, inkColor.copy(alpha = 0.18f), style = Stroke(width = 1.5.dp.toPx(), pathEffect = dash))
                            }
                        }

                        // Rooms
                        val estDash = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                        lvl.rooms.forEach { room ->
                            val isSelected = room.id == selectedRoomId
                            val isOverlap = room.id in overlappingRoomIds
                            val worldPoly = RoomTapeGeometry.roomToWorldPolygon(room)
                            if (worldPoly.size < 3) return@forEach
                            val path = Path()
                            worldPoly.forEachIndexed { idx, p ->
                                val sp = toScreen(p)
                                if (idx == 0) path.moveTo(sp.x, sp.y) else path.lineTo(sp.x, sp.y)
                            }
                            path.close()
                            drawPath(
                                path,
                                color = when {
                                    isOverlap -> errorColor.copy(alpha = 0.2f)
                                    isSelected -> tealColor.copy(alpha = 0.25f)
                                    else -> roomFillColor
                                }
                            )

                            if (lvl.layers.structure) {
                                val vMap = room.vertices.mapIndexed { idx, v -> v.id to worldPoly[idx] }.toMap()
                                room.walls.forEach { w ->
                                    val a = vMap[w.startVertexId] ?: return@forEach
                                    val b = vMap[w.endVertexId] ?: return@forEach
                                    val sa = toScreen(a)
                                    val sb = toScreen(b)
                                    val thickPx = (w.thicknessM * baseScale).toFloat().coerceIn(3f, 22f)
                                    val wallColor = if (isOverlap) errorColor else if (w.length.isVerified) inkColor else tealColor
                                    drawLine(
                                        color = wallColor,
                                        start = sa,
                                        end = sb,
                                        strokeWidth = thickPx,
                                        pathEffect = if (w.length.isVerified || isOverlap) null else estDash
                                    )

                                    // Openings
                                    if (lvl.layers.openings) {
                                        val lenM = hypot(b.x - a.x, b.y - a.y).coerceAtLeast(1e-4)
                                        val ux = (b.x - a.x) / lenM
                                        val uy = (b.y - a.y) / lenM
                                        w.openings.forEach { op ->
                                            val opS = toScreen(Vec2(a.x + ux * op.offsetM, a.y + uy * op.offsetM))
                                            val opE = toScreen(Vec2(a.x + ux * (op.offsetM + op.widthM), a.y + uy * (op.offsetM + op.widthM)))
                                            drawLine(surfaceBg, opS, opE, strokeWidth = thickPx + 2f)
                                            if (op.type.isWindow) {
                                                drawLine(tealColor, opS, opE, strokeWidth = 3.dp.toPx())
                                            } else if (!op.type.isOpenPassage) {
                                                val r = hypot(opE.x - opS.x, opE.y - opS.y)
                                                val startDeg = Math.toDegrees(atan2((opE.y - opS.y).toDouble(), (opE.x - opS.x).toDouble())).toFloat()
                                                drawArc(
                                                    color = tealColor,
                                                    startAngle = startDeg,
                                                    sweepAngle = -90f,
                                                    useCenter = false,
                                                    topLeft = Offset(opS.x - r, opS.y - r),
                                                    size = Size(r * 2f, r * 2f),
                                                    style = Stroke(width = 2.dp.toPx())
                                                )
                                            }
                                        }
                                    }

                                    // Wall dimension text
                                    if (lvl.layers.dimensions) {
                                        val mx = (sa.x + sb.x) * 0.5f
                                        val my = (sa.y + sb.y) * 0.5f - 8f
                                        val label = UnitMath.formatDimension(w.length, units)
                                        drawContext.canvas.nativeCanvas.drawText(
                                            label,
                                            mx,
                                            my,
                                            android.graphics.Paint().apply {
                                                isAntiAlias = true
                                                textAlign = android.graphics.Paint.Align.CENTER
                                                textSize = 26f
                                                color = if (isOverlap) android.graphics.Color.RED else android.graphics.Color.DKGRAY
                                                typeface = android.graphics.Typeface.MONOSPACE
                                            }
                                        )
                                    }
                                }
                            }

                            // Room center label & measured area
                            val cx = worldPoly.map { it.x }.average()
                            val cy = worldPoly.map { it.y }.average()
                            val sc = toScreen(Vec2(cx, cy))
                            val area = RoomTapeGeometry.polygonArea(room.vertices.map { Vec2(it.x, it.y) })
                            drawContext.canvas.nativeCanvas.drawText(
                                room.name,
                                sc.x,
                                sc.y - 6f,
                                android.graphics.Paint().apply {
                                    isAntiAlias = true
                                    textAlign = android.graphics.Paint.Align.CENTER
                                    textSize = 32f
                                    isFakeBoldText = true
                                    color = android.graphics.Color.rgb(17, 24, 28)
                                }
                            )
                            drawContext.canvas.nativeCanvas.drawText(
                                UnitMath.formatArea(area, units.areaUnit),
                                sc.x,
                                sc.y + 24f,
                                android.graphics.Paint().apply {
                                    isAntiAlias = true
                                    textAlign = android.graphics.Paint.Align.CENTER
                                    textSize = 24f
                                    color = android.graphics.Color.rgb(74, 89, 95)
                                }
                            )
                        }

                        // Objects & Stairs
                        lvl.objects.forEach { obj ->
                            if (obj.type.category == ObjectCategory.UTILITIES && !lvl.layers.utilities) return@forEach
                            if (obj.type.category != ObjectCategory.UTILITIES && !lvl.layers.furnitureAndFixtures) return@forEach
                            val pos = toScreen(Vec2(obj.xM, obj.yM))
                            val ow = (obj.widthM * baseScale).toFloat().coerceAtLeast(18f)
                            val od = (obj.depthM * baseScale).toFloat().coerceAtLeast(18f)
                            rotate(obj.rotationDeg.toFloat(), pivot = pos) {
                                drawRect(
                                    color = tealColor.copy(alpha = 0.2f),
                                    topLeft = Offset(pos.x - ow * 0.5f, pos.y - od * 0.5f),
                                    size = Size(ow, od)
                                )
                                drawRect(
                                    color = tealColor,
                                    topLeft = Offset(pos.x - ow * 0.5f, pos.y - od * 0.5f),
                                    size = Size(ow, od),
                                    style = Stroke(width = 1.6.dp.toPx())
                                )
                            }
                            drawContext.canvas.nativeCanvas.drawText(
                                if (obj.type.category == ObjectCategory.STAIRS) {
                                    if (obj.stairsGoingUp) "↑ ${obj.label}" else "↓ ${obj.label}"
                                } else obj.label,
                                pos.x,
                                pos.y + 6f,
                                android.graphics.Paint().apply {
                                    isAntiAlias = true
                                    textAlign = android.graphics.Paint.Align.CENTER
                                    textSize = 20f
                                    color = android.graphics.Color.rgb(17, 24, 28)
                                }
                            )
                        }
                    }

                    // Empty level helper card
                    if (lvl.rooms.isEmpty() && lvl.objects.isEmpty()) {
                        Surface(
                            modifier = Modifier.align(Alignment.Center).padding(24.dp),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("${lvl.name} is empty", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    "Scan a room with the camera or type dimensions to place your first room.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (canScanWithAr) {
                                        Button(onClick = { onOpenRoomScan(lvl) }) {
                                            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Scan")
                                        }
                                    }
                                    OutlinedButton(onClick = { showTypeRoomDialog = true }, modifier = Modifier.testTag("editor_type_room_button")) {
                                        Text("Type dimensions")
                                    }
                                }
                            }
                        }
                    }

                    // Total measured floor area pill (bottom-left)
                    val totalSqM = lvl.rooms.sumOf { RoomTapeGeometry.polygonArea(it.vertices.map { v -> Vec2(v.x, v.y) }) }
                    Surface(
                        modifier = Modifier.align(Alignment.BottomStart).padding(12.dp).navigationBarsPadding(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Text(
                            text = "Measured floor area: ${UnitMath.formatArea(totalSqM, units.areaUnit)}",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }

    // Selected room properties sheet (name, walls, thickness, verified override, openings, nudge, join, delete)
    val selectedRoom = activeLevel?.rooms?.firstOrNull { it.id == selectedRoomId }
    if (selectedRoom != null && activeLevel != null) {
        RoomPropertiesSheet(
            room = selectedRoom,
            units = units,
            hasMultipleRooms = activeLevel.rooms.size >= 2,
            onUpdateRoom = { updated ->
                applyEdit(activeLevel.copy(rooms = activeLevel.rooms.map { if (it.id == updated.id) updated else it }))
            },
            onError = { msg -> scope.launch { snackbar.showSnackbar(msg) } },
            onRequestJoin = { showJoinDialogForRoomId = selectedRoom.id },
            onDeleteRoom = {
                applyEdit(activeLevel.copy(rooms = activeLevel.rooms.filterNot { it.id == selectedRoom.id }))
                selectedRoomId = null
            },
            onDismiss = { selectedRoomId = null }
        )
    }

    // Add (+) sheet: Room (Scan / Type), Stairs, Fixtures, Furniture, Optional Utilities
    if (showAddSheet && activeLevel != null) {
        ModalBottomSheet(onDismissRequest = { showAddSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Add to ${activeLevel.name}", style = MaterialTheme.typography.titleLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    if (canScanWithAr) {
                        Button(onClick = { showAddSheet = false; onOpenRoomScan(activeLevel) }, modifier = Modifier.weight(1f)) {
                            Text("Scan room")
                        }
                    }
                    OutlinedButton(onClick = { showAddSheet = false; showTypeRoomDialog = true }, modifier = Modifier.weight(1f)) {
                        Text("Type dimensions")
                    }
                }
                HorizontalDivider()
                ObjectCategory.entries.forEach { cat ->
                    Text(
                        text = if (cat == ObjectCategory.UTILITIES) "${cat.label} (optional layer)" else cat.label,
                        style = MaterialTheme.typography.titleMedium
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ObjectType.entries.filter { it.category == cat }.forEach { type ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    val targetLevel = if (cat == ObjectCategory.STAIRS) {
                                        levels.firstOrNull { it.id != activeLevel.id }?.id
                                    } else null
                                    val obj = PlacedObject(type = type, xM = 0.5, yM = 0.5, linkedLevelId = targetLevel)
                                    val newLayers = if (cat == ObjectCategory.UTILITIES) activeLevel.layers.copy(utilities = true) else activeLevel.layers
                                    applyEdit(activeLevel.copy(objects = activeLevel.objects + obj, layers = newLayers))
                                    showAddSheet = false
                                },
                                label = { Text(type.label) }
                            )
                        }
                    }
                }
            }
        }
    }

    // Type-dimensions Room Dialog (works on non-AR phones & exact manual planning!)
    if (showTypeRoomDialog && activeLevel != null) {
        TypeRoomDialog(
            units = units,
            onCreate = { name, wM, lM, thickM ->
                val offset = activeLevel.rooms.size * 0.8
                val room = RoomTapeGeometry.buildRoomFromPoints(
                    name = name,
                    points = listOf(Vec2(0.0, 0.0), Vec2(wM, 0.0), Vec2(wM, lM), Vec2(0.0, lM)),
                    wallThicknessM = thickM,
                    quality = Quality.GOOD,
                    source = DimensionSource.USER_VERIFIED
                ).copy(transform = Transform2D(tx = -wM * 0.5 + offset, ty = -lM * 0.5 + offset))
                applyEdit(activeLevel.copy(rooms = activeLevel.rooms + room))
                showTypeRoomDialog = false
            },
            onDismiss = { showTypeRoomDialog = false }
        )
    }

    // Add Level dialog (empty or copy outline from below)
    if (showAddLevelDialog) {
        var lvlName by remember { mutableStateOf("Upper") }
        var copyOutline by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showAddLevelDialog = false },
            title = { Text("Add level") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = lvlName, onValueChange = { lvlName = it }, label = { Text("Level name (Basement, Upper…)") }, singleLine = true)
                    if (activeLevel != null && activeLevel.rooms.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Copy outline of ${activeLevel.name}", modifier = Modifier.weight(1f))
                            Switch(checked = copyOutline, onCheckedChange = { copyOutline = it })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    showAddLevelDialog = false
                    onAddLevel(lvlName, if (copyOutline) activeLevel else null)
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddLevelDialog = false }) { Text("Cancel") } }
        )
    }

    // Layers visibility sheet
    if (showLayersSheet && activeLevel != null) {
        val l = activeLevel.layers
        ModalBottomSheet(onDismissRequest = { showLayersSheet = false }) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Layers", style = MaterialTheme.typography.titleLarge)
                LayerRow("Structure (walls & columns)", l.structure) { applyEdit(activeLevel.copy(layers = l.copy(structure = it))) }
                LayerRow("Doors, open passages & windows", l.openings) { applyEdit(activeLevel.copy(layers = l.copy(openings = it))) }
                LayerRow("Dimensions", l.dimensions) { applyEdit(activeLevel.copy(layers = l.copy(dimensions = it))) }
                LayerRow("Fixtures, stairs & furniture", l.furnitureAndFixtures) { applyEdit(activeLevel.copy(layers = l.copy(furnitureAndFixtures = it))) }
                LayerRow("Utilities (optional layer)", l.utilities) { applyEdit(activeLevel.copy(layers = l.copy(utilities = it))) }
                LayerRow("Level-below underlay", l.underlayBelow) { applyEdit(activeLevel.copy(layers = l.copy(underlayBelow = it))) }
            }
        }
    }

    // Export sheet: PDF (1 page/floor), PNG/JPEG/WebP (1 image/floor), Zip Backup
    if (showExportSheet) {
        ModalBottomSheet(onDismissRequest = { showExportSheet = false }) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Export & Back up", style = MaterialTheme.typography.titleLarge)
                Text("Exports include one PDF page or image per floor (${levels.size} total).", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = { showExportSheet = false; onExportPdf() }, modifier = Modifier.fillMaxWidth().testTag("export_pdf_button")) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Scaled PDF (1 page per floor)")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    ExportImageFormat.entries.forEach { fmt ->
                        OutlinedButton(onClick = { showExportSheet = false; onExportImages(fmt) }, modifier = Modifier.weight(1f)) {
                            Text(fmt.label)
                        }
                    }
                }
                OutlinedButton(onClick = { showExportSheet = false; onExportZip() }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.FolderZip, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Project Backup (.zip)")
                }
            }
        }
    }

    // Join rooms by doorway dialog
    val roomBId = showJoinDialogForRoomId
    if (roomBId != null && activeLevel != null) {
        val roomB = activeLevel.rooms.firstOrNull { it.id == roomBId }
        val otherRooms = activeLevel.rooms.filter { it.id != roomBId }
        if (roomB != null && otherRooms.isNotEmpty()) {
            AlertDialog(
                onDismissRequest = { showJoinDialogForRoomId = null },
                title = { Text("Join ${roomB.name} to…") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Matches facing doorways or open passages separated by wall thickness.")
                        otherRooms.forEach { roomA ->
                            val doorA = roomA.walls.firstNotNullOfOrNull { w -> w.openings.firstOrNull { !it.type.isWindow }?.let { w to it } }
                            val doorB = roomB.walls.firstNotNullOfOrNull { w -> w.openings.firstOrNull { !it.type.isWindow }?.let { w to it } }
                            OutlinedButton(
                                onClick = {
                                    if (doorA != null && doorB != null) {
                                        val joined = RoomTapeGeometry.joinRoomByDoorway(
                                            roomA, doorA.first.id, doorA.second.id,
                                            roomB, doorB.first.id, doorB.second.id
                                        )
                                        applyEdit(activeLevel.copy(rooms = activeLevel.rooms.map { if (it.id == joined.id) joined else it }))
                                        showJoinDialogForRoomId = null
                                    } else {
                                        scope.launch { snackbar.showSnackbar("Add a door or open passage to both rooms first.") }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.DoorFront, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(roomA.name)
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showJoinDialogForRoomId = null }) { Text("Close") } }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun RoomPropertiesSheet(
    room: Room,
    units: UnitPrefs,
    hasMultipleRooms: Boolean,
    onUpdateRoom: (Room) -> Unit,
    onError: (String) -> Unit,
    onRequestJoin: () -> Unit,
    onDeleteRoom: () -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(room.id) { mutableStateOf(room.name) }
    var editingWallId by remember { mutableStateOf<String?>(null) }
    var wallLenInput by remember { mutableStateOf("") }
    var wallThickInput by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(room.name, style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = onDeleteRoom) { Icon(Icons.Default.Delete, contentDescription = "Delete room", tint = MaterialTheme.colorScheme.error) }
            }
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    onUpdateRoom(room.copy(name = it.ifBlank { room.name }))
                },
                label = { Text("Room name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onUpdateRoom(RoomTapeGeometry.squareUpRoom(room)) }) { Text("Square up") }
                OutlinedButton(onClick = { onUpdateRoom(room.copy(transform = room.transform.copy(rotationRad = room.transform.rotationRad + PI * 0.5))) }) { Text("Rotate 90°") }
                OutlinedButton(onClick = { onUpdateRoom(room.copy(transform = room.transform.copy(tx = room.transform.tx + 0.25))) }) { Text("Nudge +X") }
                OutlinedButton(onClick = { onUpdateRoom(room.copy(transform = room.transform.copy(tx = room.transform.tx - 0.25))) }) { Text("Nudge -X") }
                OutlinedButton(onClick = { onUpdateRoom(room.copy(transform = room.transform.copy(ty = room.transform.ty + 0.25))) }) { Text("Nudge +Y") }
                OutlinedButton(onClick = { onUpdateRoom(room.copy(transform = room.transform.copy(ty = room.transform.ty - 0.25))) }) { Text("Nudge -Y") }
                if (hasMultipleRooms) {
                    Button(onClick = { onDismiss(); onRequestJoin() }) { Text("Join doorway") }
                }
            }
            HorizontalDivider()
            Text("Walls (tap to type verified length, thickness, or add openings)", style = MaterialTheme.typography.titleMedium)
            room.walls.forEachIndexed { idx, w ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth().clickable {
                        editingWallId = w.id
                        wallLenInput = UnitMath.formatLength(w.length.metres, units.lengthUnit, units.inchFraction)
                        wallThickInput = UnitMath.formatLength(w.thicknessM, units.lengthUnit, units.inchFraction)
                    }
                ) {
                    Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("Wall ${idx + 1} · ${UnitMath.formatDimension(w.length, units)}", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Thick: ${UnitMath.formatLength(w.thicknessM, units.lengthUnit, units.inchFraction)} · ${w.openings.size} opening(s)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TrustBadge(source = w.length.source, quality = w.length.quality)
                    }
                }
                if (editingWallId == w.id) {
                    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = wallLenInput, onValueChange = { wallLenInput = it }, label = { Text("Verified wall length") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = wallThickInput, onValueChange = { wallThickInput = it }, label = { Text("Wall thickness (e.g. 4.5 in, 6 in, 15 cm)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                val newLen = UnitMath.parseLengthToMetres(wallLenInput, units.lengthUnit)
                                val newThick = UnitMath.parseLengthToMetres(wallThickInput, units.lengthUnit)?.coerceIn(0.05, 0.6) ?: w.thicknessM
                                if (newLen != null) {
                                    when (val res = RoomTapeGeometry.setTypedWallLength(room, w.id, newLen)) {
                                        is TypedWallResult.Success -> {
                                            val withThick = res.room.copy(walls = res.room.walls.map { if (it.id == w.id) it.copy(thicknessM = newThick) else it })
                                            onUpdateRoom(withThick)
                                            editingWallId = null
                                        }
                                        is TypedWallResult.Conflict -> onError(res.message)
                                    }
                                }
                            }) { Text("Save verified") }
                            OutlinedButton(onClick = {
                                val off = (w.length.metres - OpeningType.SINGLE_DOOR.defaultWidthM).coerceAtLeast(0.0) * 0.5
                                onUpdateRoom(room.copy(walls = room.walls.map { if (it.id == w.id) it.copy(openings = it.openings + Opening(type = OpeningType.SINGLE_DOOR, offsetM = off)) else it }))
                            }) { Text("+ Door") }
                            OutlinedButton(onClick = {
                                val off = (w.length.metres - OpeningType.OPEN_PASSAGE.defaultWidthM).coerceAtLeast(0.0) * 0.5
                                onUpdateRoom(room.copy(walls = room.walls.map { if (it.id == w.id) it.copy(openings = it.openings + Opening(type = OpeningType.OPEN_PASSAGE, offsetM = off)) else it }))
                            }) { Text("+ Passage") }
                            OutlinedButton(onClick = {
                                val off = (w.length.metres - OpeningType.FIXED_WINDOW.defaultWidthM).coerceAtLeast(0.0) * 0.5
                                onUpdateRoom(room.copy(walls = room.walls.map { if (it.id == w.id) it.copy(openings = it.openings + Opening(type = OpeningType.FIXED_WINDOW, offsetM = off)) else it }))
                            }) { Text("+ Window") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TypeRoomDialog(
    units: UnitPrefs,
    onCreate: (name: String, widthM: Double, lengthM: Double, thicknessM: Double) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("Bedroom") }
    var widthIn by remember { mutableStateOf("12' 0\"") }
    var lengthIn by remember { mutableStateOf("10' 6\"") }
    var thickIn by remember { mutableStateOf("4.5 in") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add room by dimensions") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Room name") }, singleLine = true)
                OutlinedTextField(value = widthIn, onValueChange = { widthIn = it }, label = { Text("Width (e.g. 12' 0\" or 3.6 m)") }, singleLine = true)
                OutlinedTextField(value = lengthIn, onValueChange = { lengthIn = it }, label = { Text("Length (e.g. 10' 6\" or 3.2 m)") }, singleLine = true)
                OutlinedTextField(value = thickIn, onValueChange = { thickIn = it }, label = { Text("Wall thickness") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val w = UnitMath.parseLengthToMetres(widthIn, units.lengthUnit) ?: 3.6
                    val l = UnitMath.parseLengthToMetres(lengthIn, units.lengthUnit) ?: 3.2
                    val t = UnitMath.parseLengthToMetres(thickIn, units.lengthUnit)?.coerceIn(0.05, 0.6) ?: 0.1143
                    onCreate(name.ifBlank { "Room" }, w, l, t)
                },
                modifier = Modifier.testTag("type_room_create_button")
            ) { Text("Add room") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun LayerRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
