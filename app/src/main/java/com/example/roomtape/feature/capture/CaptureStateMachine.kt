package com.example.roomtape.feature.capture

import com.example.roomtape.core.geometry.RoomTapeGeometry
import com.example.roomtape.core.model.Opening
import com.example.roomtape.core.model.OpeningType
import com.example.roomtape.core.model.Room
import com.example.roomtape.core.model.Vec2
import com.example.roomtape.core.model.Vec3

enum class CornerCaptureMode(val label: String) {
    CORNERS("Corners"),
    WALL_LINES("Wall mode (hidden corners)")
}

sealed interface CaptureStep {
    data object FindingFloor : CaptureStep
    data object Corners : CaptureStep
    data object CeilingHeight : CaptureStep
    data object Openings : CaptureStep
    data object Review : CaptureStep
    data class Saved(val room: Room) : CaptureStep
    data class TrackingLost(val returnTo: CaptureStep) : CaptureStep
}

data class CaptureState(
    val step: CaptureStep = CaptureStep.FindingFloor,
    val roomName: String = "New Room",
    val cornerMode: CornerCaptureMode = CornerCaptureMode.CORNERS,
    val cornerPoints3D: List<Vec3> = emptyList(),
    val cornerPoints2D: List<Vec2> = emptyList(),
    val wallLinePairs: List<Pair<Vec2, Vec2>> = emptyList(),
    val pendingWallStart: Vec2? = null,
    val ceilingM: Double? = null,
    val defaultCeilingM: Double = 2.4384,
    val wallThicknessM: Double = 0.1143,
    val roomDraft: Room? = null,
    val selectedWallId: String? = null,
    val pendingOpeningLeftM: Double? = null,
    val warnings: List<String> = emptyList(),
    val calibrationFactor: Double? = null,
    val calibrationLabel: String? = null,
    val sourceRoomIdForDoorway: String? = null,
    val sourceOpeningIdForDoorway: String? = null
)

sealed interface CaptureAction {
    data object FloorFound : CaptureAction
    data class SetCornerMode(val mode: CornerCaptureMode) : CaptureAction
    data class AddCorner(val worldPoint: Vec3, val snapped2D: Vec2? = null) : CaptureAction
    data class AddWallPoint(val point2D: Vec2) : CaptureAction
    data object UndoPoint : CaptureAction
    data object CloseShape : CaptureAction
    data class SetCeilingHeight(val metres: Double) : CaptureAction
    data object UseDefaultCeiling : CaptureAction
    data class SelectWallForOpening(val wallId: String) : CaptureAction
    data class AddOpeningOnSelectedWall(val type: OpeningType, val offsetM: Double, val widthM: Double = type.defaultWidthM, val sillM: Double = type.defaultSillM) : CaptureAction
    data object FinishOpenings : CaptureAction
    data object SquareUpDraft : CaptureAction
    data object RevertDraftToRaw : CaptureAction
    data class ApplyDraftCalibration(val factor: Double, val label: String) : CaptureAction
    data class SetWallThickness(val thicknessM: Double) : CaptureAction
    data class SetRoomName(val name: String) : CaptureAction
    data object ConfirmSave : CaptureAction
    data object OnTrackingLost : CaptureAction
    data object OnTrackingRecovered : CaptureAction
    data class ContinueThroughDoorway(val nextRoomName: String, val doorwayWallId: String, val doorwayOpeningId: String, val seedPoint3D: Vec3?) : CaptureAction
}

/**
 * Pure reducer for room capture so impossible states (e.g., adding openings before closing shape)
 * cannot occur and every transition is directly unit-testable.
 */
