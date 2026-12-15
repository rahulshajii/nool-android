package com.example.data.repository

import com.example.core.database.NoolDatabase
import com.example.core.firebase.NetworkMonitor
import com.example.core.model.AggregateOrderStatus
import com.example.core.model.DateUtils
import com.example.core.model.DesignImageType
import com.example.core.model.ExpenseCategory
import com.example.core.model.MeasurementUnit
import com.example.core.model.OrderCalculators
import com.example.core.model.OrderFinanceSummary
import com.example.core.model.OrderItemStatus
import com.example.core.model.PaymentMethod
import com.example.core.model.PaymentType
import com.example.core.notifications.ReminderScheduler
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
import com.example.data.preferences.PreferencesRepository
import com.example.data.preferences.UserPreferences
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

data class OrderItemDetail(
    val item: OrderItemEntity,
    val wearerName: String,
    val garmentType: GarmentTypeEntity?,
    val effectiveChargePaise: Long,
    val statusEnum: OrderItemStatus,
    val isOverdue: Boolean
)

data class OrderSummaryModel(
    val order: OrderEntity,
    val customer: CustomerEntity?,
    val items: List<OrderItemDetail>,
    val payments: List<PaymentEntity>,
    val finance: OrderFinanceSummary,
    val aggregateStatus: AggregateOrderStatus,
    val nextOutstandingDueDateEpochDay: Long?,
    val isOverdue: Boolean
)

data class MeasurementSetWithValues(
    val set: MeasurementSetEntity,
    val garmentType: GarmentTypeEntity?,
    val values: List<MeasurementValueEntity>
)

data class NewOrderItemInput(
    val wearerId: String,
    val garmentTypeId: String,
    val immutableMeasurementSetId: String?,
    val quantity: Int,
    val unitRatePaise: Long,
    val extrasPaise: Long = 0L,
    val discountPaise: Long = 0L,
    val dueDateEpochDay: Long,
    val trialDateEpochDay: Long? = null,
    val instructions: String? = null,
    val isPartiallyMeasured: Boolean = false
)

data class MeasurementFieldValueInput(
    val fieldId: String,
    val labelSnapshotEn: String,
    val labelSnapshotMl: String,
    val canonicalMicrometers: Long,
    val originalUnit: MeasurementUnit
)

sealed class PaymentValidationResult {
    data class Success(val payment: PaymentEntity) : PaymentValidationResult()
    data class DuplicateIgnored(val existing: PaymentEntity) : PaymentValidationResult()
    data class Error(val reasonCode: String, val detailPaise: Long = 0L) : PaymentValidationResult()
}

/**
 * Authoritative Cloud Firestore facade scoped to a single authenticated Firebase UID (`users/{uid}`).
 * Composes focused repositories while maintaining a clean API for NoolViewModel and all screens.
 */
