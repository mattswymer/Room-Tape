package com.example.roomtape.core.units

import com.example.roomtape.core.model.AreaUnit
import com.example.roomtape.core.model.Dimension
import com.example.roomtape.core.model.DimensionSource
import com.example.roomtape.core.model.InchFraction
import com.example.roomtape.core.model.LengthUnit
import com.example.roomtape.core.model.UnitPrefs
import com.example.roomtape.core.model.VolumeUnit
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Exact unit conversion constants and formatting/parsing helpers.
 * Storage is ALWAYS pure metres; units are strictly a display/input layer.
 */
object UnitMath {
    const val METRES_PER_INCH = 0.0254
    const val METRES_PER_FOOT = 0.3048
    const val METRES_PER_YARD = 0.9144
    const val SQ_METRES_PER_SQ_FOOT = 0.09290304
    const val SQ_METRES_PER_SQ_YARD = 0.83612736
    const val CU_METRES_PER_CU_FOOT = 0.028316846592
    const val CU_METRES_PER_CU_YARD = 0.764554857984

    fun formatLength(
        metres: Double,
        unit: LengthUnit,
        fraction: InchFraction = InchFraction.QUARTER,
        includeEstimatePrefix: Boolean = false
    ): String {
        val sign = if (metres < 0) "-" else ""
        val absM = abs(metres)
        val formatted = when (unit) {
            LengthUnit.FEET_INCHES -> formatFeetInches(absM, fraction)
            LengthUnit.INCHES -> formatDecimal(absM / METRES_PER_INCH, 2) + " in"
            LengthUnit.DECIMAL_FEET -> formatDecimal(absM / METRES_PER_FOOT, 2) + " ft"
            LengthUnit.YARDS -> formatDecimal(absM / METRES_PER_YARD, 2) + " yd"
            LengthUnit.METRES -> formatDecimal(absM, 2) + " m"
            LengthUnit.CENTIMETRES -> formatDecimal(absM * 100.0, 1) + " cm"
        }
        val prefix = if (includeEstimatePrefix) "~" else ""
        return "$prefix$sign$formatted"
    }

    fun formatDimension(dim: Dimension, prefs: UnitPrefs): String {
        val prefix = if (dim.source == DimensionSource.AR_ESTIMATED) "~" else ""
        return prefix + formatLength(dim.metres, prefs.lengthUnit, prefs.inchFraction, false)
    }

    /**
     * Rounds TOTAL inches first to the selected fraction, then splits into feet and inches
     * so values like `5′ 12″` can never be produced.
     */
    fun formatFeetInches(absMetres: Double, fraction: InchFraction): String {
        val denom = fraction.denominator
        val totalInchesRaw = absMetres / METRES_PER_INCH
        val totalTicks = (totalInchesRaw * denom).roundToLong()
        val totalFeet = totalTicks / (12L * denom)
        val remainingTicks = totalTicks % (12L * denom)
        val wholeInches = remainingTicks / denom
        val fracNum = (remainingTicks % denom).toInt()

        val fracStr = if (fracNum == 0) "" else reduceFractionUnicode(fracNum, denom)
        val inchPart = when {
            wholeInches == 0L && fracStr.isNotEmpty() -> "$fracStr″"
            fracStr.isNotEmpty() -> "$wholeInches$fracStr″"
            else -> "$wholeInches″"
        }
        return if (totalFeet > 0L) "$totalFeet′ $inchPart" else inchPart
    }

    fun formatArea(sqMetres: Double, unit: AreaUnit): String {
        val absA = abs(sqMetres)
        return when (unit) {
            AreaUnit.SQ_FEET -> formatDecimal(absA / SQ_METRES_PER_SQ_FOOT, 1) + " sq ft"
            AreaUnit.SQ_YARDS -> formatDecimal(absA / SQ_METRES_PER_SQ_YARD, 2) + " sq yd"
            AreaUnit.SQ_METRES -> formatDecimal(absA, 2) + " m²"
        }
    }

