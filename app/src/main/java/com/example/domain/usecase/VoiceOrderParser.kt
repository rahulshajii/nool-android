package com.example.domain.usecase

import com.example.core.money.MoneyUtils
import java.time.DayOfWeek
import java.time.LocalDate

data class ParsedVoiceOrder(
    val rawTranscript: String,
    val suggestedCustomerName: String? = null,
    val suggestedGarmentCode: String? = null,
    val suggestedQuantity: Int? = null,
    val suggestedUnitRatePaise: Long? = null,
    val suggestedDueDateEpochDay: Long? = null,
    val suggestedAdvancePaise: Long? = null,
    val notes: String = rawTranscript
)

/**
 * Lightweight offline Malayalam & English rule-based parser for voice order transcripts.
 * Never saves automatically — always returns suggestions for explicit user review.
 */
object VoiceOrderParser {

    private val malayalamNumbers = mapOf(
        "ഒരു" to 1, "ഒന്ന്" to 1, "one" to 1,
        "രണ്ട്" to 2, "രണ്ടു" to 2, "two" to 2,
        "മൂന്ന്" to 3, "മൂന്നു" to 3, "three" to 3,
        "നാല്" to 4, "നാലു" to 4, "four" to 4,
        "അഞ്ച്" to 5, "അഞ്ചു" to 5, "five" to 5,
        "ആറ്" to 6, "ആറു" to 6, "six" to 6,
        "ഏഴ്" to 7, "seven" to 7,
        "എട്ട്" to 8, "eight" to 8,
        "ഒമ്പത്" to 9, "nine" to 9,
        "പത്ത്" to 10, "ten" to 10
    )

    private val garmentKeywords = listOf(
        "BLOUSE" to listOf("ബ്ലൗസ്", "ബ്ലൗസുകൾ", "blouse", "blouses"),
        "CHURIDAR" to listOf("ചുരിദാർ", "സൽവാർ", "churidar", "salwar"),
        "KURTI" to listOf("കുർത്തി", "ടോപ്പ്", "kurti", "kurtha", "kurta"),
        "PETTICOAT" to listOf("അടിപ്പാവാട", "പാവാട", "petticoat", "skirt"),
        "ALTERATION" to listOf("അൾട്ടറേഷൻ", "തിരുത്തൽ", "alteration", "alter")
    )

    private val weekdayKeywords = listOf(
        DayOfWeek.MONDAY to listOf("തിങ്കൾ", "തിങ്കളാഴ്ച", "monday"),
        DayOfWeek.TUESDAY to listOf("ചൊവ്വ", "ചൊവ്വാഴ്ച", "tuesday"),
        DayOfWeek.WEDNESDAY to listOf("ബുധൻ", "ബുധനാഴ്ച", "wednesday"),
        DayOfWeek.THURSDAY to listOf("വ്യാഴം", "വ്യാഴാഴ്ച", "thursday"),
        DayOfWeek.FRIDAY to listOf("വെള്ളി", "വെള്ളിയാഴ്ച", "friday"),
        DayOfWeek.SATURDAY to listOf("ശനി", "ശനിയാഴ്ച", "saturday"),
        DayOfWeek.SUNDAY to listOf("ഞായർ", "ഞായറാഴ്ച", "sunday")
    )

    fun parse(transcript: String, today: LocalDate = LocalDate.now()): ParsedVoiceOrder {
        val text = transcript.trim()
        if (text.isEmpty()) return ParsedVoiceOrder(rawTranscript = "")
        val lower = text.lowercase()

        // 1. Customer name heuristic: Malayalam possessive "...യുടെ" or "...ന്റെ" or English "...'s"
        val customerName = extractCustomerName(text)

        // 2. Garment code
        val garmentCode = garmentKeywords.firstOrNull { (_, words) ->
            words.any { lower.contains(it) }
        }?.first

        // 3. Quantity
        val quantity = extractQuantity(lower)

        // 4. Advance & unit rate
        val advanceRupees = extractAdvanceRupees(lower)
        val unitRateRupees = extractUnitRateRupees(lower, advanceRupees)

        // 5. Due date relative to local calendar
        val dueDate = extractDueDate(lower, today)

        return ParsedVoiceOrder(
            rawTranscript = text,
            suggestedCustomerName = customerName,
            suggestedGarmentCode = garmentCode,
            suggestedQuantity = quantity,
            suggestedUnitRatePaise = unitRateRupees?.let { MoneyUtils.rupeesToPaise(it) },
            suggestedDueDateEpochDay = dueDate?.toEpochDay(),
            suggestedAdvancePaise = advanceRupees?.let { MoneyUtils.rupeesToPaise(it) },
            notes = text
        )
    }

