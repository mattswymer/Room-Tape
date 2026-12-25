package com.example

import com.example.roomtape.core.geometry.CalibrationOutcome
import com.example.roomtape.core.geometry.RoomTapeGeometry
import com.example.roomtape.core.geometry.TypedWallResult
import com.example.roomtape.core.model.Dimension
import com.example.roomtape.core.model.DimensionSource
import com.example.roomtape.core.model.InchFraction
import com.example.roomtape.core.model.LengthUnit
import com.example.roomtape.core.model.Opening
import com.example.roomtape.core.model.OpeningType
import com.example.roomtape.core.model.Transform2D
import com.example.roomtape.core.model.Vec2
import com.example.roomtape.core.model.Vec3
import com.example.roomtape.core.units.UnitMath
import com.example.roomtape.feature.capture.CaptureAction
import com.example.roomtape.feature.capture.CaptureReducer
import com.example.roomtape.feature.capture.CaptureState
import com.example.roomtape.feature.capture.CaptureStep
import com.example.roomtape.feature.capture.CornerCaptureMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun unitRounding_neverProducesFiveFootTwelveInches() {
        // 5 ft 11.95 in should round UP to 6' 0", NEVER 5' 12"
        val metres = 5 * UnitMath.METRES_PER_FOOT + 11.95 * UnitMath.METRES_PER_INCH
        val formatted = UnitMath.formatLength(metres, LengthUnit.FEET_INCHES, InchFraction.QUARTER)
        assertEquals("6′ 0″", formatted)
    }

    @Test
    fun unitParser_handlesShorthandFormats() {
        val m1 = UnitMath.parseLengthToMetres("12' 6\"")!!
        assertEquals(12 * UnitMath.METRES_PER_FOOT + 6 * UnitMath.METRES_PER_INCH, m1, 1e-5)

        val m2 = UnitMath.parseLengthToMetres("12ft 6.5in")!!
        assertEquals(12 * UnitMath.METRES_PER_FOOT + 6.5 * UnitMath.METRES_PER_INCH, m2, 1e-5)

        val m3 = UnitMath.parseLengthToMetres("6 1/2 in")!!
        assertEquals(6.5 * UnitMath.METRES_PER_INCH, m3, 1e-5)

        val m4 = UnitMath.parseLengthToMetres("3.2 m")!!
        assertEquals(3.2, m4, 1e-5)

        assertNull(UnitMath.parseLengthToMetres("abc"))
    }

    @Test
    fun lShapeProjection_andAreaCalculation() {
        // 4m x 3m minus 2m x 1.5m notch = 12 - 3 = 9 m²
        val lShape = listOf(
            Vec2(0.0, 0.0),
            Vec2(4.0, 0.0),
            Vec2(4.0, 1.5),
            Vec2(2.0, 1.5),
            Vec2(2.0, 3.0),
            Vec2(0.0, 3.0)
        )
        assertEquals(9.0, RoomTapeGeometry.polygonArea(lShape), 1e-4)
        assertFalse(RoomTapeGeometry.isSelfIntersecting(lShape))
        // X/Z plan mapping preserves orientation (no mirroring)
        val p = RoomTapeGeometry.toPlan2D(Vec3(2.5, 1.2, -3.4))
        assertEquals(2.5, p.x, 1e-6)
        assertEquals(-3.4, p.y, 1e-6)
    }

    @Test
    fun polygonArea3D_preservesAreaOfTiltedSurface() {
        // A 2 m by 3 m parallelogram tilted 45°: true area = 2*sqrt(2)*3.
        val tilted = listOf(
            Vec3(0.0, 0.0, 0.0),
            Vec3(2.0, 2.0, 0.0),
            Vec3(2.0, 2.0, 3.0),
            Vec3(0.0, 0.0, 3.0)
        )
        assertEquals(2.0 * kotlin.math.sqrt(2.0) * 3.0, RoomTapeGeometry.polygonArea3D(tilted), 1e-4)
        assertEquals(2.0 * (2.0 * kotlin.math.sqrt(2.0) + 3.0), RoomTapeGeometry.polygonPerimeter3D(tilted), 1e-4)
    }

    @Test
    fun heightFromRay_verticalPlaneIntersection() {
        val base = Vec3(0.0, 0.0, -2.0)
        val cam = Vec3(0.0, 1.5, 0.0)
        val dirUp = Vec3(0.0, 0.5, -1.0) // hits z=-2 at t=2 => y = 1.5 + 1.0 = 2.5m
        val h = RoomTapeGeometry.computeHeightFromRay(base, cam, dirUp)!!
        assertEquals(2.5, h, 1e-4)
        // Parallel ray returns null
        assertNull(RoomTapeGeometry.computeHeightFromRay(base, cam, Vec3(1.0, 0.0, 0.0)))
    }

    @Test
    fun wallMode_lineIntersectionAndParallelReject() {
        val corner = RoomTapeGeometry.intersectLines(
            Vec2(0.0, 0.0), Vec2(2.0, 0.0),
            Vec2(3.0, 1.0), Vec2(3.0, 4.0)
        )!!
        assertEquals(3.0, corner.x, 1e-4)
        assertEquals(0.0, corner.y, 1e-4)
        assertNull(
            RoomTapeGeometry.intersectLines(
                Vec2(0.0, 0.0), Vec2(2.0, 0.0),
                Vec2(0.0, 1.0), Vec2(2.0, 1.0)
            )
        )
    }

    @Test
    fun calibrationShortReferenceCanApplyCautiousCorrection() {
        // Card correction is possible only with stable repeat trials and a correction within 5%.
        val cardOutcome = RoomTapeGeometry.evaluateCalibration("Bank / ID Card", 0.0856, listOf(0.0888, 0.0890, 0.0892))
        assertTrue(cardOutcome is CalibrationOutcome.CorrectionReady)
        val cardReady = cardOutcome as CalibrationOutcome.CorrectionReady
        assertEquals(0.0856 / 0.0890, cardReady.factor, 1e-3)

        // 2 m tape measure, tight 3 trials, 2% short -> CorrectionReady (~1.0204)
        val tapeOutcome = RoomTapeGeometry.evaluateCalibration("Tape Measure (2 m)", 2.0, listOf(1.958, 1.960, 1.962))
        assertTrue(tapeOutcome is CalibrationOutcome.CorrectionReady)
        val ready = tapeOutcome as CalibrationOutcome.CorrectionReady
        assertEquals(2.0 / 1.960, ready.factor, 1e-3)

        // Trials spread > 1% -> Rejected
        val spreadReject = RoomTapeGeometry.evaluateCalibration("Tape Measure (2 m)", 2.0, listOf(1.95, 2.00, 2.05))
        assertTrue(spreadReject is CalibrationOutcome.Rejected)

        // Correction > 5% -> Rejected
        val hugeReject = RoomTapeGeometry.evaluateCalibration("Tape Measure (2 m)", 2.0, listOf(1.80, 1.80, 1.80))
        assertTrue(hugeReject is CalibrationOutcome.Rejected)
    }

    @Test
    fun squareUp_andTypedWallConflictDetection() {
        val skewed = RoomTapeGeometry.buildRoomFromPoints(
            name = "Test",
            points = listOf(Vec2(0.0, 0.0), Vec2(4.0, 0.1), Vec2(4.05, 3.0), Vec2(0.02, 3.02)),
            source = DimensionSource.AR_ESTIMATED
        )
        val squared = RoomTapeGeometry.squareUpRoom(skewed)
        assertTrue(squared.isSquared)

        // Lock wall 0 to 4.0 m
        val r1 = RoomTapeGeometry.setTypedWallLength(squared, squared.walls[0].id, 4.0)
        assertTrue(r1 is TypedWallResult.Success)
        val locked = (r1 as TypedWallResult.Success).room
        assertTrue(locked.walls[0].length.isVerified)

        // Lock opposite wall 2 to conflicting 5.0 m -> Conflict!
        val conflict = RoomTapeGeometry.setTypedWallLength(locked, locked.walls[2].id, 5.0)
        assertTrue(conflict is TypedWallResult.Conflict)
    }

    @Test
    fun overlapDetection_andDoorwayJoin() {
        val roomA = RoomTapeGeometry.buildRoomFromPoints(
            "Kitchen",
            listOf(Vec2(0.0, 0.0), Vec2(4.0, 0.0), Vec2(4.0, 3.0), Vec2(0.0, 3.0))
        ).let { rm ->
            val w1 = rm.walls[1].copy(openings = listOf(Opening(type = OpeningType.OPEN_PASSAGE, offsetM = 1.0)))
            rm.copy(walls = listOf(rm.walls[0], w1, rm.walls[2], rm.walls[3]))
        }
        val roomB = RoomTapeGeometry.buildRoomFromPoints(
            "Dining",
            listOf(Vec2(0.0, 0.0), Vec2(3.0, 0.0), Vec2(3.0, 3.0), Vec2(0.0, 3.0))
        ).let { rm ->
            val w3 = rm.walls[3].copy(openings = listOf(Opening(type = OpeningType.OPEN_PASSAGE, offsetM = 1.0)))
            rm.copy(walls = listOf(rm.walls[0], rm.walls[1], rm.walls[2], w3))
        }

        // Overlapping at origin
        val overlapsBefore = RoomTapeGeometry.detectOverlappingRooms(listOf(roomA, roomB))
        assertEquals(1, overlapsBefore.size)

        // Join via open passage -> no overlap!
        val joinedB = RoomTapeGeometry.joinRoomByDoorway(
            roomA, roomA.walls[1].id, roomA.walls[1].openings.first().id,
            roomB, roomB.walls[3].id, roomB.walls[3].openings.first().id
        )
        val overlapsAfter = RoomTapeGeometry.detectOverlappingRooms(listOf(roomA, joinedB))
        assertEquals(0, overlapsAfter.size)
    }

    @Test
    fun captureStateMachine_supportsTrackingLostAndDoorwayContinuation() {
        var s = CaptureState(roomName = "Living Room")
        s = CaptureReducer.reduce(s, CaptureAction.FloorFound)
        assertEquals(CaptureStep.Corners, s.step)

        // Add 4 corners
        listOf(Vec3(0.0, 0.0, 0.0), Vec3(4.0, 0.0, 0.0), Vec3(4.0, 0.0, 3.0), Vec3(0.0, 0.0, 3.0)).forEach {
            s = CaptureReducer.reduce(s, CaptureAction.AddCorner(it))
        }

        // Tracking lost pauses and recovers cleanly back to Corners
        s = CaptureReducer.reduce(s, CaptureAction.OnTrackingLost)
        assertTrue(s.step is CaptureStep.TrackingLost)
        s = CaptureReducer.reduce(s, CaptureAction.OnTrackingRecovered)
        assertEquals(CaptureStep.Corners, s.step)

        // Close shape -> Ceiling -> Openings -> Review -> Save
        s = CaptureReducer.reduce(s, CaptureAction.CloseShape)
        assertEquals(CaptureStep.CeilingHeight, s.step)
        s = CaptureReducer.reduce(s, CaptureAction.UseDefaultCeiling)
        assertEquals(CaptureStep.Openings, s.step)
        val wallId = s.roomDraft!!.walls.first().id
        s = CaptureReducer.reduce(s, CaptureAction.SelectWallForOpening(wallId))
        s = CaptureReducer.reduce(s, CaptureAction.AddOpeningOnSelectedWall(OpeningType.OPEN_PASSAGE, 0.5))
        s = CaptureReducer.reduce(s, CaptureAction.FinishOpenings)
        assertEquals(CaptureStep.Review, s.step)
        s = CaptureReducer.reduce(s, CaptureAction.ConfirmSave)
        val saved = (s.step as? CaptureStep.Saved)?.room
        assertNotNull(saved)

        // Continue through doorway keeps AR flow at Corners without restarting FindingFloor
        val opId = saved!!.walls.first().openings.first().id
        val next = CaptureReducer.reduce(
            s,
            CaptureAction.ContinueThroughDoorway("Hallway", wallId, opId, Vec3(1.0, 0.0, 0.0))
        )
        assertEquals(CaptureStep.Corners, next.step)
        assertEquals(saved.id, next.sourceRoomIdForDoorway)
        assertEquals(opId, next.sourceOpeningIdForDoorway)
    }
}
