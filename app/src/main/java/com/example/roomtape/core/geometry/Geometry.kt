package com.example.roomtape.core.geometry

import com.example.roomtape.core.model.Dimension
import com.example.roomtape.core.model.DimensionSource
import com.example.roomtape.core.model.Opening
import com.example.roomtape.core.model.Quality
import com.example.roomtape.core.model.Room
import com.example.roomtape.core.model.Transform2D
import com.example.roomtape.core.model.Vec2
import com.example.roomtape.core.model.Vec3
import com.example.roomtape.core.model.Vertex
import com.example.roomtape.core.model.Wall
import com.example.roomtape.core.model.newId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

data class DistanceBreakdown(
    val straightM: Double,
    val horizontalM: Double,
    val verticalM: Double
)

data class RoomOverlap(
    val roomAId: String,
    val roomAName: String,
    val roomBId: String,
    val roomBName: String
)

sealed class TypedWallResult {
    data class Success(val room: Room) : TypedWallResult()
    data class Conflict(val message: String) : TypedWallResult()
}

data class CalibrationReference(
    val id: String,
    val label: String,
    val lengthM: Double,
    val allowsCorrection: Boolean,
    val description: String
)

sealed class CalibrationOutcome {
    data class CheckOnly(
        val referenceLabel: String,
        val measuredMedianM: Double,
        val trueLengthM: Double,
        val errorPercent: Double,
        val message: String
    ) : CalibrationOutcome()

    data class CorrectionReady(
        val referenceLabel: String,
        val factor: Double,
        val measuredMedianM: Double,
        val trueLengthM: Double,
        val errorPercent: Double,
        val message: String
    ) : CalibrationOutcome()

    data class Rejected(val message: String) : CalibrationOutcome()
}

object RoomTapeGeometry {

    val STANDARD_CALIBRATION_REFS = listOf(
        CalibrationReference(
            id = "card",
            label = "Bank / ID Card",
            lengthM = 0.0856,
            allowsCorrection = true,
            description = "85.6 mm — convenient, but endpoint slip has a larger effect"
        ),
        CalibrationReference(
            id = "us_letter",
            label = "US Letter Paper",
            lengthM = 0.2794,
            allowsCorrection = true,
            description = "11 in / 279.4 mm — use a steady, clearly visible edge"
        ),
        CalibrationReference(
            id = "a4",
            label = "A4 Paper",
            lengthM = 0.297,
            allowsCorrection = true,
            description = "297 mm — use a steady, clearly visible edge"
        ),
        CalibrationReference(
            id = "tape_1m",
            label = "Tape Measure (1 m)",
            lengthM = 1.0,
            allowsCorrection = true,
            description = "100 cm — minimum length for correction"
        ),
        CalibrationReference(
            id = "tape_2m",
            label = "Tape Measure (2 m)",
            lengthM = 2.0,
            allowsCorrection = true,
            description = "Recommended — minimizes tap error"
        )
    )

    // Small references are convenient; long references remain more reliable.
    const val MIN_CORRECTION_LENGTH_M = 0.08
    const val MAX_TRIAL_SPREAD_RATIO = 0.01 // 1%
    const val MAX_CORRECTION_DELTA_RATIO = 0.05 // 5%
    const val SQUARE_UP_TOLERANCE_DEG = 7.0

