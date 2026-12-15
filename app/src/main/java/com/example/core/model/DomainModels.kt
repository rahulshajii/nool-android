package com.example.core.model

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class OrderItemStatus(val code: String) {
    RECEIVED("RECEIVED"),
    CUTTING("CUTTING"),
    STITCHING("STITCHING"),
    TRIAL_OR_ALTERATION("TRIAL_OR_ALTERATION"),
    READY("READY"),
    DELIVERED("DELIVERED"),
    CANCELLED("CANCELLED");

    fun nextStage(): OrderItemStatus? = when (this) {
        RECEIVED -> CUTTING
        CUTTING -> STITCHING
        STITCHING -> READY
        TRIAL_OR_ALTERATION -> READY
        READY -> DELIVERED
        DELIVERED, CANCELLED -> null
    }

    fun isTerminal(): Boolean = this == DELIVERED || this == CANCELLED

    fun isActive(): Boolean = !isTerminal()

    /**
     * Remaining work fraction for workload estimator.
     */
    fun remainingWorkFactor(): Double = when (this) {
        RECEIVED -> 1.0
        CUTTING -> 0.8
        STITCHING -> 0.5
        TRIAL_OR_ALTERATION -> 0.25
        READY, DELIVERED, CANCELLED -> 0.0
    }

    companion object {
        fun fromCode(code: String?): OrderItemStatus =
            entries.firstOrNull { it.code == code } ?: RECEIVED
    }
}

enum class AggregateOrderStatus(val code: String) {
    DRAFT("DRAFT"),
    PENDING("PENDING"),
    IN_PROGRESS("IN_PROGRESS"),
    READY("READY"),
    PARTIALLY_DELIVERED("PARTIALLY_DELIVERED"),
    DELIVERED("DELIVERED"),
    CANCELLED("CANCELLED")
}

enum class PaymentType(val code: String) {
    RECEIPT("RECEIPT"),
    REFUND("REFUND"),
    REVERSAL("REVERSAL");

    companion object {
        fun fromCode(code: String?): PaymentType =
            entries.firstOrNull { it.code == code } ?: RECEIPT
    }
}

enum class PaymentMethod(val code: String) {
    CASH("CASH"),
    UPI("UPI"),
    BANK("BANK"),
    OTHER("OTHER");

    companion object {
        fun fromCode(code: String?): PaymentMethod =
            entries.firstOrNull { it.code == code } ?: CASH
    }
}

enum class PaymentStatus {
    UNPAID,
    PARTIALLY_PAID,
    PAID,
    REFUND_DUE
}

enum class ExpenseCategory(val code: String) {
    THREAD("THREAD"),
    NEEDLES("NEEDLES"),
    ELECTRICITY("ELECTRICITY"),
    MAINTENANCE("MAINTENANCE"),
    MATERIALS("MATERIALS"),
    OTHER("OTHER");

    companion object {
        fun fromCode(code: String?): ExpenseCategory =
            entries.firstOrNull { it.code == code } ?: OTHER
    }
}

enum class DesignImageType(val code: String) {
    CLOTH("CLOTH"),
    REFERENCE("REFERENCE"),
    COMPLETED("COMPLETED");

    companion object {
        fun fromCode(code: String?): DesignImageType =
            entries.firstOrNull { it.code == code } ?: CLOTH
    }
}

enum class ReminderKind(val code: String) {
    DAY_BEFORE("DAY_BEFORE"),
    DUE_DAY("DUE_DAY");

    companion object {
        fun fromCode(code: String?): ReminderKind =
            entries.firstOrNull { it.code == code } ?: DUE_DAY
    }
}

data class OrderFinanceSummary(
    val effectiveTotalPaise: Long,
    val grossReceiptsPaise: Long,
    val totalRefundsAndReversalsPaise: Long,
    val netReceivedPaise: Long,
    val outstandingPaise: Long,
    val refundDuePaise: Long,
    val paymentStatus: PaymentStatus
)

object OrderCalculators {
    /**
     * Calculates effective charge for a single order item in exact integer paise.
     * Cancelled items contribute their explicit cancellationSettlementPaise (default 0).
     */
    fun calculateItemChargePaise(
        quantity: Int,
        unitRatePaise: Long,
        extrasPaise: Long,
        discountPaise: Long,
        status: OrderItemStatus,
        cancellationSettlementPaise: Long?
    ): Long {
        if (status == OrderItemStatus.CANCELLED) {
            return (cancellationSettlementPaise ?: 0L).coerceAtLeast(0L)
        }
        val base = quantity.coerceAtLeast(0).toLong() * unitRatePaise.coerceAtLeast(0L)
        return (base + extrasPaise.coerceAtLeast(0L) - discountPaise.coerceAtLeast(0L)).coerceAtLeast(0L)
    }

