package com.example.roomtape.ar.api

import com.example.roomtape.core.model.Quality
import com.example.roomtape.core.model.Vec3
import kotlinx.coroutines.flow.StateFlow

data class AnchorId(val value: String)

enum class HitSource(val label: String, val quality: Quality) {
    SNAP("Snap", Quality.GOOD),
    PLANE("Plane", Quality.GOOD),
    DEPTH("Depth", Quality.FAIR),
    FEATURE("Feature", Quality.POOR)
}

enum class TrackingStatus(val label: String, val isUsable: Boolean, val guidance: String) {
    UNAVAILABLE("AR unavailable", false, "This device does not support ARCore. Use Draw or Type dimensions instead."),
    NEEDS_INSTALL("ARCore needed", false, "Install or update Google Play Services for AR to measure with the camera."),
    INITIALIZING("Starting camera", false, "Hold steady while the camera starts…"),
    SEARCHING("Finding surfaces", false, "Move your phone slowly side to side over the floor."),
    TOO_DARK("Too dark", false, "Too dark — turn on a light for better tracking."),
    EXCESSIVE_MOTION("Moving too fast", false, "Slow down so tracking can lock on."),
    TRACKING_LOST("Tracking lost", false, "Aim back at an area you already scanned."),
    FAIR("Fair tracking", true, "Aim clearly at a corner or textured surface."),
    GOOD("Good tracking", true, "Ready to lock points.")
}

enum class CaptureError(val message: String) {
    TRACKING_LOST("Tracking was lost. Aim back at a scanned area and try again."),
    NO_SURFACE("No surface found there. Aim at a floor, wall, or textured edge."),
    TOO_DARK("Too dark to measure reliably. Turn on a light and retry."),
    UNSTABLE("Reading jumped around. Hold your phone steadier and try again."),
    DEPTH_UNAVAILABLE("Depth isn't available here. Move closer to a textured surface."),
    AR_UNAVAILABLE("AR tracking isn't available on this device.")
}

data class AimSample(
    val position: Vec3,
    val source: HitSource,
    val screenNormX: Float,
    val screenNormY: Float,
    val distanceFromCameraM: Double,
    val cameraOrigin: Vec3,
    val aimDirection: Vec3,
    val spreadMetres: Double = 0.0,
    val quality: Quality = source.quality
)

data class ArTelemetry(
    val tracking: TrackingStatus = TrackingStatus.INITIALIZING,
    val planeCount: Int = 0,
    val depthEnabled: Boolean = false,
    val hitSource: HitSource? = null,
    val sampleSpreadM: Double = 0.0,
    val fps: Int = 0,
    val arCoreVersion: String = "unavailable",
    val isSimulated: Boolean = false
)

sealed interface CaptureResult {
    data class Success(
        val anchor: AnchorId,
        val position: Vec3,
        val source: HitSource,
        val spreadMetres: Double,
        val quality: Quality
    ) : CaptureResult

    data class Failure(val reason: CaptureError) : CaptureResult
}

enum class ArAvailability {
    READY,
    NEEDS_INSTALL_OR_UPDATE,
    UNSUPPORTED
}

/**
 * Pure Kotlin boundary between RoomTape UI/features and the ARCore renderer.
 */
interface ArEngine {
    val isSimulated: Boolean
    val tracking: StateFlow<TrackingStatus>
    val aim: StateFlow<AimSample?>
    val telemetry: StateFlow<ArTelemetry>

    /** Update where the user is aiming in normalized screen coordinates [0..1]. */
    fun setAimNormalized(normX: Float, normY: Float)

    /** Capture a stabilized point (10–20 frame median sampling on real ARCore). */
    suspend fun capturePoint(normX: Float = 0.5f, normY: Float = 0.5f): CaptureResult

    /** Re-read live position of a refined anchor if ARCore adjusted it. */
    fun getAnchorPosition(id: AnchorId): Vec3?

    fun release(id: AnchorId)
    fun releaseAll()
}