    fun distance3D(a: Vec3, b: Vec3): Double {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val dz = b.z - a.z
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    fun distanceBreakdown(a: Vec3, b: Vec3): DistanceBreakdown {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val dz = b.z - a.z
        val horiz = hypot(dx, dz)
        return DistanceBreakdown(
            straightM = sqrt(dx * dx + dy * dy + dz * dz),
            horizontalM = horiz,
            verticalM = abs(dy)
        )
    }

    fun distance2D(a: Vec2, b: Vec2): Double = hypot(b.x - a.x, b.y - a.y)

    /**
     * For ARCore's Y-up world, plan x = world X and plan y = world Z (no mirroring).
     */
    fun toPlan2D(world: Vec3): Vec2 = Vec2(world.x, world.z)

    /**
     * Shoelace signed area in m². Positive for clockwise in screen-down coordinates.
     */
    fun signedArea(points: List<Vec2>): Double {
        if (points.size < 3) return 0.0
        var sum = 0.0
        for (i in points.indices) {
            val p1 = points[i]
            val p2 = points[(i + 1) % points.size]
            sum += p1.x * p2.y - p2.x * p1.y
        }
        return sum * 0.5
    }

    fun polygonArea(points: List<Vec2>): Double = abs(signedArea(points))

    /** Area of a planar polygon represented by 3D points; preserves tilted surface area. */
    fun polygonArea3D(points: List<Vec3>): Double {
        if (points.size < 3) return 0.0
        var nx = 0.0
        var ny = 0.0
        var nz = 0.0
        for (i in points.indices) {
            val a = points[i]
            val b = points[(i + 1) % points.size]
            nx += a.y * b.z - a.z * b.y
            ny += a.z * b.x - a.x * b.z
            nz += a.x * b.y - a.y * b.x
        }
        return 0.5 * sqrt(nx * nx + ny * ny + nz * nz)
    }

    fun polygonPerimeter3D(points: List<Vec3>, closed: Boolean = true): Double {
        if (points.size < 2) return 0.0
        val count = if (closed) points.size else points.size - 1
        var total = 0.0
        for (i in 0 until count) total += distance3D(points[i], points[(i + 1) % points.size])
        return total
    }

    fun polygonPerimeter(points: List<Vec2>, closed: Boolean = true): Double {
        if (points.size < 2) return 0.0
        var total = 0.0
        val count = if (closed) points.size else points.size - 1
        for (i in 0 until count) {
            total += distance2D(points[i], points[(i + 1) % points.size])
        }
        return total
    }

    /**
     * True if any two non-adjacent polygon edges intersect.
     */
    fun isSelfIntersecting(points: List<Vec2>): Boolean {
        val n = points.size
        if (n < 4) return false
        for (i in 0 until n) {
            val a1 = points[i]
            val a2 = points[(i + 1) % n]
            for (j in i + 2 until n) {
                if (i == 0 && j == n - 1) continue
                val b1 = points[j]
                val b2 = points[(j + 1) % n]
                if (segmentsIntersectStrict(a1, a2, b1, b2)) return true
            }
        }
        return false
    }

    /**
     * Vertical height math using a vertical plane through basePoint facing the camera.
     * No ceiling detection required. Returns null if denominator is near zero or t <= 0.
     */
    fun computeHeightFromRay(
        basePoint: Vec3,
        cameraOrigin: Vec3,
        aimDirection: Vec3
    ): Double? {
        val nxRaw = basePoint.x - cameraOrigin.x
        val nzRaw = basePoint.z - cameraOrigin.z
        val nLen = hypot(nxRaw, nzRaw)
        if (nLen < 1e-4) return null
        val nx = nxRaw / nLen
        val nz = nzRaw / nLen

        val denom = nx * aimDirection.x + nz * aimDirection.z
        if (abs(denom) < 1e-3) return null

        val num = nx * (basePoint.x - cameraOrigin.x) + nz * (basePoint.z - cameraOrigin.z)
        val t = num / denom
        if (t <= 0.0) return null

        val hitY = cameraOrigin.y + t * aimDirection.y
        return hitY - basePoint.y
    }

    /**
     * Fits/intersects two infinite 2D lines defined by (p1 -> p2) and (p3 -> p4) for Wall Mode.
     * Returns null when nearly parallel (< ~4°).
     */
    fun intersectLines(p1: Vec2, p2: Vec2, p3: Vec2, p4: Vec2): Vec2? {
        val d1x = p2.x - p1.x
        val d1y = p2.y - p1.y
        val d2x = p4.x - p3.x
        val d2y = p4.y - p3.y
        val len1 = hypot(d1x, d1y)
        val len2 = hypot(d2x, d2y)
        if (len1 < 1e-5 || len2 < 1e-5) return null
        val cross = d1x * d2y - d1y * d2x
        val sinAngle = abs(cross) / (len1 * len2)
        if (sinAngle < 0.07) return null // Nearly parallel
        val t = ((p3.x - p1.x) * d2y - (p3.y - p1.y) * d2x) / cross
        return Vec2(p1.x + t * d1x, p1.y + t * d1y)
    }

    fun median(values: List<Double>): Double {
        require(values.isNotEmpty())
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) * 0.5
    }

