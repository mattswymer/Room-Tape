package com.example.roomtape.ar.arcore

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.os.Build
import android.view.Display
import android.view.Surface
import android.hardware.display.DisplayManager
import com.example.roomtape.ar.api.AimSample
import com.example.roomtape.ar.api.AnchorId
import com.example.roomtape.ar.api.ArAvailability
import com.example.roomtape.ar.api.ArEngine
import com.example.roomtape.ar.api.ArTelemetry
import com.example.roomtape.ar.api.CaptureError
import com.example.roomtape.ar.api.CaptureResult
import com.example.roomtape.ar.api.HitSource
import com.example.roomtape.ar.api.TrackingStatus
import com.example.roomtape.core.diagnostics.DiagnosticsLogger
import com.example.roomtape.core.geometry.RoomTapeGeometry
import com.example.roomtape.core.model.Quality
import com.example.roomtape.core.model.Vec3
import com.example.roomtape.core.model.newId
import com.google.ar.core.Anchor
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.DepthPoint
import com.google.ar.core.Frame
import com.google.ar.core.Plane
import com.google.ar.core.Point
import com.google.ar.core.Session
import com.google.ar.core.TrackingFailureReason
import com.google.ar.core.TrackingState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.ConcurrentHashMap
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.sqrt

/**
 * Checks ARCore package installation safely BEFORE invoking ArCoreApk.checkAvailability
 * so unprovisioned devices and emulators never trigger Play Store InstallService bind errors.
 */
object ArCoreAvailabilityHelper {
    private const val ARCORE_PKG = "com.google.ar.core"

    fun getInstalledVersion(context: Context): String? = try {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(ARCORE_PKG, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(ARCORE_PKG, 0)
        }
        info.versionName ?: info.longVersionCode.toString()
    } catch (_: Exception) {
        null
    }

    fun checkAvailability(context: Context): ArAvailability {
        val installed = getInstalledVersion(context)
        if (installed == null) {
            return ArAvailability.UNSUPPORTED
        }
        return try {
            when (ArCoreApk.getInstance().checkAvailability(context)) {
                ArCoreApk.Availability.SUPPORTED_INSTALLED -> ArAvailability.READY
                ArCoreApk.Availability.SUPPORTED_APK_TOO_OLD,
                ArCoreApk.Availability.SUPPORTED_NOT_INSTALLED -> ArAvailability.NEEDS_INSTALL_OR_UPDATE
                else -> ArAvailability.UNSUPPORTED
            }
        } catch (t: Throwable) {
            DiagnosticsLogger.log("AR", "ARCore availability check failed: ${t.message}")
            ArAvailability.UNSUPPORTED
        }
    }
}

/**
 * Production ArEngine backed directly by ARCore 1.57.0 + OpenGL ES GLSurfaceView camera renderer.
 * - Depth mode is configured ONCE at session creation (never switched mid-session).
 * - Never uses Instant Placement for measurements.
 * - Hit priority: Plane -> DepthPoint -> Feature Point.
 * - Captures 12-frame median position and reports spread.
 * - Releases/closes images cleanly and pauses when off screen.
 */