    fun formatVolume(cuMetres: Double, unit: VolumeUnit): String {
        val absV = abs(cuMetres)
        return when (unit) {
            VolumeUnit.CU_FEET -> formatDecimal(absV / CU_METRES_PER_CU_FOOT, 1) + " cu ft"
            VolumeUnit.CU_YARDS -> formatDecimal(absV / CU_METRES_PER_CU_YARD, 2) + " cu yd"
            VolumeUnit.CU_METRES -> formatDecimal(absV, 2) + " m³"
        }
    }

    fun formatLengthDual(metres: Double, prefs: UnitPrefs): String {
        val primary = formatLength(metres, prefs.lengthUnit, prefs.inchFraction)
        val secondaryUnit = when (prefs.lengthUnit) {
            LengthUnit.METRES, LengthUnit.CENTIMETRES -> LengthUnit.FEET_INCHES
            else -> LengthUnit.METRES
        }
        val secondary = formatLength(metres, secondaryUnit, prefs.inchFraction)
        return "$primary  ($secondary)"
    }

    fun formatAreaDual(sqMetres: Double, prefs: UnitPrefs): String {
        val primary = formatArea(sqMetres, prefs.areaUnit)
        val secondary = if (prefs.areaUnit == AreaUnit.SQ_METRES) {
            formatArea(sqMetres, AreaUnit.SQ_FEET)
        } else {
            formatArea(sqMetres, AreaUnit.SQ_METRES)
        }
        return "$primary  ($secondary)"
    }

    /**
     * Parses user-typed dimensions such as:
     * `12' 6"`, `12' 6 1/2"`, `12ft 6.5in`, `6 1/2 in`, `3.2 m`, `450 cm`, `3.5 yd`, `148.5"`.
     * Returns null if invalid or non-positive.
     */
    fun parseLengthToMetres(
        rawInput: String,
        fallbackUnit: LengthUnit = LengthUnit.METRES
    ): Double? {
        val input = rawInput.trim()
            .lowercase()
            .replace('′', '\'')
            .replace('’', '\'')
            .replace('″', '"')
            .replace('”', '"')
            .replace("½", " 1/2")
            .replace("¼", " 1/4")
            .replace("¾", " 3/4")
            .replace("⅛", " 1/8")
            .replace("⅜", " 3/8")
            .replace("⅝", " 5/8")
            .replace("⅞", " 7/8")
            .replace("  ", " ")
            .trim()

        if (input.isEmpty()) return null

        // Feet + optional inches (e.g. 12' 6.5", 12ft 6 1/2 in, 12'6)
        val ftInRegex = Regex("""^(\d+(?:\.\d+)?)\s*(?:'|ft|feet|foot)\s*(?:(\d+(?:\.\d+)?(?:\s+\d+/\d+)?|\d+/\d+)\s*(?:"|in|inch|inches)?)?$""")
        ftInRegex.matchEntire(input)?.let { m ->
            val feet = m.groupValues[1].toDoubleOrNull() ?: return null
            val inchesPart = m.groupValues[2].takeIf { it.isNotBlank() }?.let(::parseMixedNumber) ?: 0.0
            val totalM = feet * METRES_PER_FOOT + inchesPart * METRES_PER_INCH
            return totalM.takeIf { it > 0.0 }
        }

        // Inches only (e.g. 6 1/2 in, 148.5", 3/4 in)
        val inRegex = Regex("""^(\d+(?:\.\d+)?(?:\s+\d+/\d+)?|\d+/\d+)\s*(?:"|in|inch|inches)$""")
        inRegex.matchEntire(input)?.let { m ->
            val inches = parseMixedNumber(m.groupValues[1]) ?: return null
            return (inches * METRES_PER_INCH).takeIf { it > 0.0 }
        }

        // Metres
        val mRegex = Regex("""^(\d+(?:\.\d+)?)\s*(?:m|meter|meters|metre|metres)$""")
        mRegex.matchEntire(input)?.let { m ->
            val value = m.groupValues[1].toDoubleOrNull() ?: return null
            return value.takeIf { it > 0.0 }
        }

        // Centimetres
        val cmRegex = Regex("""^(\d+(?:\.\d+)?)\s*(?:cm|centimeter|centimeters|centimetre|centimetres)$""")
        cmRegex.matchEntire(input)?.let { m ->
            val value = m.groupValues[1].toDoubleOrNull() ?: return null
            return (value / 100.0).takeIf { it > 0.0 }
        }

        // Millimetres
        val mmRegex = Regex("""^(\d+(?:\.\d+)?)\s*(?:mm|millimeter|millimeters|millimetre|millimetres)$""")
        mmRegex.matchEntire(input)?.let { m ->
            val value = m.groupValues[1].toDoubleOrNull() ?: return null
            return (value / 1000.0).takeIf { it > 0.0 }
        }

        // Yards
        val ydRegex = Regex("""^(\d+(?:\.\d+)?)\s*(?:yd|yds|yard|yards)$""")
        ydRegex.matchEntire(input)?.let { m ->
            val value = m.groupValues[1].toDoubleOrNull() ?: return null
            return (value * METRES_PER_YARD).takeIf { it > 0.0 }
        }

        // Plain number (uses fallback unit)
        val plain = parseMixedNumber(input) ?: return null
        if (plain <= 0.0) return null
        return when (fallbackUnit) {
            LengthUnit.FEET_INCHES, LengthUnit.DECIMAL_FEET -> plain * METRES_PER_FOOT
            LengthUnit.INCHES -> plain * METRES_PER_INCH
            LengthUnit.YARDS -> plain * METRES_PER_YARD
            LengthUnit.METRES -> plain
            LengthUnit.CENTIMETRES -> plain / 100.0
        }
    }