    fun medianVec3(samples: List<Vec3>): Pair<Vec3, Double> {
        require(samples.isNotEmpty())
        val mx = median(samples.map { it.x })
        val my = median(samples.map { it.y })
        val mz = median(samples.map { it.z })
        val med = Vec3(mx, my, mz)
        val spread = samples.maxOf { distance3D(it, med) }
        return med to spread
    }

    /**
     * Two-tier everyday-item calibration:
     * - Small known references may apply a cautious correction, but endpoint slip can dominate.
     * - Check 1% trial spread and 5% max correction delta for every reference.
     */
    fun evaluateCalibration(
        referenceLabel: String,
        trueLengthM: Double,
        measuredTrialsM: List<Double>
    ): CalibrationOutcome {
        if (trueLengthM <= 0.0 || measuredTrialsM.isEmpty()) {
            return CalibrationOutcome.Rejected("Enter a valid reference length and capture at least one trial.")
        }
        val med = median(measuredTrialsM)
        if (med <= 1e-4) {
            return CalibrationOutcome.Rejected("Measured reading was too small. Aim carefully at both ends.")
        }
        val errPct = ((med - trueLengthM) / trueLengthM) * 100.0
        val directionWord = if (errPct >= 0) "long" else "short"

        // Below this threshold the known span is too short to be a meaningful scale reference.
        if (trueLengthM < MIN_CORRECTION_LENGTH_M) {
            return CalibrationOutcome.CheckOnly(
                referenceLabel = referenceLabel,
                measuredMedianM = med,
                trueLengthM = trueLengthM,
                errorPercent = errPct,
                message = "Reading ${"%.1f".format(abs(errPct))}% $directionWord on $referenceLabel. Use a longer known reference for a scale correction."
            )
        }

        // Check repeatability if multiple trials were captured
        if (measuredTrialsM.size >= 2) {
            val minT = measuredTrialsM.min()
            val maxT = measuredTrialsM.max()
            val spreadRatio = (maxT - minT) / med
            if (spreadRatio > MAX_TRIAL_SPREAD_RATIO) {
                return CalibrationOutcome.Rejected(
                    "Trials differed by ${"%.1f".format(spreadRatio * 100)}%. Hold steady and repeat the 3 measurements (must stay within 1%)."
                )
            }
        }

        val factor = trueLengthM / med
        if (abs(factor - 1.0) > MAX_CORRECTION_DELTA_RATIO) {
            return CalibrationOutcome.Rejected(
                "Correction of ${"%.1f".format(abs(factor - 1.0) * 100)}% exceeds the 5% limit. Check the true length or re-aim with better tracking."
            )
        }

        return CalibrationOutcome.CorrectionReady(
            referenceLabel = referenceLabel,
            factor = factor,
            measuredMedianM = med,
            trueLengthM = trueLengthM,
            errorPercent = errPct,
            message = "Reading ${"%.1f".format(abs(errPct))}% $directionWord. Apply ${"%.3f".format(factor)}× correction?"
        )
    }

    /**
     * Build a clean Room from ordered local 2D vertices.
     */
    fun buildRoomFromPoints(
        name: String,
        points: List<Vec2>,
        ceilingM: Double? = null,
        wallThicknessM: Double = 0.1143,
        rawCapture: List<Vec3> = emptyList(),
        quality: Quality = Quality.GOOD,
        source: DimensionSource = DimensionSource.AR_ESTIMATED
    ): Room {
        val verts = points.map { Vertex(id = newId("v"), x = it.x, y = it.y) }
        val walls = if (verts.size >= 2) {
            verts.indices.map { i ->
                val a = verts[i]
                val b = verts[(i + 1) % verts.size]
                Wall(
                    id = newId("w"),
                    startVertexId = a.id,
                    endVertexId = b.id,
                    thicknessM = wallThicknessM,
                    length = Dimension(distance2D(Vec2(a.x, a.y), Vec2(b.x, b.y)), source, quality)
                )
            }
        } else emptyList()
        return Room(
            id = newId("rm"),
            name = name.ifBlank { "Room" },
            vertices = verts,
            walls = walls,
            ceilingM = ceilingM,
            rawCapture = rawCapture
        )
    }

    fun roomToWorldPolygon(room: Room): List<Vec2> =
        room.vertices.map { transformPoint(Vec2(it.x, it.y), room.transform) }

