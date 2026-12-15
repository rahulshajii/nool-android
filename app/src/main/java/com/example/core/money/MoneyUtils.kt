package com.example.core.money

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Exact integer-paise monetary arithmetic and Indian Rupee (₹) formatting.
 * Never uses Double/Float for currency calculations.
 */
object MoneyUtils {
    const val PAISE_PER_RUPEE = 100L

    fun rupeesToPaise(rupees: Long): Long = Math.multiplyExact(rupees, PAISE_PER_RUPEE)

    /**
     * Parses user-entered rupee string (e.g. "450", "450.50", "1,350") into exact integer paise.
     * Returns null if invalid or negative.
     */
    fun parseRupeesToPaise(raw: String): Long? {
        val cleaned = raw.trim().replace(",", "").replace("₹", "").trim()
        if (cleaned.isEmpty()) return null
        return try {
            val bd = BigDecimal(cleaned)
            if (bd < BigDecimal.ZERO) return null
            val paise = bd.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP)
            paise.longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Formats integer paise into Indian numbering format (e.g. ₹1,350 or ₹1,25,450.50).
     */
    fun formatRupees(paise: Long, includeSymbol: Boolean = true): String {
        val negative = paise < 0
        val absPaise = kotlin.math.abs(paise)
        val wholeRupees = absPaise / PAISE_PER_RUPEE
        val remPaise = (absPaise % PAISE_PER_RUPEE).toInt()
        val formattedWhole = formatIndianGrouping(wholeRupees)
        val prefix = buildString {
            if (negative) append("-")
            if (includeSymbol) append("₹")
        }
        return if (remPaise == 0) {
            "$prefix$formattedWhole"
        } else {
            val paiseStr = remPaise.toString().padStart(2, '0')
            "$prefix$formattedWhole.$paiseStr"
        }
    }

    fun formatEditableRupees(paise: Long): String {
        if (paise <= 0L) return ""
        val whole = paise / PAISE_PER_RUPEE
        val rem = (paise % PAISE_PER_RUPEE).toInt()
        return if (rem == 0) whole.toString() else "$whole.${rem.toString().padStart(2, '0')}"
    }

    private fun formatIndianGrouping(value: Long): String {
        val digits = value.toString()
        if (digits.length <= 3) return digits
        val lastThree = digits.takeLast(3)
        var remaining = digits.dropLast(3)
        val groups = mutableListOf<String>()
        while (remaining.length > 2) {
            groups.add(remaining.takeLast(2))
            remaining = remaining.dropLast(2)
        }
        if (remaining.isNotEmpty()) {
            groups.add(remaining)
        }
        groups.reverse()
        return groups.joinToString(",") + "," + lastThree
    }
}
