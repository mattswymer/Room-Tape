package com.example.roomtape.core.model

import com.squareup.moshi.JsonClass
import java.util.UUID

const val CURRENT_SCHEMA_VERSION = 1

fun newId(prefix: String = "id"): String = "${prefix}_${UUID.randomUUID().toString().take(8)}"

@JsonClass(generateAdapter = true)
data class Vec2(val x: Double, val y: Double)

@JsonClass(generateAdapter = true)
data class Vec3(val x: Double, val y: Double, val z: Double)

@JsonClass(generateAdapter = true)
data class Transform2D(
    val tx: Double = 0.0,
    val ty: Double = 0.0,
    val rotationRad: Double = 0.0
)

enum class DimensionSource {
    AR_ESTIMATED,
    USER_VERIFIED,
    DERIVED
}

enum class Quality {
    GOOD,
    FAIR,
    POOR
}

@JsonClass(generateAdapter = true)
data class Dimension(
    val metres: Double,
    val source: DimensionSource = DimensionSource.AR_ESTIMATED,
    val quality: Quality = Quality.GOOD
) {
    val isVerified: Boolean get() = source == DimensionSource.USER_VERIFIED
}

enum class LengthUnit(val label: String, val shortLabel: String) {
    FEET_INCHES("Feet & Inches", "ft-in"),
    INCHES("Inches", "in"),
    DECIMAL_FEET("Decimal Feet", "ft"),
    YARDS("Yards", "yd"),
    METRES("Metres", "m"),
    CENTIMETRES("Centimetres", "cm");

    fun next(): LengthUnit = entries[(ordinal + 1) % entries.size]
}

enum class AreaUnit(val label: String, val shortLabel: String) {
    SQ_FEET("Square Feet", "sq ft"),
    SQ_YARDS("Square Yards", "sq yd"),
    SQ_METRES("Square Metres", "m²")
}

enum class VolumeUnit(val label: String, val shortLabel: String) {
    CU_FEET("Cubic Feet", "cu ft"),
    CU_YARDS("Cubic Yards", "cu yd"),
    CU_METRES("Cubic Metres", "m³")
}

enum class InchFraction(val denominator: Int, val label: String) {
    HALF(2, "½\""),
    QUARTER(4, "¼\""),
    EIGHTH(8, "⅛\""),
    SIXTEENTH(16, "1/16\"")
}

@JsonClass(generateAdapter = true)
data class UnitPrefs(
    val lengthUnit: LengthUnit = LengthUnit.FEET_INCHES,
    val areaUnit: AreaUnit = AreaUnit.SQ_FEET,
    val volumeUnit: VolumeUnit = VolumeUnit.CU_FEET,
    val inchFraction: InchFraction = InchFraction.QUARTER
)

