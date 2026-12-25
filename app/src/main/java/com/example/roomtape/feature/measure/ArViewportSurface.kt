package com.example.roomtape.feature.measure

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.opengl.GLSurfaceView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.BuildConfig
import com.example.roomtape.ar.api.ArAvailability
import com.example.roomtape.ar.api.ArEngine
import com.example.roomtape.ar.arcore.ArCoreAvailabilityHelper
import com.example.roomtape.ar.arcore.FakeArEngine
import com.example.roomtape.ar.arcore.RealArCoreEngine
import com.example.ui.theme.RtCautionAmber
import com.example.ui.theme.RtHudBorder
import com.example.ui.theme.RtHudSurfaceStrong
import com.example.ui.theme.RtHudText
import com.example.ui.theme.RtTealDark
import kotlin.math.roundToInt

/**
 * Holds a live ArEngine tied cleanly to the host Activity lifecycle.
 * - Release builds NEVER instantiate FakeArEngine.
 * - Debug builds fall back to FakeArEngine ONLY when physical ARCore isn't available,
 *   always clearly labelled on screen.
 */
@Composable
fun rememberManagedArEngine(): Pair<ArEngine?, ArAvailability> {
    val context = LocalContext.current
    val activity = context as? Activity
    val availability = remember(context) { ArCoreAvailabilityHelper.checkAvailability(context) }

    val engine = remember(availability, activity) {
        when {
            availability == ArAvailability.READY && activity != null -> RealArCoreEngine(activity)
            BuildConfig.DEBUG -> FakeArEngine()
            else -> null
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(engine, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (engine is RealArCoreEngine) {
                when (event) {
                    Lifecycle.Event.ON_RESUME -> engine.resume()
                    Lifecycle.Event.ON_PAUSE -> engine.pause()
                    Lifecycle.Event.ON_DESTROY -> engine.destroy()
                    else -> {}
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (engine is RealArCoreEngine) {
                engine.pause()
                engine.destroy()
            } else {
                engine?.releaseAll()
            }
        }
    }
    return engine to availability
}

/**
 * Camera permission gate + live ARCore GLSurfaceView (or debug-only FakeArEngine grid).
 * Never substitutes fake readings in release builds.
 */
@Composable
fun ArCameraHost(
    engine: ArEngine?,
    availability: ArAvailability,
    modifier: Modifier = Modifier,
    onBackToManual: () -> Unit,
    overlayContent: @Composable (hasCameraPermission: Boolean) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var glSurfaceView by remember(engine) { mutableStateOf<GLSurfaceView?>(null) }

    // Keep the camera surface lifecycle paired with the host lifecycle. ARCore sessions
    // can become stale if the GL thread keeps rendering while the Activity is paused.
    DisposableEffect(lifecycleOwner, engine) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glSurfaceView?.onResume()
                Lifecycle.Event.ON_PAUSE -> glSurfaceView?.onPause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glSurfaceView?.onPause()
            glSurfaceView = null
        }
    }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
    }

    // If release build and ARCore is unavailable, show honest unavailable screen (NO FAKE READINGS!)
    if (engine == null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Default.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(48.dp))
            Spacer(Modifier.height(12.dp))
            Text(
                text = if (availability == ArAvailability.NEEDS_INSTALL_OR_UPDATE) "Google Play Services for AR needed" else "AR isn't supported on this device",
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "RoomTape never shows simulated readings in production. You can still draw rooms, type exact dimensions, edit levels, convert units, and export plans.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(20.dp))
            Button(onClick = onBackToManual) {
                Text("Back to projects & editor")
            }
        }
        return
    }

    // Ask for camera permission only when entering an AR screen (unless running debug FakeArEngine)
    if (!hasPermission && !engine.isSimulated) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Default.CameraAlt, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
            Spacer(Modifier.height(12.dp))
            Text("Camera access needed", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            Text(
                text = "RoomTape uses the camera strictly on-device for AR tracking and optional reference checks. Nothing leaves your phone unless you share it.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(20.dp))
            Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }) {
                Text("Allow camera")
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onBackToManual) {
                Text("Use manual editor instead")
            }
        }
        return
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (engine is RealArCoreEngine) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    GLSurfaceView(ctx).apply {
                        preserveEGLContextOnPause = true
                        setEGLContextClientVersion(2)
                        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
                        setRenderer(engine)
                        renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                        glSurfaceView = this
                        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                            onResume()
                        }
                    }
                }
            }
        } else {
            // Debug-only FakeArEngine visual floor plane grid (never used in release)
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFF0A0F14), Color(0xFF121C24), Color(0xFF0C141A))
                    )
                )
                val horizonY = size.height * 0.42f
                val stepY = (size.height - horizonY) / 10f
                for (i in 0..10) {
                    val y = horizonY + i * stepY
                    drawLine(Color(0x2E2DD4BF), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                }
                for (i in -6..6) {
                    val bx = size.width * 0.5f + i * (size.width * 0.14f)
                    drawLine(Color(0x2E2DD4BF), Offset(size.width * 0.5f, horizonY), Offset(bx, size.height), strokeWidth = 1.dp.toPx())
                }
            }
        }
        overlayContent(hasPermission)
    }
}

