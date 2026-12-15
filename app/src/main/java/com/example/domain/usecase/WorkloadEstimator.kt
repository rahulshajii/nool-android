package com.example.domain.usecase

import com.example.core.model.OrderItemStatus
import com.example.data.entity.GarmentTypeEntity
import com.example.data.entity.OrderItemEntity
import com.example.data.entity.WorkLogEntity
import java.time.LocalDate
import kotlin.math.ceil

data class WorkloadEvaluation(
    val isOverloaded: Boolean,
    val requiredMinutesUntilDeadline: Int,
    val availableMinutesUntilDeadline: Int,
    val suggestedDueDateEpochDay: Long,
    val usedMeasuredHistory: Boolean
)

/**
 * Transparent rule-based Earliest-Deadline-First (EDF) workload estimator.
 * Accounts for active items, quantities, stage completion, overdue backlog, working days, and
 * optional learned durations from WorkLog entries (trimmed/median robust average when >= 3 logs).
 */
object WorkloadEstimator {

    fun estimateMinutesPerUnit(
        garmentType: GarmentTypeEntity?,
        workLogsForGarment: List<Int>
    ): Pair<Int, Boolean> {
        val validLogs = workLogsForGarment.filter { it in 5..1440 }.sorted()
        if (validLogs.size >= 3) {
            // Robust median to ignore single-order outliers
            val mid = validLogs.size / 2
            val median = if (validLogs.size % 2 == 1) {
                validLogs[mid]
            } else {
                (validLogs[mid - 1] + validLogs[mid]) / 2
            }
            return median to true
        }
        return (garmentType?.estimatedMinutes ?: 60) to false
    }

    fun evaluateNewOrderDeadline(
        proposedDueDateEpochDay: Long,
        proposedItemsMinutes: Int,
        activeExistingItems: List<OrderItemEntity>,
        garmentsById: Map<String, GarmentTypeEntity>,
        workLogs: List<WorkLogEntity>,
        itemsById: Map<String, OrderItemEntity>,
        workingDays: Set<Int>,
        dailyCapacityMinutes: Int,
        todayEpochDay: Long = LocalDate.now().toEpochDay(),
        bufferPercent: Int = 10
    ): WorkloadEvaluation {
        val safeWorkingDays = workingDays.ifEmpty { setOf(1, 2, 3, 4, 5, 6) }
        val safeDailyCap = dailyCapacityMinutes.coerceAtLeast(30)
        val effectiveDailyCap = (safeDailyCap * (100 - bufferPercent) / 100).coerceAtLeast(15)

        // Group logged durations per garment type (per single piece)
        val logsByGarment = mutableMapOf<String, MutableList<Int>>()
        for (log in workLogs) {
            val item = itemsById[log.orderItemId] ?: continue
            val perPiece = (log.durationMinutes.toDouble() / item.quantity.coerceAtLeast(1)).toInt()
            if (perPiece > 0) {
                logsByGarment.getOrPut(item.garmentTypeId) { mutableListOf() }.add(perPiece)
            }
        }

        var usedHistory = false
        // Calculate remaining minutes for all active work due on or before proposed deadline
        // (including already-overdue backlog!)
        var requiredUntilDeadline = proposedItemsMinutes.coerceAtLeast(0)
        for (item in activeExistingItems) {
            val status = OrderItemStatus.fromCode(item.status)
            if (!status.isActive()) continue
            if (item.dueDateEpochDay <= proposedDueDateEpochDay) {
                val (unitMins, learned) = estimateMinutesPerUnit(
                    garmentsById[item.garmentTypeId],
                    logsByGarment[item.garmentTypeId].orEmpty()
                )
                if (learned) usedHistory = true
                val remaining = ceil(unitMins * item.quantity * status.remainingWorkFactor()).toInt()
                requiredUntilDeadline += remaining
            }
        }

        val availableUntilDeadline = cumulativeAvailableMinutes(
            fromEpochDay = todayEpochDay,
            toEpochDay = proposedDueDateEpochDay,
            workingDays = safeWorkingDays,
            effectiveDailyCap = effectiveDailyCap
        )

        val isOverloaded = requiredUntilDeadline > availableUntilDeadline
        val suggestedDate = if (!isOverloaded) {
            proposedDueDateEpochDay
        } else {
            findEarliestFeasibleDate(
                startEpochDay = maxOf(todayEpochDay, proposedDueDateEpochDay),
                activeExistingItems = activeExistingItems,
                proposedItemsMinutes = proposedItemsMinutes,
                garmentsById = garmentsById,
                logsByGarment = logsByGarment,
                workingDays = safeWorkingDays,
                effectiveDailyCap = effectiveDailyCap,
                todayEpochDay = todayEpochDay
            )
        }

        return WorkloadEvaluation(
            isOverloaded = isOverloaded,
            requiredMinutesUntilDeadline = requiredUntilDeadline,
            availableMinutesUntilDeadline = availableUntilDeadline,
            suggestedDueDateEpochDay = suggestedDate,
            usedMeasuredHistory = usedHistory
        )
    }

    private fun cumulativeAvailableMinutes(
        fromEpochDay: Long,
        toEpochDay: Long,
        workingDays: Set<Int>,
        effectiveDailyCap: Int
    ): Int {
        if (toEpochDay < fromEpochDay) return 0
        var total = 0
        var day = fromEpochDay
        while (day <= toEpochDay) {
            val dow = LocalDate.ofEpochDay(day).dayOfWeek.value
            if (dow in workingDays) {
                total += effectiveDailyCap
            }
            day++
        }
        return total
    }

    private fun findEarliestFeasibleDate(
        startEpochDay: Long,
        activeExistingItems: List<OrderItemEntity>,
        proposedItemsMinutes: Int,
        garmentsById: Map<String, GarmentTypeEntity>,
        logsByGarment: Map<String, List<Int>>,
        workingDays: Set<Int>,
        effectiveDailyCap: Int,
        todayEpochDay: Long
    ): Long {
        for (offset in 1L..60L) {
            val candidate = startEpochDay + offset
            var required = proposedItemsMinutes
            for (item in activeExistingItems) {
                val status = OrderItemStatus.fromCode(item.status)
                if (!status.isActive()) continue
                if (item.dueDateEpochDay <= candidate) {
                    val (unitMins, _) = estimateMinutesPerUnit(
                        garmentsById[item.garmentTypeId],
                        logsByGarment[item.garmentTypeId].orEmpty()
                    )
                    required += ceil(unitMins * item.quantity * status.remainingWorkFactor()).toInt()
                }
            }
            val avail = cumulativeAvailableMinutes(todayEpochDay, candidate, workingDays, effectiveDailyCap)
            if (avail >= required) return candidate
        }
        return startEpochDay + 7L
    }
}
