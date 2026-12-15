package com.example.data.remote

import androidx.annotation.Keep
import com.example.core.model.DateUtils
import com.example.core.model.MeasurementUnit
import com.example.data.entity.CustomerEntity
import com.example.data.entity.DesignImageEntity
import com.example.data.entity.ExpenseEntity
import com.example.data.entity.GarmentTypeEntity
import com.example.data.entity.MeasurementSetEntity
import com.example.data.entity.MeasurementTemplateFieldEntity
import com.example.data.entity.MeasurementValueEntity
import com.example.data.entity.OrderEntity
import com.example.data.entity.OrderItemEntity
import com.example.data.entity.OrderStatusHistoryEntity
import com.example.data.entity.PaymentEntity
import com.example.data.entity.WearerEntity
import com.example.data.entity.WorkLogEntity
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object FirestoreDateCodec {
    private val isoFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    fun epochDayToIso(epochDay: Long): String =
        LocalDate.ofEpochDay(epochDay).format(isoFormatter)

    fun isoToEpochDay(isoDate: String?, fallback: Long = DateUtils.todayEpochDay()): Long {
        if (isoDate.isNullOrBlank()) return fallback
        return runCatching { LocalDate.parse(isoDate, isoFormatter).toEpochDay() }.getOrDefault(fallback)
    }

    fun timestampToMillis(ts: Timestamp?): Long =
        ts?.toDate()?.time ?: System.currentTimeMillis()

    fun timestampToNullableMillis(ts: Timestamp?): Long? =
        ts?.toDate()?.time

    fun millisToIsoDate(millis: Long): String =
        java.time.Instant.ofEpochMilli(millis)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .format(isoFormatter)

    fun normalizeSearchName(name: String): String =
        name.trim().lowercase(Locale.ROOT)
}