/**
 * Centre crosshair that morphs cleanly when snapped to an existing point, edge, or right angle.
 */
@Composable
fun PrecisionCrosshair(
    isSnapped: Boolean,
    snapReason: String?,
    isUsableTracking: Boolean,
    modifier: Modifier = Modifier
) {
    val ringColor = when {
        !isUsableTracking -> RtHudBorder
        isSnapped -> RtTealDark
        else -> Color.White
    }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(64.dp)) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val r = if (isSnapped) 18.dp.toPx() else 14.dp.toPx()
            drawCircle(color = ringColor, radius = r, center = c, style = Stroke(width = if (isSnapped) 3.dp.toPx() else 2.dp.toPx()))
            if (isSnapped) {
                // Diamond morph ring when snapped
                drawCircle(color = RtTealDark.copy(alpha = 0.25f), radius = 26.dp.toPx(), center = c)
            }
            // Crisp ticks
            val gap = r + 3.dp.toPx()
            val len = 8.dp.toPx()
            drawLine(ringColor, Offset(c.x - gap - len, c.y), Offset(c.x - gap, c.y), 2.dp.toPx())
            drawLine(ringColor, Offset(c.x + gap, c.y), Offset(c.x + gap + len, c.y), 2.dp.toPx())
            drawLine(ringColor, Offset(c.x, c.y - gap - len), Offset(c.x, c.y - gap), 2.dp.toPx())
            drawLine(ringColor, Offset(c.x, c.y + gap), Offset(c.x, c.y + gap + len), 2.dp.toPx())
            drawCircle(color = if (isSnapped) RtTealDark else Color.White, radius = 3.dp.toPx(), center = c)
        }
        if (isSnapped && !snapReason.isNullOrBlank()) {
            Surface(
                modifier = Modifier.offset(y = (-42).dp),
                shape = RoundedCornerShape(10.dp),
                color = RtHudSurfaceStrong,
                border = androidx.compose.foundation.BorderStroke(1.dp, RtTealDark)
            ) {
                Text(
                    text = "Snapped: $snapReason",
                    style = MaterialTheme.typography.labelSmall,
                    color = RtTealDark,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

/**
 * 2.5× Magnifier Loupe shown above finger during Tap + Magnifier adjustment.
 */
@Composable
fun TapMagnifierLoupe(
    fingerX: Float,
    fingerY: Float,
    readout: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .offset { IntOffset((fingerX - 46.dp.toPx()).roundToInt(), (fingerY - 118.dp.toPx()).roundToInt().coerceAtLeast(16)) }
            .size(92.dp)
            .clip(CircleShape)
            .background(Color(0xDD0B1014))
            .border(2.dp, RtTealDark, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            // Simulated magnified optical reticle grid
            for (d in -30..30 step 15) {
                val off = d.dp.toPx()
                drawLine(Color(0x33FFFFFF), Offset(c.x + off, 0f), Offset(c.x + off, size.height), 1.dp.toPx())
                drawLine(Color(0x33FFFFFF), Offset(0f, c.y + off), Offset(size.width, c.y + off), 1.dp.toPx())
            }
            drawLine(RtTealDark, Offset(c.x - 16.dp.toPx(), c.y), Offset(c.x + 16.dp.toPx(), c.y), 2.dp.toPx())
            drawLine(RtTealDark, Offset(c.x, c.y - 16.dp.toPx()), Offset(c.x, c.y + 16.dp.toPx()), 2.dp.toPx())
            drawCircle(RtCautionAmber, 3.5.dp.toPx(), c)
        }
        Surface(
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
            color = RtHudSurfaceStrong,
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(text = readout, style = MaterialTheme.typography.labelSmall, color = RtHudText, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
        }
    }
}
