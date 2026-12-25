package com.example.roomtape.ar.arcore

import com.example.roomtape.ar.api.AimSample
import com.example.roomtape.ar.api.AnchorId
import com.example.roomtape.ar.api.ArEngine
import com.example.roomtape.ar.api.ArTelemetry
import com.example.roomtape.ar.api.CaptureError
import com.example.roomtape.ar.api.CaptureResult
import com.example.roomtape.ar.api.HitSource
import com.example.roomtape.ar.api.TrackingStatus
import com.example.roomtape.core.model.Quality
import com.example.roomtape.core.model.Vec3
import com.example.roomtape.core.model.newId
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Developer / test-only ArEngine returning scripted floor points on emulators or unit tests.
 * NEVER instantiate or fall back to this in release builds.
 */
class FakeArEngine(
    private val scriptedPoints: MutableList<Vec3> = ArrayDeque<Vec3>().toMutableList(),
    initialTracking: TrackingStatus = TrackingStatus.GOOD
) : ArEngine {

    override val isSimulated: Boolean = true

    private val _tracking = MutableStateFlow(initialTracking)
    override val tracking: StateFlow<TrackingStatus> = _tracking.asStateFlow()

    private val _aim = MutableStateFlow<AimSample?>(null)
    override val aim: StateFlow<AimSample?> = _aim.asStateFlow()

    private val _telemetry = MutableStateFlow(
        ArTelemetry(
            tracking = initialTracking,
            planeCount = 2,
            depthEnabled = true,
            hitSource = HitSource.PLANE,
            sampleSpreadM = 0.004,
            fps = 60,
            arCoreVersion = "fake-debug",
            isSimulated = true
        )
    )
    override val telemetry: StateFlow<ArTelemetry> = _telemetry.asStateFlow()

    private val anchors = LinkedHashMap<AnchorId, Vec3>()
    private var lastNormX = 0.5f
    private var lastNormY = 0.5f

    override fun setAimNormalized(normX: Float, normY: Float) {
        lastNormX = normX.coerceIn(0f, 1f)
        lastNormY = normY.coerceIn(0f, 1f)
        val pos = scriptedPoints.firstOrNull() ?: projectDebugPoint(lastNormX, lastNormY)
        val cam = Vec3(0.0, 1.45, 0.8)
        val dir = normalize(Vec3(pos.x - cam.x, pos.y - cam.y, pos.z - cam.z))
        _aim.value = AimSample(
            position = pos,
            source = HitSource.PLANE,
            screenNormX = lastNormX,
            screenNormY = lastNormY,
            distanceFromCameraM = kotlin.math.sqrt(
                (pos.x - cam.x) * (pos.x - cam.x) +
                    (pos.y - cam.y) * (pos.y - cam.y) +
                    (pos.z - cam.z) * (pos.z - cam.z)
            ),
            cameraOrigin = cam,
            aimDirection = dir,
            spreadMetres = 0.004,
            quality = Quality.GOOD
        )
    }

    override suspend fun capturePoint(normX: Float, normY: Float): CaptureResult {
        if (!_tracking.value.isUsable) {
            return CaptureResult.Failure(
                if (_tracking.value == TrackingStatus.TOO_DARK) CaptureError.TOO_DARK else CaptureError.TRACKING_LOST
            )
        }
        delay(60)
        val pos = if (scriptedPoints.isNotEmpty()) {
            scriptedPoints.removeAt(0)
        } else {
            projectDebugPoint(normX, normY)
        }
        val id = AnchorId(newId("fake_a"))
        anchors[id] = pos
        setAimNormalized(normX, normY)
        return CaptureResult.Success(
            anchor = id,
            position = pos,
            source = HitSource.PLANE,
            spreadMetres = 0.004,
            quality = Quality.GOOD
        )
    }

    fun setTrackingStatus(status: TrackingStatus) {
        _tracking.value = status
        _telemetry.value = _telemetry.value.copy(tracking = status)
    }

    fun enqueueScriptedPoints(vararg points: Vec3) {
        scriptedPoints.addAll(points)
    }

    override fun getAnchorPosition(id: AnchorId): Vec3? = anchors[id]

    override fun release(id: AnchorId) {
        anchors.remove(id)
    }

    override fun releaseAll() {
        anchors.clear()
    }

    private fun projectDebugPoint(normX: Float, normY: Float): Vec3 {
        val x = (normX - 0.5) * 4.0
        val z = -1.2 - (1.0 - normY) * 2.8
        return Vec3(x, 0.0, z)
    }

    private fun normalize(v: Vec3): Vec3 {
        val len = kotlin.math.sqrt(v.x * v.x + v.y * v.y + v.z * v.z).coerceAtLeast(1e-6)
        return Vec3(v.x / len, v.y / len, v.z / len)
    }
}
