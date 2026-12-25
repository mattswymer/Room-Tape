package com.example.roomtape.core.diagnostics

import android.content.Context
import android.os.Build
import com.example.roomtape.core.model.AccuracyTrialLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DiagnosticEvent(
    val timestampMs: Long,
    val tag: String,
    val message: String
) {
    fun formatLine(): String {
        val ts = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date(timestampMs))
        return "[$ts] [$tag] $message"
    }
}

object DiagnosticsLogger {
    private const val MAX_EVENTS = 250
    private val buffer = ArrayDeque<DiagnosticEvent>(MAX_EVENTS)
    private val _events = MutableStateFlow<List<DiagnosticEvent>>(emptyList())
    val events: StateFlow<List<DiagnosticEvent>> = _events.asStateFlow()

    @Synchronized
    fun log(tag: String, message: String) {
        if (buffer.size >= MAX_EVENTS) buffer.removeFirst()
        buffer.addLast(DiagnosticEvent(System.currentTimeMillis(), tag, message))
        _events.value = buffer.toList()
        android.util.Log.d("RoomTape/$tag", message)
    }

    @Synchronized
    fun clear() {
        buffer.clear()
        _events.value = emptyList()
    }

    fun buildBundleText(
        context: Context,
        arCoreVersion: String,
        trials: List<AccuracyTrialLog>,
        activeProjectJson: String? = null
    ): String = buildString {
        appendLine("=== RoomTape Debug Bundle ===")
        appendLine("Generated: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date())}")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})")
        appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        appendLine("ARCore Package Version: $arCoreVersion")
        appendLine("Package: ${context.packageName}")
        appendLine()
        appendLine("--- Stage 0 Accuracy Trials (${trials.size}) ---")
        if (trials.isEmpty()) {
            appendLine("(none recorded)")
        } else {
            appendLine("time,tape_m,ar_m,error_pct,source,mode,spread_m,calibrated,note")
            trials.forEach { t ->
                appendLine(
                    "${t.timestamp},${"%.4f".format(Locale.US, t.tapeTruthM)}," +
                        "${"%.4f".format(Locale.US, t.arMeasuredM)}," +
                        "${"%.2f".format(Locale.US, t.errorPercent)}," +
                        "${t.hitSource},${t.inputMode.name}," +
                        "${"%.4f".format(Locale.US, t.spreadM)},${t.calibrated},\"${t.note.replace("\"", "'")}\""
                )
            }
        }
        appendLine()
        appendLine("--- Recent Structured Logs (${_events.value.size}) ---")
        _events.value.forEach { appendLine(it.formatLine()) }
        if (!activeProjectJson.isNullOrBlank()) {
            appendLine()
            appendLine("--- Active Project JSON ---")
            appendLine(activeProjectJson)
        }
    }

    fun writeDebugBundleFile(
        context: Context,
        arCoreVersion: String,
        trials: List<AccuracyTrialLog>,
        activeProjectJson: String? = null
    ): File {
        val dir = File(context.cacheDir, "debug").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(dir, "roomtape_debug_$stamp.txt")
        file.writeText(buildBundleText(context, arCoreVersion, trials, activeProjectJson))
        return file
    }

    fun writeTrialsCsvFile(context: Context, trials: List<AccuracyTrialLog>): File {
        val dir = File(context.cacheDir, "debug").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(dir, "roomtape_accuracy_trials_$stamp.csv")
        val content = buildString {
            appendLine("timestamp,tape_truth_m,ar_measured_m,error_percent,hit_source,input_mode,spread_m,calibrated,note")
            trials.forEach { t ->
                appendLine(
                    "${t.timestamp},${"%.4f".format(Locale.US, t.tapeTruthM)}," +
                        "${"%.4f".format(Locale.US, t.arMeasuredM)}," +
                        "${"%.2f".format(Locale.US, t.errorPercent)}," +
                        "${t.hitSource},${t.inputMode.name}," +
                        "${"%.4f".format(Locale.US, t.spreadM)},${t.calibrated},\"${t.note.replace("\"", "'")}\""
                )
            }
        }
        file.writeText(content)
        return file
    }
}