    private fun extractCustomerName(text: String): String? {
        // Malayalam possessive: അനിതയുടെ -> അനിത, മീരയുടെ -> മീര, രമയുടെ -> രമ
        // Include \p{M} so Malayalam vowel signs/diacritics match alongside letters.
        val mlRegex = Regex("^([\\p{L}\\p{M}]+?)(യുടെ|ന്റെ|ടെ)(?:\\s|,|$)")
        mlRegex.find(text)?.let { match ->
            val candidate = match.groupValues[1].trim()
            if (candidate.length >= 2) return candidate
        }
        // English possessive: Anitha's
        val enRegex = Regex("^([A-Za-z]+)'s(?:\\s|,|$)")
        enRegex.find(text)?.let { match ->
            val candidate = match.groupValues[1].trim()
            if (candidate.length >= 2) return candidate
        }
        return null
    }

    private fun extractQuantity(lower: String): Int? {
        for ((word, num) in malayalamNumbers) {
            if (lower.contains(word)) return num
        }
        val qtyBeforeGarment = Regex("(\\d{1,2})\\s+(ബ്ലൗസ്|ചുരിദാർ|കുർത്തി|അടിപ്പാവാട|blouse|churidar|kurti|petticoat)")
        qtyBeforeGarment.find(lower)?.let {
            return it.groupValues[1].toIntOrNull()
        }
        return null
    }

    private fun extractAdvanceRupees(lower: String): Long? {
        // e.g. "500 രൂപ അഡ്വാൻസ്" or "500 advance" or "advance 500"
        val patterns = listOf(
            Regex("(\\d{2,6})\\s*(?:രൂപ|rs\\.?|rupees|₹)?\\s*(?:അഡ്വാൻസ്|advance)"),
            Regex("(?:അഡ്വാൻസ്|advance)\\s*(?:₹|rs\\.?)?\\s*(\\d{2,6})")
        )
        for (p in patterns) {
            p.find(lower)?.let { return it.groupValues[1].toLongOrNull() }
        }
        return null
    }

    private fun extractUnitRateRupees(lower: String, advanceRupees: Long?): Long? {
        // e.g. "ഒന്നിന് 450 രൂപ" or "450 each" or "450 രൂപ"
        val explicitPatterns = listOf(
            Regex("(?:ഒന്നിന്|each|rate|per\\s+piece)\\s*(?:₹|rs\\.?)?\\s*(\\d{2,6})"),
            Regex("(\\d{2,6})\\s*(?:രൂപ|rupees|rs\\.?)\\s*(?:each|വീതം)")
        )
        for (p in explicitPatterns) {
            p.find(lower)?.let { return it.groupValues[1].toLongOrNull() }
        }
        // Fallback: first rupee amount that is not the advance amount
        val generic = Regex("(\\d{2,6})\\s*(?:രൂപ|rupees|rs\\.?)")
        for (match in generic.findAll(lower)) {
            val value = match.groupValues[1].toLongOrNull() ?: continue
            if (value != advanceRupees) return value
        }
        return null
    }

    private fun extractDueDate(lower: String, today: LocalDate): LocalDate? {
        if (lower.contains("ഇന്ന്") || lower.contains("today")) return today
        if (lower.contains("നാളെ") || lower.contains("tomorrow")) return today.plusDays(1)
        if (lower.contains("മറ്റന്നാൾ") || lower.contains("day after")) return today.plusDays(2)

        for ((dow, words) in weekdayKeywords) {
            if (words.any { lower.contains(it) }) {
                var candidate = today.plusDays(1)
                repeat(7) {
                    if (candidate.dayOfWeek == dow) return candidate
                    candidate = candidate.plusDays(1)
                }
            }
        }
        return null
    }
}