class NoolRepository(
    val firestore: FirebaseFirestore,
    val ownerUid: String,
    val localDatabase: NoolDatabase,
    val syncStateRepository: SyncStateRepository,
    val networkMonitor: NetworkMonitor,
    private val preferencesRepository: PreferencesRepository,
    private val reminderScheduler: ReminderScheduler
) {
    val settingsRepository = SettingsRepository(firestore, ownerUid, syncStateRepository)
    val customerRepository = CustomerRepository(firestore, ownerUid, syncStateRepository)
    val measurementRepository = MeasurementRepository(firestore, ownerUid, syncStateRepository, customerRepository)
    val orderRepository = OrderRepository(firestore, ownerUid, syncStateRepository, networkMonitor)
    val paymentRepository = PaymentRepository(firestore, ownerUid, syncStateRepository, networkMonitor)
    val expenseRepository = ExpenseRepository(firestore, ownerUid, syncStateRepository)

    suspend fun initializeOwnerWorkspace(): Result<Boolean> {
        val result = settingsRepository.ensureOwnerProfileAndSeedDefaults()
        // Sync cloud business settings down to local DataStore on new-device sign-in
        val cloudSettings = settingsRepository.fetchBusinessSettings()
        if (cloudSettings != null) {
            val localPrefs = preferencesRepository.getSnapshot()
            preferencesRepository.restoreAll(cloudSettings.toUserPreferences(localPrefs.appLockEnabled))
        }
        return result
    }

    suspend fun pushPreferencesToCloud(prefs: UserPreferences) {
        settingsRepository.saveBusinessSettings(prefs)
    }

    suspend fun verifyServerSync(): Result<Unit> = settingsRepository.verifyServerSync()

    // ---- Realtime Firestore Streams ----

    fun observeActiveCustomers(): Flow<List<CustomerEntity>> = customerRepository.observeActiveCustomers()
    fun observeAllCustomers(): Flow<List<CustomerEntity>> = customerRepository.observeAllCustomers()
    fun observeAllActiveWearers(): Flow<List<WearerEntity>> = customerRepository.observeAllActiveWearers()
    fun observeActiveGarmentTypes(): Flow<List<GarmentTypeEntity>> = measurementRepository.observeActiveGarmentTypes()
    fun observeAllGarmentTypes(): Flow<List<GarmentTypeEntity>> = measurementRepository.observeAllGarmentTypes()
    fun observeAllTemplateFields(): Flow<List<MeasurementTemplateFieldEntity>> =
        measurementRepository.observeAllTemplateFields()
    fun observeAllMeasurementSetsWithValues(): Flow<List<MeasurementSetWithValues>> =
        measurementRepository.observeAllMeasurementSetsWithValues()
    fun observeAllPayments(): Flow<List<PaymentEntity>> = paymentRepository.observeAllPayments()
    fun observeAllExpenses(): Flow<List<ExpenseEntity>> = expenseRepository.observeAllExpenses()
    fun observeAllWorkLogs(): Flow<List<WorkLogEntity>> = orderRepository.observeAllWorkLogs()
    fun observeAllDesignImages(): Flow<List<DesignImageEntity>> = orderRepository.observeAllDesignImages()

    fun observeStatusHistoryForOrder(orderId: String): Flow<List<OrderStatusHistoryEntity>> =
        orderRepository.observeStatusHistoryForOrder(orderId)

    fun observeDesignImagesForOrder(orderId: String): Flow<List<DesignImageEntity>> =
        orderRepository.observeDesignImagesForOrder(orderId)

    fun observeAllOrderSummaries(): Flow<List<OrderSummaryModel>> {
        return combine(
            orderRepository.observeAllOrders(),
            orderRepository.observeAllOrderItems(),
            paymentRepository.observeAllPayments(),
            customerRepository.observeAllCustomers(),
            customerRepository.observeAllWearers(),
            measurementRepository.observeAllGarmentTypes()
        ) { raw ->
            @Suppress("UNCHECKED_CAST")
            val orders = raw[0] as List<OrderEntity>
            @Suppress("UNCHECKED_CAST")
            val items = raw[1] as List<OrderItemEntity>
            @Suppress("UNCHECKED_CAST")
            val payments = raw[2] as List<PaymentEntity>
            @Suppress("UNCHECKED_CAST")
            val customers = raw[3] as List<CustomerEntity>
            @Suppress("UNCHECKED_CAST")
            val wearers = raw[4] as List<WearerEntity>
            @Suppress("UNCHECKED_CAST")
            val garments = raw[5] as List<GarmentTypeEntity>

            val today = DateUtils.todayEpochDay()
            val customerMap = customers.associateBy { it.id }
            val wearerMap = wearers.associateBy { it.id }
            val garmentMap = garments.associateBy { it.id }
            val itemsByOrder = items.groupBy { it.orderId }
            val paymentsByOrder = payments.groupBy { it.orderId }

            orders.map { order ->
                val orderItems = itemsByOrder[order.id].orEmpty().map { item ->
                    val statusEnum = OrderItemStatus.fromCode(item.status)
                    val charge = OrderCalculators.calculateItemChargePaise(
                        quantity = item.quantity,
                        unitRatePaise = item.unitRatePaise,
                        extrasPaise = item.extrasPaise,
                        discountPaise = item.discountPaise,
                        status = statusEnum,
                        cancellationSettlementPaise = item.cancellationSettlementPaise
                    )
                    OrderItemDetail(
                        item = item,
                        wearerName = wearerMap[item.wearerId]?.name ?: "",
                        garmentType = garmentMap[item.garmentTypeId],
                        effectiveChargePaise = charge,
                        statusEnum = statusEnum,
                        isOverdue = !order.isDraft && OrderCalculators.isItemOverdue(
                            status = statusEnum,
                            dueDateEpochDay = item.dueDateEpochDay,
                            todayEpochDay = today
                        )
                    )
                }

                val orderPayments = paymentsByOrder[order.id].orEmpty()
                val finance = OrderCalculators.calculateOrderFinance(
                    itemChargesPaise = orderItems.map { it.effectiveChargePaise },
                    payments = orderPayments.map { PaymentType.fromCode(it.type) to it.amountPaise }
                )
                val aggregateStatus = OrderCalculators.deriveAggregateStatus(
                    isDraft = order.isDraft,
                    itemStatuses = orderItems.map { it.statusEnum }
                )
                val nextDue = orderItems
                    .filter { it.statusEnum.isActive() }
                    .minOfOrNull { it.item.dueDateEpochDay }
                    ?: orderItems.maxOfOrNull { it.item.dueDateEpochDay }

                OrderSummaryModel(
                    order = order,
                    customer = customerMap[order.customerId],
                    items = orderItems,
                    payments = orderPayments,
                    finance = finance,
                    aggregateStatus = aggregateStatus,
                    nextOutstandingDueDateEpochDay = nextDue,
                    isOverdue = orderItems.any { it.isOverdue }
                )
            }
        }
    }

    // ---- Customers & Wearers ----

    suspend fun findPotentialDuplicateCustomers(
        name: String,
        phone: String?,
        excludeId: String? = null
    ): List<CustomerEntity> = customerRepository.findPotentialDuplicateCustomers(name, phone, excludeId)

    suspend fun createCustomerWithSelfWearer(
        name: String,
        phone: String?,
        address: String?,
        notes: String?,
        selfRelationshipLabel: String = "Self"
    ): Pair<CustomerEntity, WearerEntity> =
        customerRepository.createCustomerWithSelfWearer(name, phone, address, notes, selfRelationshipLabel).getOrThrow()

    suspend fun updateCustomer(
        customerId: String,
        name: String,
        phone: String?,
        address: String?,
        notes: String?
    ) {
        customerRepository.updateCustomer(customerId, name, phone, address, notes)
    }

    suspend fun setCustomerArchived(customerId: String, archived: Boolean) {
        customerRepository.setCustomerArchived(customerId, archived)
    }

    suspend fun addWearer(
        customerId: String,
        name: String,
        relationship: String,
        notes: String?
    ): WearerEntity = customerRepository.addWearer(customerId, name, relationship, notes).getOrThrow()

    // ---- Templates & Measurements ----

    suspend fun saveGarmentType(
        id: String?,
        nameEn: String,
        nameMl: String,
        defaultRatePaise: Long,
        estimatedMinutes: Int
    ): Result<GarmentTypeEntity> =
        measurementRepository.saveGarmentType(id, nameEn, nameMl, defaultRatePaise, estimatedMinutes)

    suspend fun addTemplateField(
        garmentTypeId: String,
        labelEn: String,
        labelMl: String
    ): Result<MeasurementTemplateFieldEntity> =
        measurementRepository.addTemplateField(garmentTypeId, labelEn, labelMl)

    suspend fun updateTemplateField(field: MeasurementTemplateFieldEntity): Result<Unit> =
        measurementRepository.updateTemplateField(field)

    suspend fun saveNewMeasurementRevision(
        wearerId: String,
        garmentTypeId: String,
        values: List<MeasurementFieldValueInput>,
        notes: String?,
        measuredAt: Long = System.currentTimeMillis()
    ): MeasurementSetEntity =
        measurementRepository.saveNewMeasurementRevision(wearerId, garmentTypeId, values, notes, measuredAt).getOrThrow()

    // ---- Orders, Payments, Expenses, Photos, Work Logs ----

    suspend fun createOrderAtomically(
        customerId: String,
        receivedDateEpochDay: Long,
        notes: String?,
        isDraft: Boolean,
        items: List<NewOrderItemInput>,
        advanceAmountPaise: Long = 0L,
        advanceMethod: PaymentMethod = PaymentMethod.CASH,
        advanceNotes: String? = null
    ): OrderEntity = orderRepository.createOrderAtomically(
        customerId = customerId,
        receivedDateEpochDay = receivedDateEpochDay,
        notes = notes,
        isDraft = isDraft,
        items = items,
        advanceAmountPaise = advanceAmountPaise,
        advanceMethod = advanceMethod,
        advanceNotes = advanceNotes
    ).getOrThrow()

    suspend fun confirmDraftOrder(orderId: String) {
        orderRepository.confirmDraftOrder(orderId)
    }

    suspend fun updateOrderItemStatus(
        orderItemId: String,
        newStatus: OrderItemStatus,
        reason: String? = null,
        cancellationSettlementPaise: Long? = null
    ) {
        orderRepository.updateOrderItemStatus(orderItemId, newStatus, reason, cancellationSettlementPaise)
    }

    suspend fun updateOrderItemDueDate(
        orderItemId: String,
        newDueDateEpochDay: Long,
        newTrialDateEpochDay: Long? = null
    ) {
        orderRepository.updateOrderItemDueDate(orderItemId, newDueDateEpochDay, newTrialDateEpochDay)
    }

    suspend fun recordPaymentTransaction(
        orderId: String,
        amountPaise: Long,
        type: PaymentType,
        method: PaymentMethod,
        paidAtEpochDay: Long = DateUtils.todayEpochDay(),
        notes: String? = null,
        reversalOfId: String? = null,
        idempotencyKey: String? = null
    ): PaymentValidationResult = paymentRepository.recordPaymentTransaction(
        orderId = orderId,
        amountPaise = amountPaise,
        type = type,
        method = method,
        paidAtEpochDay = paidAtEpochDay,
        notes = notes,
        reversalOfId = reversalOfId,
        idempotencyKey = idempotencyKey
    )

    suspend fun saveExpense(
        id: String?,
        category: ExpenseCategory,
        amountPaise: Long,
        expenseDateEpochDay: Long,
        notes: String?
    ) {
        expenseRepository.saveExpense(id, category, amountPaise, expenseDateEpochDay, notes)
    }

    suspend fun deleteExpense(id: String) {
        expenseRepository.archiveExpense(id)
    }

    suspend fun attachDesignImage(
        orderId: String,
        orderItemId: String,
        localFileName: String,
        sizeBytes: Long,
        type: DesignImageType,
        caption: String?
    ): DesignImageEntity = orderRepository.attachDesignImage(
        orderId = orderId,
        orderItemId = orderItemId,
        localFileName = localFileName,
        sizeBytes = sizeBytes,
        type = type,
        caption = caption
    ).getOrThrow()

    suspend fun removeDesignImage(imageId: String): DesignImageEntity? =
        orderRepository.removeDesignImage(imageId).getOrNull()

    suspend fun addWorkLog(orderId: String, orderItemId: String, durationMinutes: Int, notes: String?) {
        orderRepository.addWorkLog(orderId, orderItemId, durationMinutes, notes)
    }

    suspend fun rescheduleRemindersFromSummaries(summaries: List<OrderSummaryModel>) {
        reminderScheduler.rescheduleFromOrderSummaries(summaries, preferencesRepository.getSnapshot())
    }
}