@Keep
@IgnoreExtraProperties
data class FsUserProfile(
    @DocumentId val id: String = "",
    val schemaVersion: Long = 1L,
    val displayName: String? = null,
    val email: String? = null,
    val businessName: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FsBusinessSettings(
    @DocumentId val id: String = "",
    val schemaVersion: Long = 1L,
    val language: String = "ml",
    val currency: String = "INR",
    val defaultUnit: String = "IN",
    val timezone: String = ZoneId.systemDefault().id,
    val tailorName: String? = null,
    val themeMode: String = "SYSTEM",
    val workingDaysCsv: String = "1,2,3,4,5,6",
    val dailyCapacityMinutes: Long = 300L,
    val remindersEnabled: Boolean = true,
    val reminderDayBeforeHour: Long = 18L,
    val reminderDueDayHour: Long = 8L,
    val oldMeasurementWarningDays: Long = 180L,
    val onboardingCompleted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FsCustomer(
    @DocumentId val id: String = "",
    val schemaVersion: Long = 1L,
    val name: String = "",
    val searchName: String = "",
    val phone: String? = null,
    val normalizedPhone: String = "",
    val address: String? = null,
    val notes: String? = null,
    val archivedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toEntity(): CustomerEntity = CustomerEntity(
        id = id,
        name = name,
        phone = phone,
        normalizedPhone = normalizedPhone,
        address = address,
        notes = notes,
        createdAt = FirestoreDateCodec.timestampToMillis(createdAt),
        updatedAt = FirestoreDateCodec.timestampToMillis(updatedAt),
        archivedAt = FirestoreDateCodec.timestampToNullableMillis(archivedAt)
    )
}

@Keep
@IgnoreExtraProperties
data class FsWearer(
    @DocumentId val id: String = "",
    val schemaVersion: Long = 1L,
    val customerId: String = "",
    val name: String = "",
    val relationship: String = "",
    val notes: String? = null,
    val selfWearer: Boolean = false,
    val archivedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toEntity(): WearerEntity = WearerEntity(
        id = id,
        customerId = customerId,
        name = name,
        relationship = relationship,
        notes = notes,
        isSelf = selfWearer,
        archivedAt = FirestoreDateCodec.timestampToNullableMillis(archivedAt)
    )
}

@Keep
@IgnoreExtraProperties
data class FsGarmentType(
    @DocumentId val id: String = "",
    val schemaVersion: Long = 1L,
    val code: String = "",
    val nameEn: String = "",
    val nameMl: String = "",
    val defaultRatePaise: Long = 0L,
    val estimatedMinutes: Long = 90L,
    val sortOrder: Long = 0L,
    val systemType: Boolean = false,
    val archivedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toEntity(): GarmentTypeEntity = GarmentTypeEntity(
        id = id,
        code = code,
        nameEn = nameEn,
        nameMl = nameMl,
        defaultRatePaise = defaultRatePaise,
        estimatedMinutes = estimatedMinutes.toInt(),
        sortOrder = sortOrder.toInt(),
        isSystem = systemType,
        archivedAt = FirestoreDateCodec.timestampToNullableMillis(archivedAt)
    )
}

@Keep
@IgnoreExtraProperties
data class FsMeasurementTemplate(
    @DocumentId val id: String = "",
    val schemaVersion: Long = 1L,
    val garmentTypeId: String = "",
    val version: Long = 1L,
    val fields: List<Map<String, Any?>> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toFieldEntities(): List<MeasurementTemplateFieldEntity> = fields.mapIndexed { idx, map ->
        MeasurementTemplateFieldEntity(
            id = (map["fieldId"] as? String).orEmpty().ifBlank { "${garmentTypeId}_field_$idx" },
            garmentTypeId = garmentTypeId,
            labelEn = (map["labelEn"] as? String).orEmpty(),
            labelMl = (map["labelMl"] as? String).orEmpty(),
            unitKind = (map["unitKind"] as? String) ?: "LENGTH",
            sortOrder = (map["sortOrder"] as? Number)?.toInt() ?: (idx + 1),
            active = (map["active"] as? Boolean) ?: true
        )
    }.sortedBy { it.sortOrder }
}

@Keep
@IgnoreExtraProperties
data class FsMeasurementSet(
    @DocumentId val id: String = "",
    val schemaVersion: Long = 1L,
    val wearerId: String = "",
    val customerId: String = "",
    val garmentTypeId: String = "",
    val templateVersion: Long = 1L,
    val revisionNumber: Long = 1L,
    val previousVersionId: String? = null,
    val measuredDate: String = "",
    val measuredAtMillis: Long = 0L,
    val notes: String? = null,
    val values: List<Map<String, Any?>> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toSetEntity(): MeasurementSetEntity = MeasurementSetEntity(
        id = id,
        wearerId = wearerId,
        garmentTypeId = garmentTypeId,
        version = revisionNumber.toInt().coerceAtLeast(1),
        measuredAt = measuredAtMillis.takeIf { it > 0L } ?: FirestoreDateCodec.timestampToMillis(createdAt),
        notes = notes,
        previousVersionId = previousVersionId
    )

    fun toValueEntities(): List<MeasurementValueEntity> = values.mapIndexed { idx, map ->
        val fieldId = (map["fieldId"] as? String).orEmpty().ifBlank { "f_$idx" }
        val en = (map["labelSnapshotEn"] as? String).orEmpty()
        val ml = (map["labelSnapshotMl"] as? String).orEmpty().ifBlank { en }
        val micro = (map["valueMicrometers"] as? Number)?.toLong() ?: 0L
        val unit = (map["originalUnit"] as? String) ?: MeasurementUnit.INCHES.code
        MeasurementValueEntity(
            id = "${id}_$fieldId",
            measurementSetId = id,
            fieldId = fieldId,
            labelSnapshotEn = en,
            labelSnapshotMl = ml,
            canonicalMicrometers = micro,
            originalUnit = unit
        )
    }
}

@Keep
@IgnoreExtraProperties
data class FsOrder(
    @DocumentId val id: String = "",
    val schemaVersion: Long = 1L,
    val orderNumber: String = "",
    val customerId: String = "",
    val receivedDate: String = "",
    val draft: Boolean = false,
    val notes: String? = null,
    val archivedAt: Timestamp? = null,
    val version: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toEntity(): OrderEntity = OrderEntity(
        id = id,
        orderNumber = orderNumber,
        customerId = customerId,
        receivedDateEpochDay = FirestoreDateCodec.isoToEpochDay(receivedDate),
        notes = notes,
        isDraft = draft,
        createdAt = FirestoreDateCodec.timestampToMillis(createdAt),
        updatedAt = FirestoreDateCodec.timestampToMillis(updatedAt),
        archivedAt = FirestoreDateCodec.timestampToNullableMillis(archivedAt)
    )
}

@Keep
@IgnoreExtraProperties
data class FsOrderItem(
    @DocumentId val id: String = "",
    val schemaVersion: Long = 1L,
    val orderId: String = "",
    val customerId: String = "",
    val wearerId: String = "",
    val garmentTypeId: String = "",
    val garmentLabelSnapshot: String = "",
    val measurementSetId: String? = null,
    val quantity: Long = 1L,
    val unitRatePaise: Long = 0L,
    val extrasPaise: Long = 0L,
    val discountPaise: Long = 0L,
    val dueDate: String = "",
    val trialDate: String? = null,
    val status: String = "RECEIVED",
    val instructions: String? = null,
    val cancellationSettlementPaise: Long? = null,
    val partiallyMeasured: Boolean = false,
    val version: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toEntity(): OrderItemEntity = OrderItemEntity(
        id = id,
        orderId = orderId,
        wearerId = wearerId,
        garmentTypeId = garmentTypeId,
        immutableMeasurementSetId = measurementSetId,
        quantity = quantity.toInt().coerceAtLeast(1),
        unitRatePaise = unitRatePaise,
        extrasPaise = extrasPaise,
        discountPaise = discountPaise,
        dueDateEpochDay = FirestoreDateCodec.isoToEpochDay(dueDate),
        trialDateEpochDay = trialDate?.let { FirestoreDateCodec.isoToEpochDay(it) },
        status = status,
        instructions = instructions,
        cancellationSettlementPaise = cancellationSettlementPaise,
        isPartiallyMeasured = partiallyMeasured
    )
}

@Keep
@IgnoreExtraProperties
data class FsStatusHistory(
    @DocumentId val id: String = "",
    val schemaVersion: Long = 1L,
    val orderId: String = "",
    val orderItemId: String = "",
    val previousStatus: String? = null,
    val newStatus: String = "RECEIVED",
    @ServerTimestamp val changedAt: Timestamp? = null,
    val changedAtMillis: Long = 0L,
    val reason: String? = null
) {
    fun toEntity(): OrderStatusHistoryEntity = OrderStatusHistoryEntity(
        id = id,
        orderItemId = orderItemId,
        previousStatus = previousStatus,
        newStatus = newStatus,
        changedAt = changedAtMillis.takeIf { it > 0L } ?: FirestoreDateCodec.timestampToMillis(changedAt),
        reason = reason
    )
}

@Keep
@IgnoreExtraProperties
data class FsPayment(
    @DocumentId val id: String = "",
    val schemaVersion: Long = 1L,
    val orderId: String = "",
    val customerId: String = "",
    val amountPaise: Long = 0L,
    val type: String = "RECEIPT",
    val method: String = "CASH",
    val paidDate: String = "",
    val paidAtMillis: Long = 0L,
    val notes: String? = null,
    val reversalOfId: String? = null,
    val operationId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toEntity(): PaymentEntity = PaymentEntity(
        id = id,
        orderId = orderId,
        amountPaise = amountPaise,
        type = type,
        method = method,
        paidAtEpochDay = FirestoreDateCodec.isoToEpochDay(paidDate),
        paidAtTimestamp = paidAtMillis.takeIf { it > 0L } ?: FirestoreDateCodec.timestampToMillis(createdAt),
        notes = notes,
        reversalOfId = reversalOfId,
        idempotencyKey = operationId.takeIf { it.isNotBlank() }
    )
}

@Keep
@IgnoreExtraProperties
data class FsExpense(
    @DocumentId val id: String = "",
    val schemaVersion: Long = 1L,
    val category: String = "OTHER",
    val amountPaise: Long = 0L,
    val expenseDate: String = "",
    val notes: String? = null,
    val archivedAt: Timestamp? = null,
    val version: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toEntity(): ExpenseEntity = ExpenseEntity(
        id = id,
        category = category,
        amountPaise = amountPaise,
        expenseDateEpochDay = FirestoreDateCodec.isoToEpochDay(expenseDate),
        notes = notes,
        createdAt = FirestoreDateCodec.timestampToMillis(createdAt),
        updatedAt = FirestoreDateCodec.timestampToMillis(updatedAt)
    )
}

@Keep
@IgnoreExtraProperties
data class FsDesignImage(
    @DocumentId val id: String = "",
    val schemaVersion: Long = 1L,
    val orderId: String = "",
    val orderItemId: String = "",
    val kind: String = "CLOTH",
    val caption: String? = null,
    val storagePath: String? = null,
    val localFileName: String? = null,
    val contentType: String = "image/jpeg",
    val sizeBytes: Long = 0L,
    val uploadState: String = "LOCAL_ONLY",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toEntity(ownerUid: String): DesignImageEntity {
        val safeFile = localFileName.orEmpty().ifBlank { "$id.jpg" }
        val relPath = "design_images/$ownerUid/$safeFile"
        return DesignImageEntity(
            id = id,
            orderItemId = orderItemId,
            relativePrivatePath = relPath,
            caption = caption,
            type = kind,
            createdAt = FirestoreDateCodec.timestampToMillis(createdAt)
        )
    }
}

@Keep
@IgnoreExtraProperties
data class FsWorkLog(
    @DocumentId val id: String = "",
    val schemaVersion: Long = 1L,
    val orderId: String = "",
    val orderItemId: String = "",
    val durationMinutes: Long = 0L,
    val loggedDate: String = "",
    val loggedAtMillis: Long = 0L,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toEntity(): WorkLogEntity = WorkLogEntity(
        id = id,
        orderItemId = orderItemId,
        durationMinutes = durationMinutes.toInt().coerceAtLeast(1),
        loggedAt = loggedAtMillis.takeIf { it > 0L } ?: FirestoreDateCodec.timestampToMillis(createdAt),
        notes = notes
    )
}