    fun calculateOrderFinance(
        itemChargesPaise: List<Long>,
        payments: List<Pair<PaymentType, Long>>
    ): OrderFinanceSummary {
        val effectiveTotal = itemChargesPaise.sum().coerceAtLeast(0L)
        var receipts = 0L
        var outflows = 0L
        for ((type, amount) in payments) {
            val safeAmount = amount.coerceAtLeast(0L)
            when (type) {
                PaymentType.RECEIPT -> receipts += safeAmount
                PaymentType.REFUND, PaymentType.REVERSAL -> outflows += safeAmount
            }
        }
        val netReceived = (receipts - outflows).coerceAtLeast(0L)
        val outstanding = (effectiveTotal - netReceived).coerceAtLeast(0L)
        val refundDue = (netReceived - effectiveTotal).coerceAtLeast(0L)

        val status = when {
            refundDue > 0L -> PaymentStatus.REFUND_DUE
            effectiveTotal == 0L && netReceived == 0L -> PaymentStatus.PAID
            netReceived == 0L -> PaymentStatus.UNPAID
            outstanding == 0L -> PaymentStatus.PAID
            else -> PaymentStatus.PARTIALLY_PAID
        }

        return OrderFinanceSummary(
            effectiveTotalPaise = effectiveTotal,
            grossReceiptsPaise = receipts,
            totalRefundsAndReversalsPaise = outflows,
            netReceivedPaise = netReceived,
            outstandingPaise = outstanding,
            refundDuePaise = refundDue,
            paymentStatus = status
        )
    }

    fun deriveAggregateStatus(
        isDraft: Boolean,
        itemStatuses: List<OrderItemStatus>
    ): AggregateOrderStatus {
        if (isDraft) return AggregateOrderStatus.DRAFT
        if (itemStatuses.isEmpty()) return AggregateOrderStatus.PENDING

        val nonCancelled = itemStatuses.filter { it != OrderItemStatus.CANCELLED }
        if (nonCancelled.isEmpty()) return AggregateOrderStatus.CANCELLED

        val deliveredCount = nonCancelled.count { it == OrderItemStatus.DELIVERED }
        if (deliveredCount == nonCancelled.size) return AggregateOrderStatus.DELIVERED
        if (deliveredCount > 0) return AggregateOrderStatus.PARTIALLY_DELIVERED

        val allReady = nonCancelled.all { it == OrderItemStatus.READY }
        if (allReady) return AggregateOrderStatus.READY

        val allReceived = nonCancelled.all { it == OrderItemStatus.RECEIVED }
        if (allReceived) return AggregateOrderStatus.PENDING

        return AggregateOrderStatus.IN_PROGRESS
    }

    fun isItemOverdue(status: OrderItemStatus, dueDateEpochDay: Long, todayEpochDay: Long): Boolean {
        return status.isActive() && dueDateEpochDay < todayEpochDay
    }
}

object DateUtils {
    private val shortDateEn = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH)
    private val dayMonthEn = DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH)
    private val fullDateEn = DateTimeFormatter.ofPattern("EEE, dd MMM yyyy", Locale.ENGLISH)

    fun todayEpochDay(): Long = LocalDate.now().toEpochDay()

    fun formatDate(epochDay: Long): String =
        LocalDate.ofEpochDay(epochDay).format(shortDateEn)

    fun formatShortDate(epochDay: Long): String =
        LocalDate.ofEpochDay(epochDay).format(dayMonthEn)

    fun formatHeaderDate(date: LocalDate = LocalDate.now()): String =
        date.format(fullDateEn)

    fun normalizePhone(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val trimmed = raw.trim()
        val hasPlus = trimmed.startsWith("+")
        val digits = trimmed.filter { it.isDigit() }
        if (digits.isEmpty()) return ""
        return if (hasPlus) "+$digits" else digits
    }

    /**
     * Converts an Indian 10-digit or international phone into WhatsApp wa.me digits (without '+').
     */
    fun toWhatsAppDigits(phone: String?): String? {
        val norm = normalizePhone(phone)
        if (norm.isEmpty()) return null
        val digits = norm.filter { it.isDigit() }
        return when {
            norm.startsWith("+") && digits.length >= 8 -> digits
            digits.length == 10 -> "91$digits"
            digits.length in 11..15 -> digits
            else -> null
        }
    }
}