    fun transformPoint(local: Vec2, t: Transform2D): Vec2 {
        val c = cos(t.rotationRad)
        val s = sin(t.rotationRad)
        return Vec2(
            local.x * c - local.y * s + t.tx,
            local.x * s + local.y * c + t.ty
        )
    }

    /**
     * Square up corners: find length-weighted dominant wall angle, rotate to it,
     * snap walls within toleranceDeg (default 7°) to horizontal or vertical, and rotate back.
     * Leaves angled walls alone.
     */
    fun squareUpRoom(room: Room, toleranceDeg: Double = SQUARE_UP_TOLERANCE_DEG): Room {
        if (room.vertices.size < 3) return room
        val vMap = room.vertices.associateBy { it.id }

        // Compute length-weighted dominant angle mod 90°
        var cosSum = 0.0
        var sinSum = 0.0
        room.walls.forEach { w ->
            val a = vMap[w.startVertexId] ?: return@forEach
            val b = vMap[w.endVertexId] ?: return@forEach
            val dx = b.x - a.x
            val dy = b.y - a.y
            val len = hypot(dx, dy)
            if (len < 1e-4) return@forEach
            val angle4 = atan2(dy, dx) * 4.0
            cosSum += cos(angle4) * len
            sinSum += sin(angle4) * len
        }
        val dominant = atan2(sinSum, cosSum) / 4.0
        val c = cos(-dominant)
        val s = sin(-dominant)

        fun rotToDom(p: Vec2) = Vec2(p.x * c - p.y * s, p.x * s + p.y * c)
        fun rotBack(p: Vec2): Vec2 {
            val cb = cos(dominant)
            val sb = sin(dominant)
            return Vec2(p.x * cb - p.y * sb, p.x * sb + p.y * cb)
        }

        val tolRad = Math.toRadians(toleranceDeg)
        val working = room.vertices.associate { it.id to rotToDom(Vec2(it.x, it.y)) }.toMutableMap()

        // Group horizontal & vertical wall endpoints and average shared coordinates
        room.walls.forEach { w ->
            val a = working[w.startVertexId] ?: return@forEach
            val b = working[w.endVertexId] ?: return@forEach
            val dx = b.x - a.x
            val dy = b.y - a.y
            if (hypot(dx, dy) < 1e-4) return@forEach
            val angle = atan2(dy, dx)
            val distToHoriz = minOf(abs(angle), abs(abs(angle) - PI))
            val distToVert = abs(abs(angle) - PI * 0.5)
            when {
                distToHoriz <= tolRad -> {
                    val avgY = (a.y + b.y) * 0.5
                    working[w.startVertexId] = a.copy(y = avgY)
                    working[w.endVertexId] = b.copy(y = avgY)
                }
                distToVert <= tolRad -> {
                    val avgX = (a.x + b.x) * 0.5
                    working[w.startVertexId] = a.copy(x = avgX)
                    working[w.endVertexId] = b.copy(x = avgX)
                }
                // Angled wall left untouched!
            }
        }

        val newVerts = room.vertices.map { v ->
            val back = rotBack(working[v.id] ?: Vec2(v.x, v.y))
            v.copy(x = back.x, y = back.y)
        }
        return recomputeWallLengths(room.copy(vertices = newVerts, isSquared = true))
    }

    /**
     * Reverts a room back to its raw captured AR points (if present).
     */
    fun revertToRawCapture(room: Room): Room {
        if (room.rawCapture.size < 3) return room
        val pts = room.rawCapture.map(::toPlan2D)
        val verts = room.vertices.mapIndexed { idx, v ->
            val p = pts.getOrNull(idx) ?: Vec2(v.x, v.y)
            v.copy(x = p.x, y = p.y)
        }
        return recomputeWallLengths(
            room.copy(
                vertices = verts,
                calibrationFactor = null,
                calibrationLabel = null,
                isSquared = false
            )
        )
    }

