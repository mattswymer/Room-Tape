package com.example.roomtape.core.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.roomtape.core.model.AppSettings
import com.example.roomtape.core.model.ArInputMode
import com.example.roomtape.core.model.AreaUnit
import com.example.roomtape.core.model.InchFraction
import com.example.roomtape.core.model.LengthUnit
import com.example.roomtape.core.model.ThemeMode
import com.example.roomtape.core.model.UnitPrefs
import com.example.roomtape.core.model.VolumeUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.roomTapeDataStore by preferencesDataStore(name = "roomtape_settings")

class SettingsStore(private val context: Context) {
    private object Keys {
        val onboardingDone = booleanPreferencesKey("onboarding_done")
        val lengthUnit = stringPreferencesKey("length_unit")
        val areaUnit = stringPreferencesKey("area_unit")
        val volumeUnit = stringPreferencesKey("volume_unit")
        val inchFraction = stringPreferencesKey("inch_fraction")
        val arInputMode = stringPreferencesKey("ar_input_mode")
        val snapDefault = booleanPreferencesKey("snap_default")
        val calPromptEachSession = booleanPreferencesKey("cal_prompt_each_session")
        val themeMode = stringPreferencesKey("theme_mode")
        val debugOverlay = booleanPreferencesKey("debug_overlay")
        val reducedMotion = booleanPreferencesKey("reduced_motion")
    }

    val settingsFlow: Flow<AppSettings> = context.roomTapeDataStore.data.map { p ->
        AppSettings(
            onboardingCompleted = p[Keys.onboardingDone] ?: false,
            defaultUnits = UnitPrefs(
                lengthUnit = p[Keys.lengthUnit]?.let { runCatching { LengthUnit.valueOf(it) }.getOrNull() } ?: LengthUnit.FEET_INCHES,
                areaUnit = p[Keys.areaUnit]?.let { runCatching { AreaUnit.valueOf(it) }.getOrNull() } ?: AreaUnit.SQ_FEET,
                volumeUnit = p[Keys.volumeUnit]?.let { runCatching { VolumeUnit.valueOf(it) }.getOrNull() } ?: VolumeUnit.CU_FEET,
                inchFraction = p[Keys.inchFraction]?.let { runCatching { InchFraction.valueOf(it) }.getOrNull() } ?: InchFraction.QUARTER
            ),
            defaultArInputMode = p[Keys.arInputMode]?.let { runCatching { ArInputMode.valueOf(it) }.getOrNull() } ?: ArInputMode.CROSSHAIR,
            snapEnabledDefault = p[Keys.snapDefault] ?: true,
            showCalibrationPromptEachSession = p[Keys.calPromptEachSession] ?: true,
            themeMode = p[Keys.themeMode]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
            debugOverlayEnabled = p[Keys.debugOverlay] ?: false,
            reducedMotion = p[Keys.reducedMotion] ?: false
        )
    }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.roomTapeDataStore.edit { p ->
            val current = AppSettings(
                onboardingCompleted = p[Keys.onboardingDone] ?: false,
                defaultUnits = UnitPrefs(
                    lengthUnit = p[Keys.lengthUnit]?.let { runCatching { LengthUnit.valueOf(it) }.getOrNull() } ?: LengthUnit.FEET_INCHES,
                    areaUnit = p[Keys.areaUnit]?.let { runCatching { AreaUnit.valueOf(it) }.getOrNull() } ?: AreaUnit.SQ_FEET,
                    volumeUnit = p[Keys.volumeUnit]?.let { runCatching { VolumeUnit.valueOf(it) }.getOrNull() } ?: VolumeUnit.CU_FEET,
                    inchFraction = p[Keys.inchFraction]?.let { runCatching { InchFraction.valueOf(it) }.getOrNull() } ?: InchFraction.QUARTER
                ),
                defaultArInputMode = p[Keys.arInputMode]?.let { runCatching { ArInputMode.valueOf(it) }.getOrNull() } ?: ArInputMode.CROSSHAIR,
                snapEnabledDefault = p[Keys.snapDefault] ?: true,
                showCalibrationPromptEachSession = p[Keys.calPromptEachSession] ?: true,
                themeMode = p[Keys.themeMode]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
                debugOverlayEnabled = p[Keys.debugOverlay] ?: false,
                reducedMotion = p[Keys.reducedMotion] ?: false
            )
            val next = transform(current)
            p[Keys.onboardingDone] = next.onboardingCompleted
            p[Keys.lengthUnit] = next.defaultUnits.lengthUnit.name
            p[Keys.areaUnit] = next.defaultUnits.areaUnit.name
            p[Keys.volumeUnit] = next.defaultUnits.volumeUnit.name
            p[Keys.inchFraction] = next.defaultUnits.inchFraction.name
            p[Keys.arInputMode] = next.defaultArInputMode.name
            p[Keys.snapDefault] = next.snapEnabledDefault
            p[Keys.calPromptEachSession] = next.showCalibrationPromptEachSession
            p[Keys.themeMode] = next.themeMode.name
            p[Keys.debugOverlay] = next.debugOverlayEnabled
            p[Keys.reducedMotion] = next.reducedMotion
        }
    }
}