class RealArCoreEngine(
    private val activity: Activity
) : ArEngine, GLSurfaceView.Renderer {

    override val isSimulated: Boolean = false
    private val arCoreVersion = ArCoreAvailabilityHelper.getInstalledVersion(activity) ?: "not-installed"

    private val _tracking = MutableStateFlow(TrackingStatus.INITIALIZING)
    override val tracking: StateFlow<TrackingStatus> = _tracking.asStateFlow()

    private val _aim = MutableStateFlow<AimSample?>(null)
    override val aim: StateFlow<AimSample?> = _aim.asStateFlow()

    private val _telemetry = MutableStateFlow(
        ArTelemetry(
            tracking = TrackingStatus.INITIALIZING,
            arCoreVersion = arCoreVersion,
            isSimulated = false
        )
    )
    override val telemetry: StateFlow<ArTelemetry> = _telemetry.asStateFlow()

    private var session: Session? = null
    private var depthEnabled = false
    private var surfaceWidth = 1
    private var surfaceHeight = 1
    private var cameraTextureId = -1
    private var backgroundRenderer: CameraBackgroundRenderer? = null

    private val anchors = ConcurrentHashMap<AnchorId, Anchor>()

    @Volatile
    private var aimNormX = 0.5f

    @Volatile
    private var aimNormY = 0.5f

    private var lastAimEmitMs = 0L
    private var fpsFrameCount = 0
    private var fpsWindowStartMs = System.currentTimeMillis()
    private var currentFps = 0
    private var lastPlaneCountUpdateMs = 0L
    private var cachedTrackedPlaneCount = 0

    private class PendingCapture(
        val normX: Float,
        val normY: Float,
        val targetSamples: Int = 12,
        val maxWaitFrames: Int = 24,
        val samples: MutableList<Pair<Vec3, HitSource>> = mutableListOf(),
        var framesSeen: Int = 0,
        val deferred: CompletableDeferred<CaptureResult> = CompletableDeferred()
    )

    @Volatile
    private var pendingCapture: PendingCapture? = null

    private val maxAcceptableSpreadM = 0.06 // 6 cm stability threshold

    fun createSession(): Boolean {
        if (session != null) return true
        if (ArCoreAvailabilityHelper.checkAvailability(activity) != ArAvailability.READY) {
            _tracking.value = TrackingStatus.UNAVAILABLE
            _telemetry.value = _telemetry.value.copy(tracking = TrackingStatus.UNAVAILABLE)
            return false
        }
        return try {
            val newSession = Session(activity)
            val config = Config(newSession)
            // Configure Depth ONCE at creation to avoid mid-session ARCore crashes
            depthEnabled = if (newSession.isDepthModeSupported(Config.DepthMode.AUTOMATIC)) {
                config.depthMode = Config.DepthMode.AUTOMATIC
                true
            } else {
                config.depthMode = Config.DepthMode.DISABLED
                false
            }
            // Explicitly keep Instant Placement disabled — never guess distances!
            config.instantPlacementMode = Config.InstantPlacementMode.DISABLED
            config.focusMode = Config.FocusMode.AUTO
            config.planeFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL
            config.lightEstimationMode = Config.LightEstimationMode.ENVIRONMENTAL_HDR
            newSession.configure(config)
            session = newSession
            _tracking.value = TrackingStatus.SEARCHING
            DiagnosticsLogger.log("AR", "ARCore 1.57 session created (depthEnabled=$depthEnabled)")
            true
        } catch (t: Throwable) {
            DiagnosticsLogger.log("AR", "Failed creating ARCore session: ${t.message}")
            _tracking.value = TrackingStatus.UNAVAILABLE
            _telemetry.value = _telemetry.value.copy(tracking = TrackingStatus.UNAVAILABLE)
            false
        }
    }

    fun resume() {
        try {
            if (session == null) createSession()
            session?.resume()
            DiagnosticsLogger.log("AR", "ARCore session resumed")
        } catch (t: Throwable) {
            DiagnosticsLogger.log("AR", "Resume failed: ${t.message}")
            _tracking.value = TrackingStatus.UNAVAILABLE
        }
    }

    fun pause() {
        try {
            session?.pause()
            DiagnosticsLogger.log("AR", "ARCore session paused")
        } catch (t: Throwable) {
            DiagnosticsLogger.log("AR", "Pause failed: ${t.message}")
        }
    }

    fun destroy() {
        releaseAll()
        try {
            session?.close()
        } catch (t: Throwable) {
            DiagnosticsLogger.log("AR", "Close failed: ${t.message}")
        }
        session = null
    }

    override fun setAimNormalized(normX: Float, normY: Float) {
        aimNormX = normX.coerceIn(0f, 1f)
        aimNormY = normY.coerceIn(0f, 1f)
    }

    override suspend fun capturePoint(normX: Float, normY: Float): CaptureResult {
        if (session == null || _tracking.value == TrackingStatus.UNAVAILABLE) {
            return CaptureResult.Failure(CaptureError.AR_UNAVAILABLE)
        }
        if (_tracking.value == TrackingStatus.TOO_DARK) {
            return CaptureResult.Failure(CaptureError.TOO_DARK)
        }
        if (!_tracking.value.isUsable) {
            return CaptureResult.Failure(CaptureError.TRACKING_LOST)
        }
        val req = PendingCapture(normX = normX, normY = normY)
        pendingCapture = req
        return withTimeoutOrNull(2500L) {
            req.deferred.await()
        } ?: run {
            if (pendingCapture === req) pendingCapture = null
            CaptureResult.Failure(CaptureError.NO_SURFACE)
        }
    }

    override fun getAnchorPosition(id: AnchorId): Vec3? {
        val anchor = anchors[id] ?: return null
        return if (anchor.trackingState == TrackingState.TRACKING) {
            val p = anchor.pose
            Vec3(p.tx().toDouble(), p.ty().toDouble(), p.tz().toDouble())
        } else null
    }

    override fun release(id: AnchorId) {
        anchors.remove(id)?.detach()
    }

    override fun releaseAll() {
        anchors.values.forEach { runCatching { it.detach() } }
        anchors.clear()
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.05f, 0.07f, 0.08f, 1f)
        val renderer = CameraBackgroundRenderer()
        cameraTextureId = renderer.createOnGlThread()
        backgroundRenderer = renderer
        session?.setCameraTextureName(cameraTextureId)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        surfaceWidth = width.coerceAtLeast(1)
        surfaceHeight = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight)
        val dm = activity.getSystemService(DisplayManager::class.java)
        val rotation = dm?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
        session?.setDisplayGeometry(rotation, surfaceWidth, surfaceHeight)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        val s = session ?: return
        try {
            if (cameraTextureId != -1) s.setCameraTextureName(cameraTextureId)
            val frame = s.update()
            backgroundRenderer?.draw(frame)

            // Update FPS once per second
            fpsFrameCount++
            val now = System.currentTimeMillis()
            if (now - fpsWindowStartMs >= 1000L) {
                currentFps = fpsFrameCount
                fpsFrameCount = 0
                fpsWindowStartMs = now
            }

            // Update tracking status
            // Plane enumeration allocates and can be expensive; tracking status only
            // needs a fresh count a few times per second, not on every render frame.
            if (now - lastPlaneCountUpdateMs >= 250L) {
                cachedTrackedPlaneCount = s.getAllTrackables(Plane::class.java)
                    .count { it.trackingState == TrackingState.TRACKING }
                lastPlaneCountUpdateMs = now
            }
            val planes = cachedTrackedPlaneCount
            val newStatus = when (frame.camera.trackingState) {
                TrackingState.TRACKING -> if (planes > 0) TrackingStatus.GOOD else TrackingStatus.FAIR
                TrackingState.PAUSED -> when (frame.camera.trackingFailureReason) {
                    TrackingFailureReason.INSUFFICIENT_LIGHT -> TrackingStatus.TOO_DARK
                    TrackingFailureReason.EXCESSIVE_MOTION -> TrackingStatus.EXCESSIVE_MOTION
                    else -> TrackingStatus.TRACKING_LOST
                }
                TrackingState.STOPPED -> TrackingStatus.SEARCHING
            }
            if (_tracking.value != newStatus) {
                _tracking.value = newStatus
                DiagnosticsLogger.log("AR", "Tracking -> ${newStatus.name} (planes=$planes)")
            }

            // Throttle live aim updates to ~12 Hz to save CPU/battery
            if (now - lastAimEmitMs >= 80L) {
                lastAimEmitMs = now
                val sample = performSingleHit(frame, aimNormX, aimNormY)
                _aim.value = sample
                _telemetry.value = ArTelemetry(
                    tracking = newStatus,
                    planeCount = planes,
                    depthEnabled = depthEnabled,
                    hitSource = sample?.source,
                    sampleSpreadM = sample?.spreadMetres ?: 0.0,
                    fps = currentFps,
                    arCoreVersion = arCoreVersion,
                    isSimulated = false
                )
            }

            // Process multi-frame median capture request on GL thread
            pendingCapture?.let { req ->
                req.framesSeen++
                val hit = performSingleHit(frame, req.normX, req.normY)
                if (hit != null) {
                    req.samples.add(hit.position to hit.source)
                }
                if (req.samples.size >= req.targetSamples || req.framesSeen >= req.maxWaitFrames) {
                    pendingCapture = null
                    if (req.samples.isEmpty()) {
                        req.deferred.complete(CaptureResult.Failure(CaptureError.NO_SURFACE))
                    } else {
                        val (medPos, spread) = RoomTapeGeometry.medianVec3(req.samples.map { it.first })
                        val bestSource = req.samples.minByOrNull { it.second.ordinal }?.second ?: HitSource.FEATURE
                        if (spread > maxAcceptableSpreadM && req.samples.size >= 4) {
                            DiagnosticsLogger.log("AR", "Capture rejected unstable spread=${"%.3f".format(spread)}m")
                            req.deferred.complete(CaptureResult.Failure(CaptureError.UNSTABLE))
                        } else {
                            // Attach ARCore anchor at median pose so ARCore can refine it
                            val id = AnchorId(newId("a"))
                            try {
                                val pose = com.google.ar.core.Pose.makeTranslation(
                                    medPos.x.toFloat(),
                                    medPos.y.toFloat(),
                                    medPos.z.toFloat()
                                )
                                anchors[id] = s.createAnchor(pose)
                            } catch (_: Throwable) {
                                // Proceed with frozen median pose even if anchor limit reached
                            }
                            DiagnosticsLogger.log(
                                "AR",
                                "Point accepted source=${bestSource.name} n=${req.samples.size} spread=${"%.4f".format(spread)}m"
                            )
                            req.deferred.complete(
                                CaptureResult.Success(
                                    anchor = id,
                                    position = medPos,
                                    source = bestSource,
                                    spreadMetres = spread,
                                    quality = if (spread > 0.03) Quality.FAIR else bestSource.quality
                                )
                            )
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            DiagnosticsLogger.log("AR", "Frame error: ${t.message}")
        }
    }

    /**
     * Hit priority: Plane -> DepthPoint -> Feature Point.
     * NEVER uses InstantPlacementPoint.
     */
    private fun performSingleHit(frame: Frame, normX: Float, normY: Float): AimSample? {
        if (frame.camera.trackingState != TrackingState.TRACKING) return null
        val px = normX * surfaceWidth
        val py = normY * surfaceHeight
        val hits = frame.hitTest(px, py)
        var chosenPose: com.google.ar.core.Pose? = null
        var chosenSource: HitSource? = null

        for (h in hits) {
            val t = h.trackable
            if (t is Plane && t.isPoseInPolygon(h.hitPose)) {
                chosenPose = h.hitPose
                chosenSource = HitSource.PLANE
                break
            }
        }
        if (chosenPose == null) {
            for (h in hits) {
                if (h.trackable is DepthPoint) {
                    chosenPose = h.hitPose
                    chosenSource = HitSource.DEPTH
                    break
                }
            }
        }
        if (chosenPose == null) {
            for (h in hits) {
                val t = h.trackable
                if (t is Point && t.orientationMode == Point.OrientationMode.ESTIMATED_SURFACE_NORMAL) {
                    chosenPose = h.hitPose
                    chosenSource = HitSource.FEATURE
                    break
                }
            }
        }
        val pose = chosenPose ?: return null
        val source = chosenSource ?: return null

        val camPose = frame.camera.pose
        val camPos = Vec3(camPose.tx().toDouble(), camPose.ty().toDouble(), camPose.tz().toDouble())
        val hitPos = Vec3(pose.tx().toDouble(), pose.ty().toDouble(), pose.tz().toDouble())
        val dx = hitPos.x - camPos.x
        val dy = hitPos.y - camPos.y
        val dz = hitPos.z - camPos.z
        val dist = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-6)

        return AimSample(
            position = hitPos,
            source = source,
            screenNormX = normX,
            screenNormY = normY,
            distanceFromCameraM = dist,
            cameraOrigin = camPos,
            aimDirection = Vec3(dx / dist, dy / dist, dz / dist),
            quality = when {
                dist > 5.0 -> Quality.POOR
                dist > 3.5 && source != HitSource.PLANE -> Quality.FAIR
                else -> source.quality
            }
        )
    }
}

/**
 * Minimal OpenGL ES 2.0 renderer for ARCore's external camera texture.
 */
private class CameraBackgroundRenderer {
    private var textureId = -1
    private var program = -1
    private var positionAttrib = -1
    private var texCoordAttrib = -1
    private val quadCoords: FloatBuffer = createFloatBuffer(
        floatArrayOf(-1f, -1f, -1f, 1f, 1f, -1f, 1f, 1f)
    )
    private val quadTexCoordsTransformed: FloatBuffer = createFloatBuffer(FloatArray(8))
    private var texCoordsInitialized = false

    fun createOnGlThread(): Int {
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        textureId = textures[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)

        val vs = compileShader(
            GLES20.GL_VERTEX_SHADER,
            """
            attribute vec4 a_Position;
            attribute vec2 a_TexCoord;
            varying vec2 v_TexCoord;
            void main() {
                gl_Position = a_Position;
                v_TexCoord = a_TexCoord;
            }
            """.trimIndent()
        )
        val fs = compileShader(
            GLES20.GL_FRAGMENT_SHADER,
            """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            varying vec2 v_TexCoord;
            uniform samplerExternalOES sTexture;
            void main() {
                gl_FragColor = texture2D(sTexture, v_TexCoord);
            }
            """.trimIndent()
        )
        program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vs)
        GLES20.glAttachShader(program, fs)
        GLES20.glLinkProgram(program)
        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
            DiagnosticsLogger.log("GL", "Camera background shader link failed: ${GLES20.glGetProgramInfoLog(program)}")
            GLES20.glDeleteProgram(program)
            program = -1
            return textureId
        }
        positionAttrib = GLES20.glGetAttribLocation(program, "a_Position")
        texCoordAttrib = GLES20.glGetAttribLocation(program, "a_TexCoord")
        if (positionAttrib < 0 || texCoordAttrib < 0) {
            DiagnosticsLogger.log("GL", "Camera background shader attributes unavailable (position=$positionAttrib, texCoord=$texCoordAttrib)")
            GLES20.glDeleteProgram(program)
            program = -1
        }
        return textureId
    }

    fun draw(frame: Frame) {
        if (program < 0 || positionAttrib < 0 || texCoordAttrib < 0) return
        if (frame.hasDisplayGeometryChanged() || !texCoordsInitialized) {
            val ndc = createFloatBuffer(floatArrayOf(-1f, -1f, -1f, 1f, 1f, -1f, 1f, 1f))
            frame.transformCoordinates2d(
                com.google.ar.core.Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES,
                ndc,
                com.google.ar.core.Coordinates2d.TEXTURE_NORMALIZED,
                quadTexCoordsTransformed
            )
            texCoordsInitialized = true
        }
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(false)
        GLES20.glUseProgram(program)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)

        quadCoords.position(0)
        quadTexCoordsTransformed.position(0)
        GLES20.glVertexAttribPointer(positionAttrib, 2, GLES20.GL_FLOAT, false, 0, quadCoords)
        GLES20.glVertexAttribPointer(texCoordAttrib, 2, GLES20.GL_FLOAT, false, 0, quadTexCoordsTransformed)
        GLES20.glEnableVertexAttribArray(positionAttrib)
        GLES20.glEnableVertexAttribArray(texCoordAttrib)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(positionAttrib)
        GLES20.glDisableVertexAttribArray(texCoordAttrib)
        GLES20.glDepthMask(true)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    private fun compileShader(type: Int, code: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, code)
        GLES20.glCompileShader(shader)
        val compileStatus = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compileStatus, 0)
        if (compileStatus[0] == 0) {
            DiagnosticsLogger.log("GL", "Camera background shader compile failed: ${GLES20.glGetShaderInfoLog(shader)}")
        }
        return shader
    }

    private fun createFloatBuffer(data: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(data)
            position(0)
        }
}