    /**
     * Applies a uniform calibration factor from a ≥ 1m reference to AR-derived vertices only.
     * Never changes USER_VERIFIED wall dimensions.
     */
    fun applyRoomCalibration(room: Room, factor: Double, label: String): Room {
        if (room.vertices.isEmpty()) return room
        val cx = room.vertices.map { it.x }.average()
        val cy = room.vertices.map { it.y }.average()
        val scaledVerts = room.vertices.map { v ->
            v.copy(x = cx + (v.x - cx) * factor, y = cy + (v.y - cy) * factor)
        }
        val scaledWalls = room.walls.map { w ->
            if (w.length.isVerified) w else {
                val a = scaledVerts.first { it.id == w.startVertexId }
                val b = scaledVerts.first { it.id == w.endVertexId }
                w.copy(
                    length = w.length.copy(metres = distance2D(Vec2(a.x, a.y), Vec2(b.x, b.y))),
                    openings = w.openings.map { it.copy(offsetM = it.offsetM * factor) }
                )
            }
        }
        return room.copy(
            vertices = scaledVerts,
            walls = scaledWalls,
            calibrationFactor = factor,
            calibrationLabel = label
        )
    }

    /**
     * Override a wall length with a typed USER_VERIFIED value.
     * Moves the far vertex along the wall direction; if the room is squared and the parallel
     * opposite wall is locked at a different length, surfaces a Conflict instead of corrupting geometry.
     */
    fun setTypedWallLength(room: Room, wallId: String, newLengthM: Double): TypedWallResult {
        if (newLengthM <= 0.05) {
            return TypedWallResult.Conflict("Wall length must be greater than 5 cm.")
        }
        val wallIdx = room.walls.indexOfFirst { it.id == wallId }
        if (wallIdx == -1) return TypedWallResult.Conflict("Wall not found.")
        val wall = room.walls[wallIdx]
        val vMap = room.vertices.associateBy { it.id }.toMutableMap()
        val a = vMap[wall.startVertexId] ?: return TypedWallResult.Conflict("Start corner missing.")
        val b = vMap[wall.endVertexId] ?: return TypedWallResult.Conflict("End corner missing.")
        val dx = b.x - a.x
        val dy = b.y - a.y
        val curLen = hypot(dx, dy)
        if (curLen < 1e-4) return TypedWallResult.Conflict("Wall is too short to resize.")

        val ux = dx / curLen
        val uy = dy / curLen
        val delta = newLengthM - curLen

        // In a 4-wall squared rectangle, carry the opposite corner too unless locked to another value
        if (room.isSquared && room.walls.size == 4) {
            val oppIdx = (wallIdx + 2) % 4
            val oppWall = room.walls[oppIdx]
            if (oppWall.length.isVerified && abs(oppWall.length.metres - newLengthM) > 0.015) {
                return TypedWallResult.Conflict(
                    "Conflicts with the opposite verified wall (${"%.2f".format(oppWall.length.metres)} m vs ${"%.2f".format(newLengthM)} m). Unlock one wall first."
                )
            }
            // Shift b and the adjacent vertex on the opposite wall in same direction
            val carryId = if (oppWall.startVertexId == wall.endVertexId || oppWall.startVertexId == wall.startVertexId) {
                oppWall.endVertexId
            } else {
                oppWall.startVertexId
            }
            val carryVert = if (oppWall.startVertexId == a.id || oppWall.endVertexId == a.id) null else oppWall.startVertexId
            vMap[b.id] = b.copy(x = b.x + ux * delta, y = b.y + uy * delta)
            // Find the vertex connected to b via the next wall
            val nextWall = room.walls[(wallIdx + 1) % 4]
            val oppEndId = if (nextWall.startVertexId == b.id) nextWall.endVertexId else nextWall.startVertexId
            val oppEnd = vMap[oppEndId]
            if (oppEnd != null && oppEnd.id != a.id) {
                vMap[oppEnd.id] = oppEnd.copy(x = oppEnd.x + ux * delta, y = oppEnd.y + uy * delta)
            }
            carryVert?.let { /* kept balanced above */ }
        } else {
            vMap[b.id] = b.copy(x = a.x + ux * newLengthM, y = a.y + uy * newLengthM)
        }

        val updatedVerts = room.vertices.map { vMap[it.id] ?: it }
        val updatedWalls = room.walls.map { w ->
            val va = vMap[w.startVertexId]!!
            val vb = vMap[w.endVertexId]!!
            val len = distance2D(Vec2(va.x, va.y), Vec2(vb.x, vb.y))
            val newDim = if (w.id == wallId) {
                Dimension(newLengthM, DimensionSource.USER_VERIFIED, Quality.GOOD)
            } else if (w.length.isVerified) {
                w.length
            } else {
                w.length.copy(metres = len)
            }
            val clampedOpenings = w.openings.map { op ->
                val maxOff = (len - op.widthM).coerceAtLeast(0.0)
                op.copy(offsetM = op.offsetM.coerceIn(0.0, maxOff))
            }
            w.copy(length = newDim, openings = clampedOpenings)
        }
        return TypedWallResult.Success(room.copy(vertices = updatedVerts, walls = updatedWalls))
    }