    private fun parseMixedNumber(token: String): Double? {
        val clean = token.trim()
        val mixedRegex = Regex("""^(\d+)\s+(\d+)/(\d+)$""")
        mixedRegex.matchEntire(clean)?.let { m ->
            val whole = m.groupValues[1].toDoubleOrNull() ?: return null
            val num = m.groupValues[2].toDoubleOrNull() ?: return null
            val den = m.groupValues[3].toDoubleOrNull()?.takeIf { it != 0.0 } ?: return null
            return whole + (num / den)
        }
        val fracRegex = Regex("""^(\d+)/(\d+)$""")
        fracRegex.matchEntire(clean)?.let { m ->
            val num = m.groupValues[1].toDoubleOrNull() ?: return null
            val den = m.groupValues[2].toDoubleOrNull()?.takeIf { it != 0.0 } ?: return null
            return num / den
        }
        return clean.toDoubleOrNull()
    }

    private fun reduceFractionUnicode(num: Int, denom: Int): String {
        val g = gcd(num, denom)
        val n = num / g
        val d = denom / g
        return when (n to d) {
            1 to 2 -> "½"
            1 to 4 -> "¼"
            3 to 4 -> "¾"
            1 to 8 -> "⅛"
            3 to 8 -> "⅜"
            5 to 8 -> "⅝"
            7 to 8 -> "⅞"
            else -> " $n/$d"
        }
    }

    private fun gcd(a: Int, b: Int): Int {
        var x = abs(a)
        var y = abs(b)
        while (y != 0) {
            val t = x % y
            x = y
            y = t
        }
        return if (x == 0) 1 else x
    }

    fun formatDecimal(value: Double, decimals: Int): String {
        val factor = Math.pow(10.0, decimals.toDouble())
        val rounded = (value * factor).roundToLong() / factor
        val formatted = "%.${decimals}f".format(java.util.Locale.US, rounded)
        return if (decimals > 0) formatted.trimEnd('0').trimEnd('.') else formatted
    }

    fun allLengthConversions(metres: Double, fraction: InchFraction): List<Pair<LengthUnit, String>> =
        LengthUnit.entries.map { it to formatLength(metres, it, fraction) }
}
