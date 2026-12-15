package com.example.core.model

import java.math.BigDecimal
import java.math.RoundingMode

enum class MeasurementUnit(val code: String) {
    INCHES("IN"),
    CM("CM");

    companion object {
        fun fromCode(code: String?): MeasurementUnit =
            entries.firstOrNull { it.code == code } ?: INCHES
    }
}

/**
 * Exact canonical measurement conversion using integer micrometers (1 µm = 0.001 mm).
 * 1 inch = 25,400 µm exact (¼ in = 6,350 µm, ½ in = 12,700 µm, ¾ in = 19,050 µm).
 * 1 cm = 10,000 µm exact.
 * Eliminates cumulative floating-point rounding drift across unit switches.
 */
object MeasurementConverter {
    const val MICROMETERS_PER_INCH = 25_400L
    const val MICROMETERS_PER_CM = 10_000L

    fun parseToMicrometers(input: String, unit: MeasurementUnit): Long? {
        val normalized = normalizeFractions(input.trim())
        if (normalized.isEmpty()) return null
        return try {
            val bd = BigDecimal(normalized)
            if (bd <= BigDecimal.ZERO) return null
            val factor = when (unit) {
                MeasurementUnit.INCHES -> BigDecimal(MICROMETERS_PER_INCH)
                MeasurementUnit.CM -> BigDecimal(MICROMETERS_PER_CM)
            }
            bd.multiply(factor).setScale(0, RoundingMode.HALF_UP).longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    fun fromMicrometers(micrometers: Long, targetUnit: MeasurementUnit): BigDecimal {
        val divisor = when (targetUnit) {
            MeasurementUnit.INCHES -> BigDecimal(MICROMETERS_PER_INCH)
            MeasurementUnit.CM -> BigDecimal(MICROMETERS_PER_CM)
        }
        return BigDecimal(micrometers)
            .divide(divisor, 4, RoundingMode.HALF_UP)
            .stripTrailingZeros()
    }

    fun formatValue(micrometers: Long, unit: MeasurementUnit, includeUnitSuffix: Boolean = true): String {
        val value = fromMicrometers(micrometers, unit)
            .setScale(2, RoundingMode.HALF_UP)
            .stripTrailingZeros()
        val numberStr = if (value.scale() <= 0) value.toPlainString() else value.toPlainString()
        if (!includeUnitSuffix) return numberStr
        val suffix = if (unit == MeasurementUnit.INCHES) "\"" else " cm"
        return "$numberStr$suffix"
    }

    /**
     * Soft sanity check for unusually small or large tailoring measurements without blocking save.
     */
    fun isUnusualValue(micrometers: Long): Boolean {
        // Under 1 inch (2.54 cm) or over 80 inches (~203 cm) triggers a gentle double-check warning
        return micrometers < MICROMETERS_PER_INCH || micrometers > 80L * MICROMETERS_PER_INCH
    }

    fun applyFractionShortcut(currentInput: String, fractionSuffix: String): String {
        val base = currentInput.trim().substringBefore(".")
            .replace("¼", "").replace("½", "").replace("¾", "").trim()
        val whole = base.toIntOrNull()?.toString() ?: "0"
        val decimal = when (fractionSuffix) {
            "¼" -> ".25"
            "½" -> ".5"
            "¾" -> ".75"
            else -> ""
        }
        return "$whole$decimal"
    }

    private fun normalizeFractions(raw: String): String {
        if (raw.contains("¼") || raw.contains("½") || raw.contains("¾")) {
            val fractionValue = when {
                raw.endsWith("¼") -> BigDecimal("0.25")
                raw.endsWith("½") -> BigDecimal("0.5")
                raw.endsWith("¾") -> BigDecimal("0.75")
                else -> return raw
            }
            val wholePart = raw.dropLast(1).trim()
            val whole = if (wholePart.isEmpty()) BigDecimal.ZERO else BigDecimal(wholePart)
            return whole.add(fractionValue).toPlainString()
        }
        return raw
    }
}
