package com.example

import com.example.core.model.AggregateOrderStatus
import com.example.core.model.DateUtils
import com.example.core.model.MeasurementConverter
import com.example.core.model.MeasurementUnit
import com.example.core.model.OrderCalculators
import com.example.core.model.OrderItemStatus
import com.example.core.model.PaymentStatus
import com.example.core.model.PaymentType
import com.example.core.money.MoneyUtils
import com.example.data.entity.GarmentTypeEntity
import com.example.data.entity.OrderItemEntity
import com.example.data.entity.WorkLogEntity
import com.example.domain.usecase.VoiceOrderParser
import com.example.domain.usecase.WorkloadEstimator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class NoolDomainUnitTest {

    @Test
    fun moneyFormattingAndExactPaiseParsing() {
        assertEquals("₹1,350", MoneyUtils.formatRupees(1350_00L))
        assertEquals("₹1,25,450.50", MoneyUtils.formatRupees(125450_50L))
        assertEquals(450_00L, MoneyUtils.parseRupeesToPaise("450"))
        assertEquals(450_50L, MoneyUtils.parseRupeesToPaise("450.50"))
        assertNull(MoneyUtils.parseRupeesToPaise("-100"))
        assertNull(MoneyUtils.parseRupeesToPaise("abc"))
    }

    @Test
    fun blouseOrderAcceptanceScenario_paymentsAndBalance() {
        // 3 blouses at ₹450 = ₹1,350
        val itemCharge = OrderCalculators.calculateItemChargePaise(
            quantity = 3,
            unitRatePaise = 450_00L,
            extrasPaise = 0L,
            discountPaise = 0L,
            status = OrderItemStatus.RECEIVED,
            cancellationSettlementPaise = null
        )
        assertEquals(1350_00L, itemCharge)

        // Advance ₹500 -> ₹850 outstanding
        val afterAdvance = OrderCalculators.calculateOrderFinance(
            itemChargesPaise = listOf(itemCharge),
            payments = listOf(PaymentType.RECEIPT to 500_00L)
        )
        assertEquals(850_00L, afterAdvance.outstandingPaise)
        assertEquals(0L, afterAdvance.refundDuePaise)
        assertEquals(PaymentStatus.PARTIALLY_PAID, afterAdvance.paymentStatus)

        // Additional ₹300 -> ₹550 outstanding
        val afterPartial = OrderCalculators.calculateOrderFinance(
            itemChargesPaise = listOf(itemCharge),
            payments = listOf(
                PaymentType.RECEIPT to 500_00L,
                PaymentType.RECEIPT to 300_00L
            )
        )
        assertEquals(550_00L, afterPartial.outstandingPaise)
        assertEquals(PaymentStatus.PARTIALLY_PAID, afterPartial.paymentStatus)

        // Final ₹550 -> Paid, ₹0 outstanding
        val afterFinal = OrderCalculators.calculateOrderFinance(
            itemChargesPaise = listOf(itemCharge),
            payments = listOf(
                PaymentType.RECEIPT to 500_00L,
                PaymentType.RECEIPT to 300_00L,
                PaymentType.RECEIPT to 550_00L
            )
        )
        assertEquals(0L, afterFinal.outstandingPaise)
        assertEquals(0L, afterFinal.refundDuePaise)
        assertEquals(PaymentStatus.PAID, afterFinal.paymentStatus)
    }

    @Test
    fun overpaymentAndCancelledOrderWithAdvanceYieldRefundDue() {
        // Cancelled order with ₹100 agreed settlement and ₹500 advance -> ₹400 refund due
        val cancelledCharge = OrderCalculators.calculateItemChargePaise(
            quantity = 2,
            unitRatePaise = 450_00L,
            extrasPaise = 0L,
            discountPaise = 0L,
            status = OrderItemStatus.CANCELLED,
            cancellationSettlementPaise = 100_00L
        )
        assertEquals(100_00L, cancelledCharge)

        val finance = OrderCalculators.calculateOrderFinance(
            itemChargesPaise = listOf(cancelledCharge),
            payments = listOf(PaymentType.RECEIPT to 500_00L)
        )
        assertEquals(0L, finance.outstandingPaise)
        assertEquals(400_00L, finance.refundDuePaise)
        assertEquals(PaymentStatus.REFUND_DUE, finance.paymentStatus)

        // After issuing ₹400 refund -> balanced
        val settled = OrderCalculators.calculateOrderFinance(
            itemChargesPaise = listOf(cancelledCharge),
            payments = listOf(
                PaymentType.RECEIPT to 500_00L,
                PaymentType.REFUND to 400_00L
            )
        )
        assertEquals(0L, settled.outstandingPaise)
        assertEquals(0L, settled.refundDuePaise)
        assertEquals(PaymentStatus.PAID, settled.paymentStatus)
    }

    @Test
    fun aggregateOrderStatusDerivation_partialDeliveryIsNotFullyDelivered() {
        assertEquals(
            AggregateOrderStatus.PARTIALLY_DELIVERED,
            OrderCalculators.deriveAggregateStatus(
                isDraft = false,
                itemStatuses = listOf(OrderItemStatus.DELIVERED, OrderItemStatus.STITCHING)
            )
        )
        assertEquals(
            AggregateOrderStatus.DELIVERED,
            OrderCalculators.deriveAggregateStatus(
                isDraft = false,
                itemStatuses = listOf(OrderItemStatus.DELIVERED, OrderItemStatus.CANCELLED)
            )
        )
        assertEquals(
            AggregateOrderStatus.READY,
            OrderCalculators.deriveAggregateStatus(
                isDraft = false,
                itemStatuses = listOf(OrderItemStatus.READY, OrderItemStatus.READY)
            )
        )
        assertEquals(
            AggregateOrderStatus.CANCELLED,
            OrderCalculators.deriveAggregateStatus(
                isDraft = false,
                itemStatuses = listOf(OrderItemStatus.CANCELLED)
            )
        )
    }

    @Test
    fun measurementConversion_exactLosslessFractionsAndValidation() {
        val um = MeasurementConverter.parseToMicrometers("36½", MeasurementUnit.INCHES)
        assertNotNull(um)
        assertEquals(36L * 25_400L + 12_700L, um!!)
        assertEquals("36.5\"", MeasurementConverter.formatValue(um, MeasurementUnit.INCHES))
        assertEquals("92.71 cm", MeasurementConverter.formatValue(um, MeasurementUnit.CM))

        assertNull(MeasurementConverter.parseToMicrometers("-5", MeasurementUnit.INCHES))
        assertNull(MeasurementConverter.parseToMicrometers("0", MeasurementUnit.CM))
        assertTrue(MeasurementConverter.isUnusualValue(MeasurementConverter.parseToMicrometers("0.5", MeasurementUnit.INCHES)!!))
        assertFalse(MeasurementConverter.isUnusualValue(um))
    }

    @Test
    fun workloadEstimator_detectsOverloadAndLearnsFromWorkLogs() {
        val blouse = GarmentTypeEntity("g1", "BLOUSE", "Blouse", "ബ്ലൗസ്", 450_00L, 90)
        val today = LocalDate.of(2026, 3, 2) // Monday
        val existingItem = OrderItemEntity(
            id = "item1",
            orderId = "o1",
            wearerId = "w1",
            garmentTypeId = "g1",
            quantity = 3,
            unitRatePaise = 450_00L,
            dueDateEpochDay = today.toEpochDay(),
            status = OrderItemStatus.RECEIVED.code
        )
        // Existing = 270 mins, new = 180 mins -> 450 mins required vs 270 effective mins/day (300 - 10% buffer)
        val eval = WorkloadEstimator.evaluateNewOrderDeadline(
            proposedDueDateEpochDay = today.toEpochDay(),
            proposedItemsMinutes = 180,
            activeExistingItems = listOf(existingItem),
            garmentsById = mapOf("g1" to blouse),
            workLogs = emptyList(),
            itemsById = mapOf("item1" to existingItem),
            workingDays = setOf(1, 2, 3, 4, 5, 6),
            dailyCapacityMinutes = 300,
            todayEpochDay = today.toEpochDay()
        )
        assertTrue(eval.isOverloaded)
        assertTrue(eval.suggestedDueDateEpochDay > today.toEpochDay())

        // Verify learned median when >= 3 work logs exist
        val (learnedMins, usedHistory) = WorkloadEstimator.estimateMinutesPerUnit(
            garmentType = blouse,
            workLogsForGarment = listOf(100, 110, 250) // median = 110 (outlier 250 doesn't skew!)
        )
        assertTrue(usedHistory)
        assertEquals(110, learnedMins)
    }

    @Test
    fun malayalamVoiceOrderParser_extractsStructuredFields() {
        val monday = LocalDate.of(2026, 3, 2) // Monday
        val sample = "അനിതയുടെ മൂന്ന് ബ്ലൗസ്, ഒന്നിന് 450 രൂപ, വെള്ളിയാഴ്ച കൊടുക്കണം, 500 രൂപ അഡ്വാൻസ് കിട്ടി."
        val parsed = VoiceOrderParser.parse(sample, today = monday)

        assertEquals("അനിത", parsed.suggestedCustomerName)
        assertEquals("BLOUSE", parsed.suggestedGarmentCode)
        assertEquals(3, parsed.suggestedQuantity)
        assertEquals(450_00L, parsed.suggestedUnitRatePaise)
        assertEquals(500_00L, parsed.suggestedAdvancePaise)
        assertNotNull(parsed.suggestedDueDateEpochDay)
        assertEquals(
            DayOfWeek.FRIDAY,
            LocalDate.ofEpochDay(parsed.suggestedDueDateEpochDay!!).dayOfWeek
        )
    }

    @Test
    fun phoneNormalizationSupportsIndianAndInternationalNumbers() {
        assertEquals("919847012345", DateUtils.toWhatsAppDigits("98470 12345"))
        assertEquals("971501234567", DateUtils.toWhatsAppDigits("+971 50 123 4567"))
        assertNull(DateUtils.toWhatsAppDigits(""))
    }
}