    fun recomputeWallLengths(room: Room): Room {
        val vMap = room.vertices.associateBy { it.id }
        val walls = room.walls.map { w ->
            val a = vMap[w.startVertexId] ?: return@map w
            val b = vMap[w.endVertexId] ?: return@map w
            val len = distance2D(Vec2(a.x, a.y), Vec2(b.x, b.y))
            val dim = if (w.length.isVerified) w.length else w.length.copy(metres = len)
            w.copy(length = dim)
        }
        return room.copy(walls = walls)
    }

    /**
     * Join roomB to roomA so openingB faces openingA across wall thickness.
     */
    fun joinRoomByDoorway(
        roomA: Room,
        wallAId: String,
        openingAId: String,
        roomB: Room,
        wallBId: String,
        openingBId: String
    ): Room {
        val (midA, normalA, thicknessA) = openingWorldPose(roomA, wallAId, openingAId) ?: return roomB
        val (midBLocal, normalBLocal, thicknessB) = openingLocalPose(roomB, wallBId, openingBId) ?: return roomB

        val targetNormalB = Vec2(-normalA.x, -normalA.y)
        val angleA = atan2(targetNormalB.y, targetNormalB.x)
        val angleB = atan2(normalBLocal.y, normalBLocal.x)
        val rot = angleA - angleB

        val sep = (thicknessA + thicknessB) * 0.5
        val desiredMidB = Vec2(midA.x + normalA.x * sep, midA.y + normalA.y * sep)
        val rotatedB = Vec2(
            midBLocal.x * cos(rot) - midBLocal.y * sin(rot),
            midBLocal.x * sin(rot) + midBLocal.y * cos(rot)
        )
        return roomB.copy(
            transform = Transform2D(
                tx = desiredMidB.x - rotatedB.x,
                ty = desiredMidB.y - rotatedB.y,
                rotationRad = rot
            )
        )
    }

    private fun openingLocalPose(room: Room, wallId: String, openingId: String): Triple<Vec2, Vec2, Double>? {
        val wall = room.walls.firstOrNull { it.id == wallId } ?: return null
        val op = wall.openings.firstOrNull { it.id == openingId } ?: return null
        val vMap = room.vertices.associateBy { it.id }
        val a = vMap[wall.startVertexId] ?: return null
        val b = vMap[wall.endVertexId] ?: return null
        val dx = b.x - a.x
        val dy = b.y - a.y
        val len = hypot(dx, dy).takeIf { it > 1e-4 } ?: return null
        val ux = dx / len
        val uy = dy / len
        val midOffset = op.offsetM + op.widthM * 0.5
        val mid = Vec2(a.x + ux * midOffset, a.y + uy * midOffset)

        // Ensure normal points outward based on polygon winding
        val cw = signedArea(room.vertices.map { Vec2(it.x, it.y) }) >= 0
        val normal = if (cw) Vec2(uy, -ux) else Vec2(-uy, ux)
        return Triple(mid, normal, wall.thicknessM)
    }

    private fun openingWorldPose(room: Room, wallId: String, openingId: String): Triple<Vec2, Vec2, Double>? {
        val (midLocal, normLocal, thick) = openingLocalPose(room, wallId, openingId) ?: return null
        val midWorld = transformPoint(midLocal, room.transform)
        val c = cos(room.transform.rotationRad)
        val s = sin(room.transform.rotationRad)
        val normWorld = Vec2(normLocal.x * c - normLocal.y * s, normLocal.x * s + normLocal.y * c)
        return Triple(midWorld, normWorld, thick)
    }

