package com.example.data.repository

import com.example.core.firebase.NetworkMonitor
import com.example.core.firebase.OperationType
import com.example.core.firebase.classifyFirestoreError
import com.example.core.firebase.handleFirestoreError
import com.example.core.model.DateUtils
import com.example.core.model.DesignImageType
import com.example.core.model.ExpenseCategory
import com.example.core.model.OrderCalculators
import com.example.core.model.OrderItemStatus
import com.example.core.model.PaymentMethod
import com.example.core.model.PaymentType
import com.example.data.entity.DesignImageEntity
import com.example.data.entity.ExpenseEntity
import com.example.data.entity.OrderEntity
import com.example.data.entity.OrderItemEntity
import com.example.data.entity.OrderStatusHistoryEntity
import com.example.data.entity.PaymentEntity
import com.example.data.entity.WorkLogEntity
import com.example.data.remote.FirestoreDateCodec
import com.example.data.remote.FsDesignImage
import com.example.data.remote.FsExpense
import com.example.data.remote.FsOrder
import com.example.data.remote.FsOrderItem
import com.example.data.remote.FsPayment
import com.example.data.remote.FsStatusHistory
import com.example.data.remote.FsWorkLog
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.util.Locale
import java.util.UUID

class OrderRepository(
    private val db: FirebaseFirestore,
    private val ownerUid: String,
    private val syncState: SyncStateRepository,
    private val networkMonitor: NetworkMonitor,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val ownerRef get() = userDoc(db, ownerUid)
    private val ordersCol get() = ownerRef.collection("orders")
    private val itemsCol get() = ownerRef.collection("orderItems")
    private val historyCol get() = ownerRef.collection("statusHistory")
    private val paymentsCol get() = ownerRef.collection("payments")
    private val designsCol get() = ownerRef.collection("designImages")
    private val workLogsCol get() = ownerRef.collection("workLogs")
    private val garmentTypesCol get() = ownerRef.collection("garmentTypes")

    private fun requireOwner(): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == ownerUid) { "Signed-in user changed; refusing cross-user access." }
        return uid
    }

    fun observeAllOrders(): Flow<List<OrderEntity>> =
        ordersCol.orderBy("receivedDate", Query.Direction.DESCENDING)
            .observeCollection(ownerUid, "orders", ordersCol.path, FsOrder::class.java, syncState, auth)
            .map { list -> list.filter { it.archivedAt == null }.map { it.toEntity() } }

    fun observeAllOrderItems(): Flow<List<OrderItemEntity>> =
        itemsCol
            .observeCollection(ownerUid, "orderItems", itemsCol.path, FsOrderItem::class.java, syncState, auth)
            .map { list -> list.map { it.toEntity() } }

    fun observeStatusHistoryForOrder(orderId: String): Flow<List<OrderStatusHistoryEntity>> =
        historyCol.whereEqualTo("orderId", orderId)
            .observeCollection(ownerUid, "statusHistory_$orderId", historyCol.path, FsStatusHistory::class.java, syncState, auth)
            .map { list -> list.sortedByDescending { it.changedAtMillis }.map { it.toEntity() } }

    fun observeDesignImagesForOrder(orderId: String): Flow<List<DesignImageEntity>> =
        designsCol.whereEqualTo("orderId", orderId)
            .observeCollection(ownerUid, "designImages_$orderId", designsCol.path, FsDesignImage::class.java, syncState, auth)
            .map { list -> list.map { it.toEntity(ownerUid) } }

    fun observeAllDesignImages(): Flow<List<DesignImageEntity>> =
        designsCol
            .observeCollection(ownerUid, "designImages", designsCol.path, FsDesignImage::class.java, syncState, auth)
            .map { list -> list.map { it.toEntity(ownerUid) } }

    fun observeAllWorkLogs(): Flow<List<WorkLogEntity>> =
        workLogsCol
            .observeCollection(ownerUid, "workLogs", workLogsCol.path, FsWorkLog::class.java, syncState, auth)
            .map { list -> list.sortedByDescending { it.loggedAtMillis }.map { it.toEntity() } }

    /**
     * Generates a human-friendly cloth tag order number derived from a random UUID suffix
     * (e.g. NOOL-2026-A9F4C2), avoiding offline sequential counter collisions.
     */
    suspend fun generateOrderNumber(year: Int = LocalDate.now().year, orderId: String): String {
        val cleanHex = orderId.replace("-", "").uppercase(Locale.ROOT)
        var candidate = "NOOL-$year-${cleanHex.take(6)}"
        if (networkMonitor.isOnline()) {
            val dup = runCatching {
                ordersCol.whereEqualTo("orderNumber", candidate).limit(1).get().await()
            }.getOrNull()
            if (dup != null && !dup.isEmpty) {
                candidate = "NOOL-$year-${UUID.randomUUID().toString().replace("-", "").uppercase(Locale.ROOT).take(8)}"
            }
        }
        return candidate
    }

    /**
     * Creates Order + OrderItems + initial StatusHistory + optional Advance Payment in a single
     * atomic Firestore WriteBatch with stable pre-generated UUIDs.
     */
    suspend fun createOrderAtomically(
        customerId: String,
        receivedDateEpochDay: Long,
        notes: String?,
        isDraft: Boolean,
        items: List<NewOrderItemInput>,
        advanceAmountPaise: Long = 0L,
        advanceMethod: PaymentMethod = PaymentMethod.CASH,
        advanceNotes: String? = null
    ): Result<OrderEntity> {
        require(items.isNotEmpty()) { "Order must contain at least one item" }
        val orderId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()

        return try {
            requireOwner()
            val receivedDateIso = FirestoreDateCodec.epochDayToIso(receivedDateEpochDay)
            val orderNumber = generateOrderNumber(LocalDate.ofEpochDay(receivedDateEpochDay).year, orderId)
            val cleanNotes = notes?.trim()?.take(1000)?.takeIf { it.isNotEmpty() }

            // Fetch garment names for immutable garmentLabelSnapshot
            val garmentLabels = runCatching {
                garmentTypesCol.get().await().documents.associate { doc ->
                    doc.id to (doc.getString("nameEn") ?: doc.getString("nameMl") ?: "Garment")
                }
            }.getOrDefault(emptyMap())

            val batch = db.batch()
            val orderRef = ordersCol.document(orderId)
            batch.set(
                orderRef,
                mapOf(
                    "schemaVersion" to 1L,
                    "orderNumber" to orderNumber,
                    "customerId" to customerId,
                    "receivedDate" to receivedDateIso,
                    "draft" to isDraft,
                    "notes" to cleanNotes,
                    "version" to 1L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).stripNulls()
            )

            items.forEach { input ->
                val itemId = UUID.randomUUID().toString()
                val qty = input.quantity.coerceIn(1, 500)
                val unitRate = input.unitRatePaise.coerceIn(0L, 100_000_000L)
                val extras = input.extrasPaise.coerceIn(0L, 100_000_000L)
                val maxDiscount = qty.toLong() * unitRate + extras
                val discount = input.discountPaise.coerceIn(0L, maxDiscount)
                val labelSnap = (garmentLabels[input.garmentTypeId] ?: "Garment").take(120)

                val itemRef = itemsCol.document(itemId)
                batch.set(
                    itemRef,
                    mapOf(
                        "schemaVersion" to 1L,
                        "orderId" to orderId,
                        "customerId" to customerId,
                        "wearerId" to input.wearerId,
                        "garmentTypeId" to input.garmentTypeId,
                        "garmentLabelSnapshot" to labelSnap,
                        "measurementSetId" to input.immutableMeasurementSetId,
                        "quantity" to qty.toLong(),
                        "unitRatePaise" to unitRate,
                        "extrasPaise" to extras,
                        "discountPaise" to discount,
                        "dueDate" to FirestoreDateCodec.epochDayToIso(input.dueDateEpochDay),
                        "trialDate" to input.trialDateEpochDay?.let { FirestoreDateCodec.epochDayToIso(it) },
                        "status" to OrderItemStatus.RECEIVED.code,
                        "instructions" to input.instructions?.trim()?.take(1000)?.takeIf { it.isNotEmpty() },
                        "partiallyMeasured" to (input.isPartiallyMeasured || input.immutableMeasurementSetId == null),
                        "version" to 1L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).stripNulls()
                )

                val historyId = UUID.randomUUID().toString()
                batch.set(
                    historyCol.document(historyId),
                    mapOf(
                        "schemaVersion" to 1L,
                        "orderId" to orderId,
                        "orderItemId" to itemId,
                        "newStatus" to OrderItemStatus.RECEIVED.code,
                        "changedAt" to FieldValue.serverTimestamp(),
                        "changedAtMillis" to now,
                        "reason" to if (isDraft) "Saved as draft" else "Order created"
                    )
                )
            }

            if (advanceAmountPaise > 0L) {
                val opId = "advance_$orderId"
                batch.set(
                    paymentsCol.document(opId),
                    mapOf(
                        "schemaVersion" to 1L,
                        "orderId" to orderId,
                        "customerId" to customerId,
                        "amountPaise" to advanceAmountPaise.coerceAtMost(100_000_000L),
                        "type" to PaymentType.RECEIPT.code,
                        "method" to advanceMethod.code,
                        "paidDate" to receivedDateIso,
                        "paidAtMillis" to now,
                        "notes" to (advanceNotes?.trim()?.take(500)?.takeIf { it.isNotEmpty() } ?: "Advance"),
                        "operationId" to opId,
                        "createdAt" to FieldValue.serverTimestamp()
                    ).stripNulls()
                )
            }

            batch.commit().await()
            syncState.reportWriteSuccess(serverConfirmed = false)

            Result.success(
                OrderEntity(
                    id = orderId,
                    orderNumber = orderNumber,
                    customerId = customerId,
                    receivedDateEpochDay = receivedDateEpochDay,
                    notes = cleanNotes,
                    isDraft = isDraft,
                    createdAt = now,
                    updatedAt = now
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "${ordersCol.path}/$orderId")
            syncState.reportError(classifyFirestoreError(e), e.localizedMessage ?: "Failed to create order")
            Result.failure(e)
        }
    }

    suspend fun confirmDraftOrder(orderId: String): Result<Unit> {
        return try {
            requireOwner()
            val ref = ordersCol.document(orderId)
            val snap = ref.get().await()
            val existing = snap.toObject(FsOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Order not found"))
            if (!existing.draft) return Result.success(Unit)
            ref.update(
                mapOf(
                    "draft" to false,
                    "version" to (existing.version + 1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            syncState.reportWriteSuccess(serverConfirmed = false)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "${ordersCol.path}/$orderId")
            syncState.reportError(classifyFirestoreError(e), e.localizedMessage ?: "Failed to confirm draft order")
            Result.failure(e)
        }
    }

    suspend fun updateOrderItemStatus(
        orderItemId: String,
        newStatus: OrderItemStatus,
        reason: String? = null,
        cancellationSettlementPaise: Long? = null
    ): Result<Unit> {
        return try {
            requireOwner()
            val itemRef = itemsCol.document(orderItemId)
            val itemSnap = itemRef.get().await()
            val existing = itemSnap.toObject(FsOrderItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Order item not found"))

            val settlement = if (newStatus == OrderItemStatus.CANCELLED) {
                (cancellationSettlementPaise ?: 0L).coerceIn(0L, 100_000_000L)
            } else {
                null
            }
            val now = System.currentTimeMillis()
            val batch = db.batch()
            batch.update(
                itemRef,
                mapOf(
                    "status" to newStatus.code,
                    "cancellationSettlementPaise" to settlement,
                    "version" to (existing.version + 1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                historyCol.document(UUID.randomUUID().toString()),
                mapOf(
                    "schemaVersion" to 1L,
                    "orderId" to existing.orderId,
                    "orderItemId" to orderItemId,
                    "previousStatus" to existing.status,
                    "newStatus" to newStatus.code,
                    "changedAt" to FieldValue.serverTimestamp(),
                    "changedAtMillis" to now,
                    "reason" to reason?.trim()?.take(300)?.takeIf { it.isNotEmpty() }
                ).stripNulls()
            )
            batch.commit().await()
            syncState.reportWriteSuccess(serverConfirmed = false)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "${itemsCol.path}/$orderItemId")
            syncState.reportError(classifyFirestoreError(e), e.localizedMessage ?: "Failed to update item status")
            Result.failure(e)
        }
    }

    suspend fun updateOrderItemDueDate(
        orderItemId: String,
        newDueDateEpochDay: Long,
        newTrialDateEpochDay: Long? = null
    ): Result<Unit> {
        return try {
            requireOwner()
            val itemRef = itemsCol.document(orderItemId)
            val snap = itemRef.get().await()
            val existing = snap.toObject(FsOrderItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Order item not found"))

            val trialIso = newTrialDateEpochDay?.let { FirestoreDateCodec.epochDayToIso(it) } ?: existing.trialDate
            itemRef.update(
                mapOf(
                    "dueDate" to FirestoreDateCodec.epochDayToIso(newDueDateEpochDay),
                    "trialDate" to trialIso,
                    "version" to (existing.version + 1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            syncState.reportWriteSuccess(serverConfirmed = false)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "${itemsCol.path}/$orderItemId")
            syncState.reportError(classifyFirestoreError(e), e.localizedMessage ?: "Failed to update delivery date")
            Result.failure(e)
        }
    }

    suspend fun attachDesignImage(
        orderId: String,
        orderItemId: String,
        localFileName: String,
        sizeBytes: Long,
        type: DesignImageType,
        caption: String?
    ): Result<DesignImageEntity> {
        val imageId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val cleanCaption = caption?.trim()?.take(300)?.takeIf { it.isNotEmpty() }
        val safeFileName = localFileName.trim().take(160)

        return try {
            requireOwner()
            designsCol.document(imageId).set(
                mapOf(
                    "schemaVersion" to 1L,
                    "orderId" to orderId,
                    "orderItemId" to orderItemId,
                    "kind" to type.code,
                    "caption" to cleanCaption,
                    "localFileName" to safeFileName,
                    "contentType" to "image/jpeg",
                    "sizeBytes" to sizeBytes.coerceIn(0L, 10_485_760L),
                    "uploadState" to "LOCAL_ONLY",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).stripNulls()
            ).await()
            syncState.reportWriteSuccess(serverConfirmed = false)
            Result.success(
                DesignImageEntity(
                    id = imageId,
                    orderItemId = orderItemId,
                    relativePrivatePath = "design_images/$ownerUid/$safeFileName",
                    caption = cleanCaption,
                    type = type.code,
                    createdAt = now
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "${designsCol.path}/$imageId")
            syncState.reportError(classifyFirestoreError(e), e.localizedMessage ?: "Failed to attach photo")
            Result.failure(e)
        }
    }

    suspend fun removeDesignImage(imageId: String): Result<DesignImageEntity?> {
        return try {
            requireOwner()
            val ref = designsCol.document(imageId)
            val snap = ref.get().await()
            val existing = snap.takeIf { it.exists() }
                ?.toObject(FsDesignImage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.toEntity(ownerUid)
            ref.delete().await()
            syncState.reportWriteSuccess(serverConfirmed = false)
            Result.success(existing)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "${designsCol.path}/$imageId")
            syncState.reportError(classifyFirestoreError(e), e.localizedMessage ?: "Failed to remove photo")
            Result.failure(e)
        }
    }

    suspend fun addWorkLog(
        orderId: String,
        orderItemId: String,
        durationMinutes: Int,
        notes: String?
    ): Result<Unit> {
        if (durationMinutes <= 0) return Result.success(Unit)
        val logId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        return try {
            requireOwner()
            workLogsCol.document(logId).set(
                mapOf(
                    "schemaVersion" to 1L,
                    "orderId" to orderId,
                    "orderItemId" to orderItemId,
                    "durationMinutes" to durationMinutes.coerceIn(1, 1440).toLong(),
                    "loggedDate" to FirestoreDateCodec.millisToIsoDate(now),
                    "loggedAtMillis" to now,
                    "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                    "createdAt" to FieldValue.serverTimestamp()
                ).stripNulls()
            ).await()
            syncState.reportWriteSuccess(serverConfirmed = false)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "${workLogsCol.path}/$logId")
            syncState.reportError(classifyFirestoreError(e), e.localizedMessage ?: "Failed to log work time")
            Result.failure(e)
        }
    }
}

class PaymentRepository(
    private val db: FirebaseFirestore,
    private val ownerUid: String,
    private val syncState: SyncStateRepository,
    private val networkMonitor: NetworkMonitor,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val ownerRef get() = userDoc(db, ownerUid)
    private val ordersCol get() = ownerRef.collection("orders")
    private val itemsCol get() = ownerRef.collection("orderItems")
    private val paymentsCol get() = ownerRef.collection("payments")

    private fun requireOwner(): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == ownerUid) { "Signed-in user changed; refusing cross-user access." }
        return uid
    }

    fun observeAllPayments(): Flow<List<PaymentEntity>> =
        paymentsCol.orderBy("paidDate", Query.Direction.DESCENDING)
            .observeCollection(ownerUid, "payments", paymentsCol.path, FsPayment::class.java, syncState, auth)
            .map { list -> list.sortedByDescending { it.paidAtMillis }.map { it.toEntity() } }

    /**
     * Append-only payment ledger writer:
     * - RECEIPT writes use a deterministic operationId as document ID so retries never duplicate.
     * - REFUND and REVERSAL require online verification via runTransaction against live order balance.
     */
    suspend fun recordPaymentTransaction(
        orderId: String,
        amountPaise: Long,
        type: PaymentType,
        method: PaymentMethod,
        paidAtEpochDay: Long = DateUtils.todayEpochDay(),
        notes: String? = null,
        reversalOfId: String? = null,
        idempotencyKey: String? = null
    ): PaymentValidationResult {
        if (amountPaise <= 0L || amountPaise > 100_000_000L) {
            return PaymentValidationResult.Error("INVALID_AMOUNT")
        }
        val operationId = (idempotencyKey?.trim()?.takeIf { it.matches(VALID_ID_REGEX) }
            ?: UUID.randomUUID().toString())
        val now = System.currentTimeMillis()
        val paidDateIso = FirestoreDateCodec.epochDayToIso(paidAtEpochDay)
        val cleanNotes = notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() }

        return try {
            requireOwner()
            // Refunds & reversals depend on current server ledger state — require online connection
            if (type == PaymentType.REFUND || type == PaymentType.REVERSAL) {
                if (!networkMonitor.isOnline()) {
                    return PaymentValidationResult.Error("ONLINE_REQUIRED")
                }
                // Check live items & payments and commit atomically
                val orderSnap = ordersCol.document(orderId).get().await()
                val customerId = orderSnap.getString("customerId")
                    ?: return PaymentValidationResult.Error("ORDER_NOT_FOUND")
                val items = itemsCol.whereEqualTo("orderId", orderId).get().await()
                    .toObjects(FsOrderItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                val existingPayments = paymentsCol.whereEqualTo("orderId", orderId).get().await()
                    .toObjects(FsPayment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

                existingPayments.firstOrNull { it.operationId == operationId || it.id == operationId }?.let { dup ->
                    return PaymentValidationResult.DuplicateIgnored(dup.toEntity())
                }
                if (type == PaymentType.REVERSAL && reversalOfId != null &&
                    existingPayments.any { it.reversalOfId == reversalOfId }
                ) {
                    return PaymentValidationResult.Error("ALREADY_REVERSED")
                }

                val charges = items.map {
                    OrderCalculators.calculateItemChargePaise(
                        quantity = it.quantity.toInt(),
                        unitRatePaise = it.unitRatePaise,
                        extrasPaise = it.extrasPaise,
                        discountPaise = it.discountPaise,
                        status = OrderItemStatus.fromCode(it.status),
                        cancellationSettlementPaise = it.cancellationSettlementPaise
                    )
                }
                val finance = OrderCalculators.calculateOrderFinance(
                    itemChargesPaise = charges,
                    payments = existingPayments.map { PaymentType.fromCode(it.type) to it.amountPaise }
                )
                if (amountPaise > finance.netReceivedPaise) {
                    return PaymentValidationResult.Error(
                        reasonCode = "REFUND_EXCEEDS_RECEIVED",
                        detailPaise = finance.netReceivedPaise
                    )
                }

                val payRef = paymentsCol.document(operationId)
                db.runTransaction { tx ->
                    val existingDoc = tx.get(payRef)
                    if (existingDoc.exists()) return@runTransaction false
                    tx.set(
                        payRef,
                        mapOf(
                            "schemaVersion" to 1L,
                            "orderId" to orderId,
                            "customerId" to customerId,
                            "amountPaise" to amountPaise,
                            "type" to type.code,
                            "method" to method.code,
                            "paidDate" to paidDateIso,
                            "paidAtMillis" to now,
                            "notes" to cleanNotes,
                            "reversalOfId" to reversalOfId,
                            "operationId" to operationId,
                            "createdAt" to FieldValue.serverTimestamp()
                        ).stripNulls()
                    )
                    true
                }.await()
                syncState.reportWriteSuccess(serverConfirmed = true)
            } else {
                // Ordinary receipt: works offline & online with deterministic document ID = operationId
                val orderSnap = ordersCol.document(orderId).get().await()
                val customerId = orderSnap.getString("customerId")
                    ?: return PaymentValidationResult.Error("ORDER_NOT_FOUND")
                val payRef = paymentsCol.document(operationId)
                val existingSnap = runCatching { payRef.get().await() }.getOrNull()
                if (existingSnap != null && existingSnap.exists()) {
                    val dup = existingSnap.toObject(FsPayment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    if (dup != null) return PaymentValidationResult.DuplicateIgnored(dup.toEntity())
                }
                payRef.set(
                    mapOf(
                        "schemaVersion" to 1L,
                        "orderId" to orderId,
                        "customerId" to customerId,
                        "amountPaise" to amountPaise,
                        "type" to PaymentType.RECEIPT.code,
                        "method" to method.code,
                        "paidDate" to paidDateIso,
                        "paidAtMillis" to now,
                        "notes" to cleanNotes,
                        "operationId" to operationId,
                        "createdAt" to FieldValue.serverTimestamp()
                    ).stripNulls()
                ).await()
                syncState.reportWriteSuccess(serverConfirmed = false)
            }

            PaymentValidationResult.Success(
                PaymentEntity(
                    id = operationId,
                    orderId = orderId,
                    amountPaise = amountPaise,
                    type = type.code,
                    method = method.code,
                    paidAtEpochDay = paidAtEpochDay,
                    paidAtTimestamp = now,
                    notes = cleanNotes,
                    reversalOfId = reversalOfId,
                    idempotencyKey = operationId
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "${paymentsCol.path}/$operationId")
            syncState.reportError(classifyFirestoreError(e), e.localizedMessage ?: "Failed to record payment")
            PaymentValidationResult.Error("SYNC_ERROR")
        }
    }

    private companion object {
        val VALID_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]{1,128}$")
    }
}

class ExpenseRepository(
    private val db: FirebaseFirestore,
    private val ownerUid: String,
    private val syncState: SyncStateRepository,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val expensesCol get() = userDoc(db, ownerUid).collection("expenses")

    private fun requireOwner(): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == ownerUid) { "Signed-in user changed; refusing cross-user access." }
        return uid
    }

    fun observeAllExpenses(): Flow<List<ExpenseEntity>> =
        expensesCol.orderBy("expenseDate", Query.Direction.DESCENDING)
            .observeCollection(ownerUid, "expenses", expensesCol.path, FsExpense::class.java, syncState, auth)
            .map { list -> list.filter { it.archivedAt == null }.map { it.toEntity() } }

    suspend fun saveExpense(
        id: String?,
        category: ExpenseCategory,
        amountPaise: Long,
        expenseDateEpochDay: Long,
        notes: String?
    ): Result<Unit> {
        require(amountPaise > 0L) { "Expense amount must be positive" }
        val expenseId = id?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        val safeAmount = amountPaise.coerceIn(1L, 100_000_000L)
        val dateIso = FirestoreDateCodec.epochDayToIso(expenseDateEpochDay)
        val cleanNotes = notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() }

        return try {
            requireOwner()
            val ref = expensesCol.document(expenseId)
            val snap = if (id != null) runCatching { ref.get().await() }.getOrNull() else null
            if (snap != null && snap.exists()) {
                val version = snap.getLong("version") ?: 1L
                ref.update(
                    mapOf(
                        "category" to category.code,
                        "amountPaise" to safeAmount,
                        "expenseDate" to dateIso,
                        "notes" to cleanNotes,
                        "version" to (version + 1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "schemaVersion" to 1L,
                        "category" to category.code,
                        "amountPaise" to safeAmount,
                        "expenseDate" to dateIso,
                        "notes" to cleanNotes,
                        "version" to 1L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).stripNulls()
                ).await()
            }
            syncState.reportWriteSuccess(serverConfirmed = false)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "${expensesCol.path}/$expenseId")
            syncState.reportError(classifyFirestoreError(e), e.localizedMessage ?: "Failed to save expense")
            Result.failure(e)
        }
    }

    suspend fun archiveExpense(id: String): Result<Unit> {
        return try {
            requireOwner()
            val ref = expensesCol.document(id)
            val snap = ref.get().await()
            if (!snap.exists()) return Result.success(Unit)
            val version = snap.getLong("version") ?: 1L
            ref.update(
                mapOf(
                    "archivedAt" to FieldValue.serverTimestamp(),
                    "version" to (version + 1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            syncState.reportWriteSuccess(serverConfirmed = false)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "${expensesCol.path}/$id")
            syncState.reportError(classifyFirestoreError(e), e.localizedMessage ?: "Failed to archive expense")
            Result.failure(e)
        }
    }
}