enum class ArInputMode(val label: String) {
    CROSSHAIR("Crosshair + Lock"),
    TAP_MAGNIFIER("Tap + Magnifier")
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class OpeningType(
    val label: String,
    val isWindow: Boolean = false,
    val isOpenPassage: Boolean = false,
    val defaultWidthM: Double = 0.8128,   // 32 in
    val defaultHeightM: Double = 2.032,   // 80 in
    val defaultSillM: Double = 0.0
) {
    SINGLE_DOOR("Single Door", false, false, 0.8128, 2.032, 0.0),
    DOUBLE_DOOR("Double Door", false, false, 1.524, 2.032, 0.0),
    SLIDING_DOOR("Sliding Door", false, false, 1.8288, 2.032, 0.0),
    POCKET_DOOR("Pocket Door", false, false, 0.8128, 2.032, 0.0),
    BIFOLD_DOOR("Bifold Door", false, false, 1.2192, 2.032, 0.0),
    GARAGE_DOOR("Garage Door", false, false, 2.4384, 2.1336, 0.0),
    CASED_OPENING("Cased Opening", false, true, 1.2192, 2.0828, 0.0),
    OPEN_PASSAGE("Open Passage", false, true, 1.524, 2.4384, 0.0),
    FIXED_WINDOW("Fixed Window", true, false, 0.9144, 1.2192, 0.9144),
    SLIDING_WINDOW("Sliding Window", true, false, 1.2192, 1.0668, 0.9144),
    HUNG_WINDOW("Hung Window", true, false, 0.762, 1.3716, 0.762),
    CASEMENT_WINDOW("Casement Window", true, false, 0.6096, 1.2192, 0.9144)
}

enum class DoorSwing(val label: String) {
    IN_LEFT("Inward Left"),
    IN_RIGHT("Inward Right"),
    OUT_LEFT("Outward Left"),
    OUT_RIGHT("Outward Right"),
    NONE("None")
}

@JsonClass(generateAdapter = true)
data class Opening(
    val id: String = newId("op"),
    val type: OpeningType,
    val offsetM: Double,
    val widthM: Double = type.defaultWidthM,
    val heightM: Double = type.defaultHeightM,
    val sillM: Double = type.defaultSillM,
    val swing: DoorSwing = if (type.isWindow || type.isOpenPassage) DoorSwing.NONE else DoorSwing.IN_LEFT,
    val linkedOpeningId: String? = null
)

@JsonClass(generateAdapter = true)
data class Vertex(
    val id: String = newId("v"),
    val x: Double,
    val y: Double
)

@JsonClass(generateAdapter = true)
data class Wall(
    val id: String = newId("w"),
    val startVertexId: String,
    val endVertexId: String,
    val thicknessM: Double = 0.1143, // 4.5 in interior default
    val isExterior: Boolean = false,
    val length: Dimension = Dimension(0.0),
    val openings: List<Opening> = emptyList()
)

@JsonClass(generateAdapter = true)
data class Room(
    val id: String = newId("rm"),
    val name: String,
    val vertices: List<Vertex>,
    val walls: List<Wall>,
    val ceilingM: Double? = null,
    val transform: Transform2D = Transform2D(),
    val calibrationFactor: Double? = null,
    val calibrationLabel: String? = null,
    val rawCapture: List<Vec3> = emptyList(),
    val isSquared: Boolean = false
)

enum class ObjectCategory(val label: String) {
    STAIRS("Stairs"),
    BATHROOM("Bathroom"),
    KITCHEN("Kitchen & Laundry"),
    FURNITURE("Furniture"),
    UTILITIES("Utilities")
}

enum class ObjectType(
    val label: String,
    val category: ObjectCategory,
    val defaultWidthM: Double,
    val defaultDepthM: Double
) {
    STAIRS_STRAIGHT("Straight Stairs", ObjectCategory.STAIRS, 0.9144, 2.7432),
    STAIRS_L("L-Shape Stairs", ObjectCategory.STAIRS, 1.8288, 2.1336),
    STAIRS_U("U-Shape Stairs", ObjectCategory.STAIRS, 1.9812, 2.1336),
    TOILET("Toilet", ObjectCategory.BATHROOM, 0.4572, 0.7112),
    BATH_SINK("Sink", ObjectCategory.BATHROOM, 0.508, 0.4572),
    VANITY("Vanity", ObjectCategory.BATHROOM, 0.9144, 0.5334),
    TUB("Bathtub", ObjectCategory.BATHROOM, 0.762, 1.524),
    SHOWER("Shower", ObjectCategory.BATHROOM, 0.9144, 0.9144),
    FRIDGE("Fridge", ObjectCategory.KITCHEN, 0.9144, 0.762),
    RANGE("Range / Stove", ObjectCategory.KITCHEN, 0.762, 0.6604),
    KITCHEN_SINK("Kitchen Sink", ObjectCategory.KITCHEN, 0.8382, 0.5588),
    DISHWASHER("Dishwasher", ObjectCategory.KITCHEN, 0.6096, 0.6096),
    COUNTER("Counter", ObjectCategory.KITCHEN, 1.8288, 0.635),
    WASHER("Washer", ObjectCategory.KITCHEN, 0.6858, 0.762),
    DRYER("Dryer", ObjectCategory.KITCHEN, 0.6858, 0.762),
    BED_QUEEN("Queen Bed", ObjectCategory.FURNITURE, 1.524, 2.032),
    SOFA("Sofa", ObjectCategory.FURNITURE, 2.1336, 0.9144),
    TABLE("Table", ObjectCategory.FURNITURE, 1.524, 0.9144),
    DESK("Desk", ObjectCategory.FURNITURE, 1.2192, 0.6096),
    CUSTOM_BOX("Custom Box", ObjectCategory.FURNITURE, 0.9144, 0.9144),
    OUTLET("Outlet", ObjectCategory.UTILITIES, 0.25, 0.25),
    SWITCH("Light Switch", ObjectCategory.UTILITIES, 0.25, 0.25),
    CEILING_LIGHT("Ceiling Light", ObjectCategory.UTILITIES, 0.35, 0.35),
    WATER_HEATER("Water Heater", ObjectCategory.UTILITIES, 0.6096, 0.6096),
    ELECTRICAL_PANEL("Electrical Panel", ObjectCategory.UTILITIES, 0.4572, 0.2032)
}

@JsonClass(generateAdapter = true)
data class PlacedObject(
    val id: String = newId("obj"),
    val type: ObjectType,
    val xM: Double,
    val yM: Double,
    val widthM: Double = type.defaultWidthM,
    val depthM: Double = type.defaultDepthM,
    val rotationDeg: Double = 0.0,
    val label: String = type.label,
    val note: String = "",
    val stepCount: Int? = if (type.category == ObjectCategory.STAIRS) 14 else null,
    val linkedLevelId: String? = null,
    val stairsGoingUp: Boolean = true
)

@JsonClass(generateAdapter = true)
data class PlanAnnotation(
    val id: String = newId("note"),
    val xM: Double,
    val yM: Double,
    val text: String,
    val photoPath: String? = null
)

@JsonClass(generateAdapter = true)
data class LayerVisibility(
    val structure: Boolean = true,
    val openings: Boolean = true,
    val furnitureAndFixtures: Boolean = true,
    val utilities: Boolean = false, // Optional layer, hidden by default
    val dimensions: Boolean = true,
    val annotations: Boolean = true,
    val underlayBelow: Boolean = true
)

@JsonClass(generateAdapter = true)
data class LevelData(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val id: String = newId("lvl"),
    val projectId: String,
    val name: String,
    val order: Int,
    val elevationM: Double = 0.0,
    val defaultCeilingM: Double = 2.4384, // 8 ft
    val rooms: List<Room> = emptyList(),
    val objects: List<PlacedObject> = emptyList(),
    val annotations: List<PlanAnnotation> = emptyList(),
    val layers: LayerVisibility = LayerVisibility()
)

@JsonClass(generateAdapter = true)
data class ProjectSummary(
    val id: String = newId("proj"),
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val unitPrefsOverride: UnitPrefs? = null,
    val defaultWallThicknessM: Double = 0.1143,
    val levelCount: Int = 1,
    val roomCount: Int = 0,
    val totalAreaSqM: Double = 0.0,
    val thumbnailRooms: List<List<Vec2>> = emptyList()
)

enum class MeasureMode(val label: String) {
    DISTANCE("Distance"),
    PATH("Path"),
    AREA("Area"),
    HEIGHT("Height"),
    BOX("Box")
}

@JsonClass(generateAdapter = true)
data class QuickSave(
    val id: String = newId("qs"),
    val projectId: String? = null,
    val label: String,
    val mode: MeasureMode,
    val primaryMetres: Double,
    val secondaryMetres: Double? = null,
    val tertiaryMetres: Double? = null,
    val areaSqM: Double? = null,
    val volumeCuM: Double? = null,
    val quality: Quality = Quality.GOOD,
    val source: DimensionSource = DimensionSource.AR_ESTIMATED,
    val photoPath: String? = null,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
data class AccuracyTrialLog(
    val id: String = newId("trial"),
    val timestamp: Long = System.currentTimeMillis(),
    val tapeTruthM: Double,
    val arMeasuredM: Double,
    val errorPercent: Double,
    val hitSource: String,
    val inputMode: ArInputMode,
    val spreadM: Double,
    val calibrated: Boolean,
    val note: String = ""
)

@JsonClass(generateAdapter = true)
data class CaptureDraft(
    val id: String = newId("draft"),
    val projectId: String,
    val levelId: String,
    val roomName: String,
    val stepName: String,
    val rawPoints: List<Vec3> = emptyList(),
    val vertices: List<Vec2> = emptyList(),
    val ceilingM: Double? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

data class AppSettings(
    val onboardingCompleted: Boolean = false,
    val defaultUnits: UnitPrefs = UnitPrefs(),
    val defaultArInputMode: ArInputMode = ArInputMode.CROSSHAIR,
    val snapEnabledDefault: Boolean = true,
    val showCalibrationPromptEachSession: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val debugOverlayEnabled: Boolean = false,
    val reducedMotion: Boolean = false
)

enum class ExportImageFormat(val label: String, val extension: String, val mimeType: String) {
    PNG("PNG", "png", "image/png"),
    JPEG("JPEG", "jpg", "image/jpeg"),
    WEBP("WebP", "webp", "image/webp")
}