    /**
     * Detects overlapping room footprints in world level space (ignoring shared wall edge touch).
     */
    fun detectOverlappingRooms(rooms: List<Room>): List<RoomOverlap> {
        val overlaps = mutableListOf<RoomOverlap>()
        val polys = rooms.map { room -> room to shrinkPolygon(roomToWorldPolygon(room), 0.03) }
        for (i in polys.indices) {
            for (j in i + 1 until polys.size) {
                val (rA, pA) = polys[i]
                val (rB, pB) = polys[j]
                if (pA.size < 3 || pB.size < 3) continue
                if (polygonsOverlap(pA, pB)) {
                    overlaps.add(RoomOverlap(rA.id, rA.name, rB.id, rB.name))
                }
            }
        }
        return overlaps
    }

    private fun shrinkPolygon(poly: List<Vec2>, insetM: Double): List<Vec2> {
        if (poly.size < 3) return poly
        val cx = poly.map { it.x }.average()
        val cy = poly.map { it.y }.average()
        return poly.map { p ->
            val dx = p.x - cx
            val dy = p.y - cy
            val len = hypot(dx, dy)
            if (len <= insetM * 2) p else Vec2(p.x - (dx / len) * insetM, p.y - (dy / len) * insetM)
        }
    }

    fun polygonsOverlap(a: List<Vec2>, b: List<Vec2>): Boolean {
        // Quick AABB reject
        val minAx = a.minOf { it.x }; val maxAx = a.maxOf { it.x }
        val minAy = a.minOf { it.y }; val maxAy = a.maxOf { it.y }
        val minBx = b.minOf { it.x }; val maxBx = b.maxOf { it.x }
        val minBy = b.minOf { it.y }; val maxBy = b.maxOf { it.y }
        if (maxAx < minBx || maxBx < minAx || maxAy < minBy || maxBy < minAy) return false

        // Edge intersections
        for (i in a.indices) {
            for (j in b.indices) {
                if (segmentsIntersectStrict(a[i], a[(i + 1) % a.size], b[j], b[(j + 1) % b.size])) {
                    return true
                }
            }
        }
        // One inside the other
        if (pointInPolygon(a.first(), b) || pointInPolygon(b.first(), a)) return true
        return false
    }

    fun pointInPolygon(p: Vec2, poly: List<Vec2>): Boolean {
        var inside = false
        var j = poly.lastIndex
        for (i in poly.indices) {
            val xi = poly[i].x; val yi = poly[i].y
            val xj = poly[j].x; val yj = poly[j].y
            val intersect = ((yi > p.y) != (yj > p.y)) &&
                (p.x < (xj - xi) * (p.y - yi) / ((yj - yi).takeIf { abs(it) > 1e-9 } ?: 1e-9) + xi)
            if (intersect) inside = !inside
            j = i
        }
        return inside
    }

    private fun segmentsIntersectStrict(a: Vec2, b: Vec2, c: Vec2, d: Vec2): Boolean {
        fun orient(p: Vec2, q: Vec2, r: Vec2) = (q.x - p.x) * (r.y - p.y) - (q.y - p.y) * (r.x - p.x)
        val o1 = orient(a, b, c)
        val o2 = orient(a, b, d)
        val o3 = orient(c, d, a)
        val o4 = orient(c, d, b)
        return (o1 > 1e-6 && o2 < -1e-6 || o1 < -1e-6 && o2 > 1e-6) &&
            (o3 > 1e-6 && o4 < -1e-6 || o3 < -1e-6 && o4 > 1e-6)
    }

    fun snapToExistingPointsOrRightAngle(
        candidate: Vec2,
        existing: List<Vec2>,
        snapRadiusM: Double = 0.14
    ): Pair<Vec2, String?> {
        // 1. Snap to existing corner
        for (pt in existing) {
            if (distance2D(candidate, pt) <= snapRadiusM) {
                return pt to "corner"
            }
        }
        // 2. Snap to right angle from previous point
        val prev = existing.lastOrNull() ?: return candidate to null
        val dx = candidate.x - prev.x
        val dy = candidate.y - prev.y
        if (hypot(dx, dy) > 0.2) {
            val angle = atan2(dy, dx)
            val snapAngle = Math.round(angle / (PI / 2.0)) * (PI / 2.0)
            if (abs(angle - snapAngle) < Math.toRadians(6.0)) {
                val len = hypot(dx, dy)
                return Vec2(prev.x + cos(snapAngle) * len, prev.y + sin(snapAngle) * len) to "right angle"
            }
        }
        return candidate to null
    }
}