object CaptureReducer {
    fun reduce(state: CaptureState, action: CaptureAction): CaptureState {
        return when (action) {
            CaptureAction.OnTrackingLost -> {
                if (state.step is CaptureStep.TrackingLost || state.step is CaptureStep.Saved) state
                else state.copy(step = CaptureStep.TrackingLost(returnTo = state.step))
            }

            CaptureAction.OnTrackingRecovered -> {
                val lost = state.step as? CaptureStep.TrackingLost ?: return state
                state.copy(step = lost.returnTo)
            }

            CaptureAction.FloorFound -> {
                if (state.step == CaptureStep.FindingFloor) state.copy(step = CaptureStep.Corners)
                else state
            }

            is CaptureAction.SetCornerMode -> {
                if (state.step != CaptureStep.Corners) state
                else state.copy(cornerMode = action.mode, pendingWallStart = null)
            }

            is CaptureAction.AddCorner -> {
                if (state.step != CaptureStep.Corners) return state
                val p2 = action.snapped2D ?: RoomTapeGeometry.toPlan2D(action.worldPoint)
                state.copy(
                    cornerPoints3D = state.cornerPoints3D + action.worldPoint,
                    cornerPoints2D = state.cornerPoints2D + p2
                )
            }

            is CaptureAction.AddWallPoint -> {
                if (state.step != CaptureStep.Corners) return state
                val start = state.pendingWallStart
                if (start == null) {
                    state.copy(pendingWallStart = action.point2D)
                } else {
                    val newLines = state.wallLinePairs + (start to action.point2D)
                    val computedCorners = computeWallIntersections(newLines)
                    state.copy(
                        pendingWallStart = null,
                        wallLinePairs = newLines,
                        cornerPoints2D = computedCorners
                    )
                }
            }

            CaptureAction.UndoPoint -> when (state.step) {
                CaptureStep.Corners -> {
                    when {
                        state.pendingWallStart != null -> state.copy(pendingWallStart = null)
                        state.cornerMode == CornerCaptureMode.WALL_LINES && state.wallLinePairs.isNotEmpty() -> {
                            val trimmed = state.wallLinePairs.dropLast(1)
                            state.copy(wallLinePairs = trimmed, cornerPoints2D = computeWallIntersections(trimmed))
                        }
                        state.cornerPoints2D.isNotEmpty() -> state.copy(
                            cornerPoints2D = state.cornerPoints2D.dropLast(1),
                            cornerPoints3D = if (state.cornerPoints3D.isNotEmpty()) state.cornerPoints3D.dropLast(1) else emptyList()
                        )
                        else -> state
                    }
                }
                CaptureStep.CeilingHeight -> state.copy(step = CaptureStep.Corners, roomDraft = null)
                CaptureStep.Openings -> state.copy(step = CaptureStep.CeilingHeight)
                CaptureStep.Review -> state.copy(step = CaptureStep.Openings)
                else -> state
            }

            CaptureAction.CloseShape -> {
                if (state.step != CaptureStep.Corners || state.cornerPoints2D.size < 3) return state
                val draft = RoomTapeGeometry.buildRoomFromPoints(
                    name = state.roomName,
                    points = state.cornerPoints2D,
                    ceilingM = state.ceilingM ?: state.defaultCeilingM,
                    wallThicknessM = state.wallThicknessM,
                    rawCapture = state.cornerPoints3D
                )
                val warnings = evaluateDraftWarnings(draft)
                state.copy(
                    step = CaptureStep.CeilingHeight,
                    roomDraft = draft,
                    warnings = warnings
                )
            }

            is CaptureAction.SetCeilingHeight -> {
                if (state.step != CaptureStep.CeilingHeight) return state
                val updatedDraft = state.roomDraft?.copy(ceilingM = action.metres)
                state.copy(
                    ceilingM = action.metres,
                    roomDraft = updatedDraft,
                    step = CaptureStep.Openings,
                    selectedWallId = updatedDraft?.walls?.firstOrNull()?.id
                )
            }

            CaptureAction.UseDefaultCeiling -> {
                if (state.step != CaptureStep.CeilingHeight) return state
                val updatedDraft = state.roomDraft?.copy(ceilingM = state.defaultCeilingM)
                state.copy(
                    ceilingM = state.defaultCeilingM,
                    roomDraft = updatedDraft,
                    step = CaptureStep.Openings,
                    selectedWallId = updatedDraft?.walls?.firstOrNull()?.id
                )
            }

            is CaptureAction.SelectWallForOpening -> {
                if (state.step != CaptureStep.Openings) return state
                state.copy(selectedWallId = action.wallId, pendingOpeningLeftM = null)
            }

            is CaptureAction.AddOpeningOnSelectedWall -> {
                if (state.step != CaptureStep.Openings) return state
                val draft = state.roomDraft ?: return state
                val wallId = state.selectedWallId ?: return state
                val walls = draft.walls.map { w ->
                    if (w.id != wallId) w else {
                        val maxOff = (w.length.metres - action.widthM).coerceAtLeast(0.0)
                        val clamped = action.offsetM.coerceIn(0.0, maxOff)
                        val op = Opening(
                            type = action.type,
                            offsetM = clamped,
                            widthM = action.widthM.coerceAtMost(w.length.metres),
                            sillM = action.sillM
                        )
                        w.copy(openings = w.openings + op)
                    }
                }
                state.copy(roomDraft = draft.copy(walls = walls))
            }

            CaptureAction.FinishOpenings -> {
                if (state.step != CaptureStep.Openings) return state
                val draft = state.roomDraft ?: return state
                state.copy(step = CaptureStep.Review, warnings = evaluateDraftWarnings(draft))
            }

            CaptureAction.SquareUpDraft -> {
                val draft = state.roomDraft ?: return state
                val squared = RoomTapeGeometry.squareUpRoom(draft)
                state.copy(roomDraft = squared, warnings = evaluateDraftWarnings(squared))
            }

            CaptureAction.RevertDraftToRaw -> {
                val draft = state.roomDraft ?: return state
                val reverted = RoomTapeGeometry.revertToRawCapture(draft)
                state.copy(
                    roomDraft = reverted,
                    calibrationFactor = null,
                    calibrationLabel = null,
                    warnings = evaluateDraftWarnings(reverted)
                )
            }

            is CaptureAction.ApplyDraftCalibration -> {
                val draft = state.roomDraft ?: return state
                val calibrated = RoomTapeGeometry.applyRoomCalibration(draft, action.factor, action.label)
                state.copy(
                    roomDraft = calibrated,
                    calibrationFactor = action.factor,
                    calibrationLabel = action.label,
                    warnings = evaluateDraftWarnings(calibrated)
                )
            }

            is CaptureAction.SetWallThickness -> {
                val draft = state.roomDraft ?: return state
                val walls = draft.walls.map { it.copy(thicknessM = action.thicknessM.coerceIn(0.05, 0.6)) }
                state.copy(wallThicknessM = action.thicknessM, roomDraft = draft.copy(walls = walls))
            }

            is CaptureAction.SetRoomName -> {
                state.copy(
                    roomName = action.name,
                    roomDraft = state.roomDraft?.copy(name = action.name.ifBlank { "Room" })
                )
            }

            CaptureAction.ConfirmSave -> {
                val draft = state.roomDraft ?: return state
                val finalRoom = draft.copy(name = state.roomName.ifBlank { "Room" })
                state.copy(step = CaptureStep.Saved(finalRoom), roomDraft = finalRoom)
            }

            is CaptureAction.ContinueThroughDoorway -> {
                val saved = (state.step as? CaptureStep.Saved)?.room ?: return state
                CaptureState(
                    step = CaptureStep.Corners, // AR session stays active! Skip FindingFloor
                    roomName = action.nextRoomName,
                    defaultCeilingM = state.defaultCeilingM,
                    wallThicknessM = state.wallThicknessM,
                    cornerPoints3D = action.seedPoint3D?.let { listOf(it) } ?: emptyList(),
                    cornerPoints2D = action.seedPoint3D?.let { listOf(RoomTapeGeometry.toPlan2D(it)) } ?: emptyList(),
                    calibrationFactor = state.calibrationFactor,
                    calibrationLabel = state.calibrationLabel,
                    sourceRoomIdForDoorway = saved.id,
                    sourceOpeningIdForDoorway = action.doorwayOpeningId
                )
            }
        }
    }

    private fun computeWallIntersections(lines: List<Pair<Vec2, Vec2>>): List<Vec2> {
        if (lines.size < 2) return lines.flatMap { listOf(it.first, it.second) }
        val corners = mutableListOf<Vec2>()
        for (i in lines.indices) {
            val l1 = lines[i]
            val l2 = lines[(i + 1) % lines.size]
            val pt = RoomTapeGeometry.intersectLines(l1.first, l1.second, l2.first, l2.second)
            if (pt != null) corners.add(pt)
        }
        return corners
    }

    fun evaluateDraftWarnings(room: Room): List<String> {
        val list = mutableListOf<String>()
        val pts = room.vertices.map { Vec2(it.x, it.y) }
        if (RoomTapeGeometry.isSelfIntersecting(pts)) {
            list.add("Walls cross each other. Undo or square up corners before saving.")
        }
        room.walls.forEachIndexed { idx, w ->
            if (w.length.metres < 0.25) {
                list.add("Wall ${idx + 1} is very short (${"%.0f".format(w.length.metres * 100)} cm). Verify its length.")
            }
        }
        return list
    }
}
