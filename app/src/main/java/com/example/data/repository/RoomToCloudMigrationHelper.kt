package com.example.data.repository

import com.example.core.database.NoolDatabase
import com.example.core.firebase.OperationType
import com.example.core.firebase.handleFirestoreError
import com.example.core.model.DateUtils
import com.example.data.entity.CustomerEntity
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
import com.example.data.remote.FirestoreDateCodec
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.UUID

data class LocalMigrationPreview(
    val customerCount: Int,
    val orderCount: Int,
    val paymentCount: Int,
    val expenseCount: Int
) {
    val hasLegacyData: Boolean get() = customerCount > 0 || orderCount > 0 || expenseCount > 0
}

data class CloudImportOutcome(
    val importedCount: Int,
    val skippedExistingCount: Int,
    val totalConsidered: Int
)

/**
 * Non-destructive, idempotent, deterministic-ID cloud importer used for:
 * 1. One-time migration from an earlier Room-only Nool install into users/{uid}.
 * 2. Non-destructive restore/import from encrypted or plain .noolbak backup archives.
 *
 * Existing cloud documents with the same ID are NEVER silently overwritten or deleted.
 */
class CloudImportHelper(
    private val db: FirebaseFirestore,
    private val ownerUid: String
) {
    private val ownerRef get() = userDoc(db, ownerUid)

    suspend fun inspectLegacyRoomDatabase(localDb: NoolDatabase): LocalMigrationPreview =
        withContext(Dispatchers.IO) {
            LocalMigrationPreview(
                customerCount = localDb.customerDao().getAllCustomersSnapshot().size,
                orderCount = localDb.orderDao().getAllOrdersSnapshot().size,
                paymentCount = localDb.paymentDao().getAllPaymentsSnapshot().size,
                expenseCount = localDb.expenseDao().getAllExpensesSnapshot().size
            )
        }

    suspend fun migrateLegacyRoomToCloud(localDb: NoolDatabase): Result<CloudImportOutcome> {
        val snapshot = withContext(Dispatchers.IO) {
            ImportDataset(
                customers = localDb.customerDao().getAllCustomersSnapshot(),
                wearers = localDb.wearerDao().getAllWearersSnapshot(),
                garmentTypes = localDb.garmentTemplateDao().getAllGarmentTypesSnapshot(),
                templateFields = localDb.garmentTemplateDao().getAllFieldsSnapshot(),
                measurementSets = localDb.measurementDao().getAllSetsSnapshot(),
                measurementValues = localDb.measurementDao().getAllValuesSnapshot(),
                orders = localDb.orderDao().getAllOrdersSnapshot(),
                orderItems = localDb.orderDao().getAllOrderItemsSnapshot(),
                statusHistories = localDb.orderDao().getAllStatusHistorySnapshot(),
                payments = localDb.paymentDao().getAllPaymentsSnapshot(),
                expenses = localDb.expenseDao().getAllExpensesSnapshot(),
                workLogs = localDb.workLogDao().getAllWorkLogsSnapshot()
            )
        }
        return importDatasetNonDestructively(snapshot, manifestTag = "room_migration_$ownerUid")
    }

    data class ImportDataset(
        val customers: List<CustomerEntity>,
        val wearers: List<WearerEntity>,
        val garmentTypes: List<GarmentTypeEntity>,
        val templateFields: List<MeasurementTemplateFieldEntity>,
        val measurementSets: List<MeasurementSetEntity>,
        val measurementValues: List<MeasurementValueEntity>,
        val orders: List<OrderEntity>,
        val orderItems: List<OrderItemEntity>,
        val statusHistories: List<OrderStatusHistoryEntity>,
        val payments: List<PaymentEntity>,
        val expenses: List<ExpenseEntity>,
        val workLogs: List<WorkLogEntity>
    )

    suspend fun importDatasetNonDestructively(
        data: ImportDataset,
        manifestTag: String,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): Result<CloudImportOutcome> {
        val jobId = "job_${UUID.randomUUID()}"
        val manifestHash = sha256Hex("$manifestTag:${data.customers.size}:${data.orders.size}:${data.payments.size}")
        val totalPlanned = data.garmentTypes.size + data.customers.size + data.wearers.size +
            data.measurementSets.size + data.orders.size + data.orderItems.size +
            data.statusHistories.size + data.payments.size + data.expenses.size + data.workLogs.size

        return try {
            val jobRef = ownerRef.collection("importJobs").document(jobId)
            jobRef.set(
                mapOf(
                    "schemaVersion" to 1L,
                    "manifestHash" to manifestHash,
                    "state" to "RUNNING",
                    "processedCount" to 0L,
                    "totalCount" to totalPlanned.toLong(),
                    "startedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Collect existing document IDs per collection so we strictly skip existing records (non-destructive)
            suspend fun existingIds(col: String): Set<String> =
                ownerRef.collection(col).get().await().documents.map { it.id }.toSet()

            val existingGarments = existingIds("garmentTypes")
            val existingTemplates = existingIds("measurementTemplates")
            val existingCustomers = existingIds("customers")
            val existingWearers = existingIds("wearers")
            val existingSets = existingIds("measurementSets")
            val existingOrders = existingIds("orders")
            val existingItems = existingIds("orderItems")
            val existingHistory = existingIds("statusHistory")
            val existingPayments = existingIds("payments")
            val existingExpenses = existingIds("expenses")
            val existingWorkLogs = existingIds("workLogs")

            val wearerToCustomer = data.wearers.associate { it.id to it.customerId }
            val orderToCustomer = data.orders.associate { it.id to it.customerId }
            val itemToOrder = data.orderItems.associate { it.id to it.orderId }
            val garmentNameMap = data.garmentTypes.associate { it.id to it.nameEn.ifBlank { it.nameMl } }
            val valuesBySet = data.measurementValues.groupBy { it.measurementSetId }
            val fieldsByGarment = data.templateFields.groupBy { it.garmentTypeId }

            // Ordered writes respecting parent -> child references for Firestore security rules
            val orderedOps = mutableListOf<Pair<String, Pair<String, Map<String, Any>>>>()
            var skipped = 0

            data.garmentTypes.forEach { g ->
                if (g.id in existingGarments) {
                    skipped++
                } else {
                    orderedOps += "garmentTypes" to (g.id to mapOf(
                        "schemaVersion" to 1L,
                        "code" to g.code.take(40).ifBlank { "CUSTOM" },
                        "nameEn" to g.nameEn.take(80).ifBlank { "Garment" },
                        "nameMl" to g.nameMl.take(80).ifBlank { g.nameEn.take(80) },
                        "defaultRatePaise" to g.defaultRatePaise.coerceIn(0L, 100_000_000L),
                        "estimatedMinutes" to g.estimatedMinutes.coerceIn(5, 1440).toLong(),
                        "sortOrder" to g.sortOrder.coerceIn(0, 500).toLong(),
                        "systemType" to g.isSystem,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ))
                }
                if (g.id !in existingTemplates) {
                    val fields = fieldsByGarment[g.id].orEmpty().take(40).mapIndexed { idx, f ->
                        mapOf(
                            "fieldId" to f.id,
                            "labelEn" to f.labelEn.take(80),
                            "labelMl" to f.labelMl.take(80),
                            "unitKind" to f.unitKind,
                            "sortOrder" to (f.sortOrder.takeIf { it > 0 } ?: (idx + 1)).toLong(),
                            "active" to f.active
                        )
                    }
                    orderedOps += "measurementTemplates" to (g.id to mapOf(
                        "schemaVersion" to 1L,
                        "garmentTypeId" to g.id,
                        "version" to 1L,
                        "fields" to fields,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ))
                }
            }

            data.customers.forEach { c ->
                if (c.id in existingCustomers) skipped++ else {
                    orderedOps += "customers" to (c.id to mapOf(
                        "schemaVersion" to 1L,
                        "name" to c.name.trim().take(120).ifBlank { "Customer" },
                        "searchName" to FirestoreDateCodec.normalizeSearchName(c.name).take(120).ifBlank { "customer" },
                        "phone" to c.phone?.take(32),
                        "normalizedPhone" to DateUtils.normalizePhone(c.phone).take(24),
                        "address" to c.address?.take(300),
                        "notes" to c.notes?.take(500),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).stripNulls())
                }
            }

            data.wearers.forEach { w ->
                if (w.id in existingWearers) skipped++ else {
                    orderedOps += "wearers" to (w.id to mapOf(
                        "schemaVersion" to 1L,
                        "customerId" to w.customerId,
                        "name" to w.name.trim().take(120).ifBlank { "Wearer" },
                        "relationship" to w.relationship.take(60),
                        "notes" to w.notes?.take(500),
                        "selfWearer" to w.isSelf,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).stripNulls())
                }
            }

            // Topological order by version so previousVersionId exists before later revisions
            data.measurementSets.sortedBy { it.version }.forEach { ms ->
                if (ms.id in existingSets) skipped++ else {
                    val custId = wearerToCustomer[ms.wearerId] ?: return@forEach
                    val valuesList = valuesBySet[ms.id].orEmpty().take(40).map { v ->
                        mapOf(
                            "fieldId" to v.fieldId,
                            "labelSnapshotEn" to v.labelSnapshotEn.take(80),
                            "labelSnapshotMl" to v.labelSnapshotMl.take(80),
                            "valueMicrometers" to v.canonicalMicrometers.coerceAtLeast(0L),
                            "originalUnit" to v.originalUnit
                        )
                    }
                    orderedOps += "measurementSets" to (ms.id to mapOf(
                        "schemaVersion" to 1L,
                        "wearerId" to ms.wearerId,
                        "customerId" to custId,
                        "garmentTypeId" to ms.garmentTypeId,
                        "templateVersion" to 1L,
                        "revisionNumber" to ms.version.coerceAtLeast(1).toLong(),
                        "previousVersionId" to ms.previousVersionId,
                        "measuredDate" to FirestoreDateCodec.millisToIsoDate(ms.measuredAt),
                        "measuredAtMillis" to ms.measuredAt.coerceAtLeast(1L),
                        "notes" to ms.notes?.take(500),
                        "values" to valuesList,
                        "createdAt" to FieldValue.serverTimestamp()
                    ).stripNulls())
                }
            }

            data.orders.forEach { o ->
                if (o.id in existingOrders) skipped++ else {
                    orderedOps += "orders" to (o.id to mapOf(
                        "schemaVersion" to 1L,
                        "orderNumber" to o.orderNumber.take(40).ifBlank { "NOOL-${o.id.take(6)}" },
                        "customerId" to o.customerId,
                        "receivedDate" to FirestoreDateCodec.epochDayToIso(o.receivedDateEpochDay),
                        "draft" to o.isDraft,
                        "notes" to o.notes?.take(1000),
                        "version" to 1L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).stripNulls())
                }
            }

            data.orderItems.forEach { it ->
                if (it.id in existingItems) skipped++ else {
                    val custId = orderToCustomer[it.orderId] ?: return@forEach
                    val qty = it.quantity.coerceIn(1, 500)
                    val unitRate = it.unitRatePaise.coerceIn(0L, 100_000_000L)
                    val extras = it.extrasPaise.coerceIn(0L, 100_000_000L)
                    val maxDiscount = qty.toLong() * unitRate + extras
                    orderedOps += "orderItems" to (it.id to mapOf(
                        "schemaVersion" to 1L,
                        "orderId" to it.orderId,
                        "customerId" to custId,
                        "wearerId" to it.wearerId,
                        "garmentTypeId" to it.garmentTypeId,
                        "garmentLabelSnapshot" to (garmentNameMap[it.garmentTypeId] ?: "Garment").take(120),
                        "measurementSetId" to it.immutableMeasurementSetId,
                        "quantity" to qty.toLong(),
                        "unitRatePaise" to unitRate,
                        "extrasPaise" to extras,
                        "discountPaise" to it.discountPaise.coerceIn(0L, maxDiscount),
                        "dueDate" to FirestoreDateCodec.epochDayToIso(it.dueDateEpochDay),
                        "trialDate" to it.trialDateEpochDay?.let { d -> FirestoreDateCodec.epochDayToIso(d) },
                        "status" to it.status,
                        "instructions" to it.instructions?.take(1000),
                        "cancellationSettlementPaise" to it.cancellationSettlementPaise?.coerceIn(0L, 100_000_000L),
                        "partiallyMeasured" to it.isPartiallyMeasured,
                        "version" to 1L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).stripNulls())
                }
            }

            data.statusHistories.forEach { h ->
                if (h.id in existingHistory) skipped++ else {
                    val orderId = itemToOrder[h.orderItemId] ?: return@forEach
                    orderedOps += "statusHistory" to (h.id to mapOf(
                        "schemaVersion" to 1L,
                        "orderId" to orderId,
                        "orderItemId" to h.orderItemId,
                        "previousStatus" to h.previousStatus,
                        "newStatus" to h.newStatus,
                        "changedAt" to FieldValue.serverTimestamp(),
                        "changedAtMillis" to h.changedAt.coerceAtLeast(1L),
                        "reason" to h.reason?.take(300)
                    ).stripNulls())
                }
            }

            // Import receipts & refunds before reversals so reversalOfId exists
            val sortedPayments = data.payments.sortedBy { if (it.type == "REVERSAL") 1 else 0 }
            sortedPayments.forEach { p ->
                if (p.id in existingPayments) skipped++ else {
                    val custId = orderToCustomer[p.orderId] ?: return@forEach
                    orderedOps += "payments" to (p.id to mapOf(
                        "schemaVersion" to 1L,
                        "orderId" to p.orderId,
                        "customerId" to custId,
                        "amountPaise" to p.amountPaise.coerceIn(1L, 100_000_000L),
                        "type" to p.type,
                        "method" to p.method,
                        "paidDate" to FirestoreDateCodec.epochDayToIso(p.paidAtEpochDay),
                        "paidAtMillis" to p.paidAtTimestamp.coerceAtLeast(1L),
                        "notes" to p.notes?.take(500),
                        "reversalOfId" to p.reversalOfId,
                        "operationId" to (p.idempotencyKey?.takeIf { it.matches(VALID_ID) } ?: p.id),
                        "createdAt" to FieldValue.serverTimestamp()
                    ).stripNulls())
                }
            }

            data.expenses.forEach { e ->
                if (e.id in existingExpenses) skipped++ else {
                    orderedOps += "expenses" to (e.id to mapOf(
                        "schemaVersion" to 1L,
                        "category" to e.category,
                        "amountPaise" to e.amountPaise.coerceIn(1L, 100_000_000L),
                        "expenseDate" to FirestoreDateCodec.epochDayToIso(e.expenseDateEpochDay),
                        "notes" to e.notes?.take(500),
                        "version" to 1L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).stripNulls())
                }
            }

            data.workLogs.forEach { w ->
                if (w.id in existingWorkLogs) skipped++ else {
                    val orderId = itemToOrder[w.orderItemId] ?: return@forEach
                    orderedOps += "workLogs" to (w.id to mapOf(
                        "schemaVersion" to 1L,
                        "orderId" to orderId,
                        "orderItemId" to w.orderItemId,
                        "durationMinutes" to w.durationMinutes.coerceIn(1, 1440).toLong(),
                        "loggedDate" to FirestoreDateCodec.millisToIsoDate(w.loggedAt),
                        "loggedAtMillis" to w.loggedAt.coerceAtLeast(1L),
                        "notes" to w.notes?.take(500),
                        "createdAt" to FieldValue.serverTimestamp()
                    ).stripNulls())
                }
            }

            // Execute in small parent-ordered chunks to stay well under Firestore rules 20 getAfter/batch limit
            var imported = 0
            for (chunk in orderedOps.chunked(BATCH_CHUNK_SIZE)) {
                val batch = db.batch()
                chunk.forEach { (col, pair) ->
                    batch.set(ownerRef.collection(col).document(pair.first), pair.second)
                }
                batch.commit().await()
                imported += chunk.size
                onProgress(imported, orderedOps.size)
            }

            jobRef.update(
                mapOf(
                    "state" to "COMPLETED",
                    "processedCount" to imported.toLong(),
                    "completedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(
                CloudImportOutcome(
                    importedCount = imported,
                    skippedExistingCount = skipped,
                    totalConsidered = totalPlanned
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "${ownerRef.path}/importJobs/$jobId")
            runCatching {
                ownerRef.collection("importJobs").document(jobId).update(
                    mapOf(
                        "state" to "FAILED",
                        "errorSummary" to (e.localizedMessage ?: "Import failed").take(500),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.failure(e)
        }
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val BATCH_CHUNK_SIZE = 5
        val VALID_ID = Regex("^[a-zA-Z0-9_\\-]{1,128}$")
    }
}
