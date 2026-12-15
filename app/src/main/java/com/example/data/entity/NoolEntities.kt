package com.example.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "customers",
    indices = [
        Index(value = ["name"]),
        Index(value = ["normalizedPhone"]),
        Index(value = ["archivedAt"])
    ]
)
data class CustomerEntity(
    @PrimaryKey val id: String,
    val name: String,
    val phone: String? = null,
    val normalizedPhone: String = "",
    val address: String? = null,
    val notes: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val archivedAt: Long? = null
)

@Entity(
    tableName = "wearers",
    foreignKeys = [
        ForeignKey(
            entity = CustomerEntity::class,
            parentColumns = ["id"],
            childColumns = ["customerId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["customerId"]),
        Index(value = ["name"])
    ]
)
data class WearerEntity(
    @PrimaryKey val id: String,
    val customerId: String,
    val name: String,
    val relationship: String = "",
    val notes: String? = null,
    val isSelf: Boolean = false,
    val archivedAt: Long? = null
)

@Entity(
    tableName = "garment_types",
    indices = [Index(value = ["sortOrder"]), Index(value = ["archivedAt"])]
)
data class GarmentTypeEntity(
    @PrimaryKey val id: String,
    val code: String,
    val nameEn: String,
    val nameMl: String,
    val defaultRatePaise: Long,
    val estimatedMinutes: Int,
    val sortOrder: Int = 0,
    val isSystem: Boolean = false,
    val archivedAt: Long? = null
)

@Entity(
    tableName = "measurement_template_fields",
    foreignKeys = [
        ForeignKey(
            entity = GarmentTypeEntity::class,
            parentColumns = ["id"],
            childColumns = ["garmentTypeId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index(value = ["garmentTypeId", "sortOrder"])]
)
data class MeasurementTemplateFieldEntity(
    @PrimaryKey val id: String,
    val garmentTypeId: String,
    val labelEn: String,
    val labelMl: String,
    val unitKind: String = "LENGTH",
    val sortOrder: Int = 0,
    val active: Boolean = true
)

@Entity(
    tableName = "measurement_sets",
    foreignKeys = [
        ForeignKey(
            entity = WearerEntity::class,
            parentColumns = ["id"],
            childColumns = ["wearerId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = GarmentTypeEntity::class,
            parentColumns = ["id"],
            childColumns = ["garmentTypeId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["wearerId", "garmentTypeId", "version"]),
        Index(value = ["garmentTypeId"])
    ]
)
data class MeasurementSetEntity(
    @PrimaryKey val id: String,
    val wearerId: String,
    val garmentTypeId: String,
    val version: Int,
    val measuredAt: Long,
    val notes: String? = null,
    val previousVersionId: String? = null
)

@Entity(
    tableName = "measurement_values",
    foreignKeys = [
        ForeignKey(
            entity = MeasurementSetEntity::class,
            parentColumns = ["id"],
            childColumns = ["measurementSetId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["measurementSetId"])]
)
data class MeasurementValueEntity(
    @PrimaryKey val id: String,
    val measurementSetId: String,
    val fieldId: String,
    val labelSnapshotEn: String,
    val labelSnapshotMl: String,
    val canonicalMicrometers: Long,
    val originalUnit: String
)

@Entity(
    tableName = "orders",
    foreignKeys = [
        ForeignKey(
            entity = CustomerEntity::class,
            parentColumns = ["id"],
            childColumns = ["customerId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["orderNumber"], unique = true),
        Index(value = ["customerId"]),
        Index(value = ["receivedDateEpochDay"]),
        Index(value = ["isDraft"])
    ]
)
data class OrderEntity(
    @PrimaryKey val id: String,
    val orderNumber: String,
    val customerId: String,
    val receivedDateEpochDay: Long,
    val notes: String? = null,
    val isDraft: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long,
    val archivedAt: Long? = null
)

@Entity(
    tableName = "order_items",
    foreignKeys = [
        ForeignKey(
            entity = OrderEntity::class,
            parentColumns = ["id"],
            childColumns = ["orderId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = WearerEntity::class,
            parentColumns = ["id"],
            childColumns = ["wearerId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = GarmentTypeEntity::class,
            parentColumns = ["id"],
            childColumns = ["garmentTypeId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = MeasurementSetEntity::class,
            parentColumns = ["id"],
            childColumns = ["immutableMeasurementSetId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["orderId"]),
        Index(value = ["wearerId"]),
        Index(value = ["garmentTypeId"]),
        Index(value = ["immutableMeasurementSetId"]),
        Index(value = ["dueDateEpochDay"]),
        Index(value = ["status"])
    ]
)
data class OrderItemEntity(
    @PrimaryKey val id: String,
    val orderId: String,
    val wearerId: String,
    val garmentTypeId: String,
    val immutableMeasurementSetId: String? = null,
    val quantity: Int = 1,
    val unitRatePaise: Long,
    val extrasPaise: Long = 0L,
    val discountPaise: Long = 0L,
    val dueDateEpochDay: Long,
    val trialDateEpochDay: Long? = null,
    val status: String = "RECEIVED",
    val instructions: String? = null,
    val cancellationSettlementPaise: Long? = null,
    val isPartiallyMeasured: Boolean = false
)

@Entity(
    tableName = "order_status_history",
    foreignKeys = [
        ForeignKey(
            entity = OrderItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["orderItemId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["orderItemId", "changedAt"])]
)
data class OrderStatusHistoryEntity(
    @PrimaryKey val id: String,
    val orderItemId: String,
    val previousStatus: String?,
    val newStatus: String,
    val changedAt: Long,
    val reason: String? = null
)

@Entity(
    tableName = "payments",
    foreignKeys = [
        ForeignKey(
            entity = OrderEntity::class,
            parentColumns = ["id"],
            childColumns = ["orderId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["orderId"]),
        Index(value = ["paidAtEpochDay"]),
        Index(value = ["idempotencyKey"], unique = true)
    ]
)
data class PaymentEntity(
    @PrimaryKey val id: String,
    val orderId: String,
    val amountPaise: Long,
    val type: String, // RECEIPT, REFUND, REVERSAL
    val method: String, // CASH, UPI, BANK, OTHER
    val paidAtEpochDay: Long,
    val paidAtTimestamp: Long,
    val notes: String? = null,
    val reversalOfId: String? = null,
    val idempotencyKey: String? = null
)

@Entity(
    tableName = "expenses",
    indices = [Index(value = ["expenseDateEpochDay"]), Index(value = ["category"])]
)
data class ExpenseEntity(
    @PrimaryKey val id: String,
    val category: String,
    val amountPaise: Long,
    val expenseDateEpochDay: Long,
    val notes: String? = null,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "design_images",
    foreignKeys = [
        ForeignKey(
            entity = OrderItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["orderItemId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["orderItemId"])]
)
data class DesignImageEntity(
    @PrimaryKey val id: String,
    val orderItemId: String,
    val relativePrivatePath: String,
    val caption: String? = null,
    val type: String = "CLOTH", // CLOTH, REFERENCE, COMPLETED
    val createdAt: Long
)

@Entity(
    tableName = "reminders",
    foreignKeys = [
        ForeignKey(
            entity = OrderItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["orderItemId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["orderItemId"]),
        Index(value = ["schedulingKey"], unique = true)
    ]
)
data class ReminderEntity(
    @PrimaryKey val id: String,
    val orderItemId: String,
    val kind: String, // DAY_BEFORE, DUE_DAY
    val scheduledAtMillis: Long,
    val enabled: Boolean = true,
    val schedulingKey: String
)

@Entity(
    tableName = "work_logs",
    foreignKeys = [
        ForeignKey(
            entity = OrderItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["orderItemId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["orderItemId"]), Index(value = ["loggedAt"])]
)
data class WorkLogEntity(
    @PrimaryKey val id: String,
    val orderItemId: String,
    val durationMinutes: Int,
    val loggedAt: Long,
    val notes: String? = null
)
