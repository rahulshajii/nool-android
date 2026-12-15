package com.example.data.repository

import com.example.core.firebase.OperationType
import com.example.core.firebase.classifyFirestoreError
import com.example.core.firebase.handleFirestoreError
import com.example.core.model.DateUtils
import com.example.data.entity.CustomerEntity
import com.example.data.entity.GarmentTypeEntity
import com.example.data.entity.MeasurementSetEntity
import com.example.data.entity.MeasurementTemplateFieldEntity
import com.example.data.entity.WearerEntity
import com.example.data.remote.FirestoreDateCodec
import com.example.data.remote.FsCustomer
import com.example.data.remote.FsGarmentType
import com.example.data.remote.FsMeasurementSet
import com.example.data.remote.FsMeasurementTemplate
import com.example.data.remote.FsWearer
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class CustomerRepository(
    private val db: FirebaseFirestore,
    private val ownerUid: String,
    private val syncState: SyncStateRepository,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val ownerRef get() = userDoc(db, ownerUid)
    private val customersCol get() = ownerRef.collection("customers")
    private val wearersCol get() = ownerRef.collection("wearers")

    private fun requireOwner(): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == ownerUid) { "Signed-in user changed; refusing cross-user access." }
        return uid
    }

    fun observeAllCustomers(): Flow<List<CustomerEntity>> =
        customersCol.orderBy("searchName")
            .observeCollection(ownerUid, "customers", customersCol.path, FsCustomer::class.java, syncState, auth)
            .map { list -> list.map { it.toEntity() } }

    fun observeActiveCustomers(): Flow<List<CustomerEntity>> =
        observeAllCustomers().map { list -> list.filter { it.archivedAt == null } }

    fun observeAllWearers(): Flow<List<WearerEntity>> =
        wearersCol
            .observeCollection(ownerUid, "wearers", wearersCol.path, FsWearer::class.java, syncState, auth)
            .map { list -> list.map { it.toEntity() } }

    fun observeAllActiveWearers(): Flow<List<WearerEntity>> =
        observeAllWearers().map { list -> list.filter { it.archivedAt == null } }

    suspend fun findPotentialDuplicateCustomers(
        name: String,
        phone: String?,
        excludeId: String? = null
    ): List<CustomerEntity> {
        val search = FirestoreDateCodec.normalizeSearchName(name)
        val normPhone = DateUtils.normalizePhone(phone)
        if (search.isEmpty() && normPhone.isEmpty()) return emptyList()
        return try {
            requireOwner()
            val all = customersCol.get().await()
                .toObjects(FsCustomer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .map { it.toEntity() }
            all.filter { c ->
                c.archivedAt == null &&
                    c.id != excludeId &&
                    ((search.isNotEmpty() && c.name.trim().equals(name.trim(), ignoreCase = true)) ||
                        (normPhone.isNotEmpty() && c.normalizedPhone == normPhone))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, customersCol.path)
            emptyList()
        }
    }

    suspend fun createCustomerWithSelfWearer(
        name: String,
        phone: String?,
        address: String?,
        notes: String?,
        selfRelationshipLabel: String = "Self"
    ): Result<Pair<CustomerEntity, WearerEntity>> {
        val trimmedName = name.trim().take(120)
        require(trimmedName.isNotEmpty()) { "Customer name is required" }
        val customerId = UUID.randomUUID().toString()
        val wearerId = UUID.randomUUID().toString()
        val cleanPhone = phone?.trim()?.take(32)?.takeIf { it.isNotEmpty() }
        val normPhone = DateUtils.normalizePhone(cleanPhone).take(24)
        val cleanAddress = address?.trim()?.take(300)?.takeIf { it.isNotEmpty() }
        val cleanNotes = notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() }
        val cleanRel = selfRelationshipLabel.trim().take(60)
        val now = System.currentTimeMillis()

        return try {
            requireOwner()
            val batch = db.batch()
            val custRef = customersCol.document(customerId)
            val wearerRef = wearersCol.document(wearerId)

            batch.set(
                custRef,
                mapOf(
                    "schemaVersion" to 1L,
                    "name" to trimmedName,
                    "searchName" to FirestoreDateCodec.normalizeSearchName(trimmedName),
                    "phone" to cleanPhone,
                    "normalizedPhone" to normPhone,
                    "address" to cleanAddress,
                    "notes" to cleanNotes,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).stripNulls()
            )
            batch.set(
                wearerRef,
                mapOf(
                    "schemaVersion" to 1L,
                    "customerId" to customerId,
                    "name" to trimmedName,
                    "relationship" to cleanRel,
                    "selfWearer" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).stripNulls()
            )
            batch.commit().await()
            syncState.reportWriteSuccess(serverConfirmed = false)

            val customerEntity = CustomerEntity(
                id = customerId,
                name = trimmedName,
                phone = cleanPhone,
                normalizedPhone = normPhone,
                address = cleanAddress,
                notes = cleanNotes,
                createdAt = now,
                updatedAt = now
            )
            val wearerEntity = WearerEntity(
                id = wearerId,
                customerId = customerId,
                name = trimmedName,
                relationship = cleanRel,
                isSelf = true
            )
            Result.success(customerEntity to wearerEntity)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "${customersCol.path}/$customerId")
            syncState.reportError(classifyFirestoreError(e), e.localizedMessage ?: "Failed to save customer")
            Result.failure(e)
        }
    }

    suspend fun updateCustomer(
        customerId: String,
        name: String,
        phone: String?,
        address: String?,
        notes: String?
    ): Result<Unit> {
        val trimmedName = name.trim().take(120)
        require(trimmedName.isNotEmpty()) { "Customer name is required" }
        val cleanPhone = phone?.trim()?.take(32)?.takeIf { it.isNotEmpty() }
        val normPhone = DateUtils.normalizePhone(cleanPhone).take(24)
        val cleanAddress = address?.trim()?.take(300)?.takeIf { it.isNotEmpty() }
        val cleanNotes = notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() }

        return try {
            requireOwner()
            val custRef = customersCol.document(customerId)
            val oldSnap = custRef.get().await()
            val oldName = oldSnap.getString("name")
            val batch = db.batch()
            batch.update(
                custRef,
                mapOf(
                    "name" to trimmedName,
                    "searchName" to FirestoreDateCodec.normalizeSearchName(trimmedName),
                    "phone" to cleanPhone,
                    "normalizedPhone" to normPhone,
                    "address" to cleanAddress,
                    "notes" to cleanNotes,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            // Keep default self wearer name aligned if it previously matched customer name
            val wearers = wearersCol.whereEqualTo("customerId", customerId).get().await()
                .toObjects(FsWearer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val selfWearer = wearers.firstOrNull { it.selfWearer }
            if (selfWearer != null && oldName != null && selfWearer.name == oldName) {
                batch.update(
                    wearersCol.document(selfWearer.id),
                    mapOf(
                        "name" to trimmedName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            syncState.reportWriteSuccess(serverConfirmed = false)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "${customersCol.path}/$customerId")
            syncState.reportError(classifyFirestoreError(e), e.localizedMessage ?: "Failed to update customer")
            Result.failure(e)
        }
    }

    suspend fun setCustomerArchived(customerId: String, archived: Boolean): Result<Unit> {
        return try {
            requireOwner()
            customersCol.document(customerId).update(
                mapOf(
                    "archivedAt" to if (archived) FieldValue.serverTimestamp() else null,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            syncState.reportWriteSuccess(serverConfirmed = false)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "${customersCol.path}/$customerId")
            syncState.reportError(classifyFirestoreError(e), e.localizedMessage ?: "Failed to archive customer")
            Result.failure(e)
        }
    }

    suspend fun addWearer(
        customerId: String,
        name: String,
        relationship: String,
        notes: String?
    ): Result<WearerEntity> {
        val trimmed = name.trim().take(120)
        require(trimmed.isNotEmpty()) { "Wearer name is required" }
        val wearerId = UUID.randomUUID().toString()
        val cleanRel = relationship.trim().take(60)
        val cleanNotes = notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() }

        return try {
            requireOwner()
            wearersCol.document(wearerId).set(
                mapOf(
                    "schemaVersion" to 1L,
                    "customerId" to customerId,
                    "name" to trimmed,
                    "relationship" to cleanRel,
                    "notes" to cleanNotes,
                    "selfWearer" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).stripNulls()
            ).await()
            syncState.reportWriteSuccess(serverConfirmed = false)
            Result.success(
                WearerEntity(
                    id = wearerId,
                    customerId = customerId,
                    name = trimmed,
                    relationship = cleanRel,
                    notes = cleanNotes,
                    isSelf = false
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "${wearersCol.path}/$wearerId")
            syncState.reportError(classifyFirestoreError(e), e.localizedMessage ?: "Failed to add wearer")
            Result.failure(e)
        }
    }

    suspend fun getWearerById(wearerId: String): FsWearer? {
        return try {
            requireOwner()
            val snap = wearersCol.document(wearerId).get().await()
            if (!snap.exists()) null
            else snap.toObject(FsWearer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "${wearersCol.path}/$wearerId")
            null
        }
    }
}

class MeasurementRepository(
    private val db: FirebaseFirestore,
    private val ownerUid: String,
    private val syncState: SyncStateRepository,
    private val customerRepository: CustomerRepository,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val ownerRef get() = userDoc(db, ownerUid)
    private val garmentTypesCol get() = ownerRef.collection("garmentTypes")
    private val templatesCol get() = ownerRef.collection("measurementTemplates")
    private val setsCol get() = ownerRef.collection("measurementSets")

    private fun requireOwner(): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == ownerUid) { "Signed-in user changed; refusing cross-user access." }
        return uid
    }

    fun observeAllGarmentTypes(): Flow<List<GarmentTypeEntity>> =
        garmentTypesCol.orderBy("sortOrder")
            .observeCollection(ownerUid, "garmentTypes", garmentTypesCol.path, FsGarmentType::class.java, syncState, auth)
            .map { list -> list.map { it.toEntity() } }

    fun observeActiveGarmentTypes(): Flow<List<GarmentTypeEntity>> =
        observeAllGarmentTypes().map { list -> list.filter { it.archivedAt == null } }

    fun observeAllTemplateFields(): Flow<List<MeasurementTemplateFieldEntity>> =
        templatesCol
            .observeCollection(ownerUid, "measurementTemplates", templatesCol.path, FsMeasurementTemplate::class.java, syncState, auth)
            .map { templates -> templates.flatMap { it.toFieldEntities() } }

    fun observeAllMeasurementSetsWithValues(): Flow<List<MeasurementSetWithValues>> =
        combine(
            setsCol.observeCollection(ownerUid, "measurementSets", setsCol.path, FsMeasurementSet::class.java, syncState, auth),
            observeAllGarmentTypes()
        ) { fsSets, garments ->
            val garmentMap = garments.associateBy { it.id }
            fsSets
                .sortedByDescending { it.measuredAtMillis }
                .map { fs ->
                    MeasurementSetWithValues(
                        set = fs.toSetEntity(),
                        garmentType = garmentMap[fs.garmentTypeId],
                        values = fs.toValueEntities()
                    )
                }
        }

    suspend fun saveGarmentType(
        id: String?,
        nameEn: String,
        nameMl: String,
        defaultRatePaise: Long,
        estimatedMinutes: Int
    ): Result<GarmentTypeEntity> {
        val cleanEn = nameEn.trim().take(80)
        val cleanMl = nameMl.trim().ifEmpty { cleanEn }.take(80)
        val safeRate = defaultRatePaise.coerceIn(0L, 100_000_000L)
        val safeMinutes = estimatedMinutes.coerceIn(5, 1440)
        val targetId = id?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()

        return try {
            requireOwner()
            val ref = garmentTypesCol.document(targetId)
            val snap = runCatching { ref.get().await() }.getOrNull()
            if (snap != null && snap.exists()) {
                val existing = snap.toObject(FsGarmentType::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ref.update(
                    mapOf(
                        "nameEn" to cleanEn,
                        "nameMl" to cleanMl,
                        "defaultRatePaise" to safeRate,
                        "estimatedMinutes" to safeMinutes.toLong(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                syncState.reportWriteSuccess(serverConfirmed = false)
                Result.success(
                    (existing?.toEntity() ?: GarmentTypeEntity(
                        id = targetId,
                        code = cleanEn.uppercase().replace(Regex("[^A-Z0-9]+"), "_").take(20),
                        nameEn = cleanEn,
                        nameMl = cleanMl,
                        defaultRatePaise = safeRate,
                        estimatedMinutes = safeMinutes
                    )).copy(
                        nameEn = cleanEn,
                        nameMl = cleanMl,
                        defaultRatePaise = safeRate,
                        estimatedMinutes = safeMinutes
                    )
                )
            } else {
                val currentCount = runCatching { garmentTypesCol.get().await().size() }.getOrDefault(6)
                val code = cleanEn.uppercase().replace(Regex("[^A-Z0-9]+"), "_").ifBlank { "CUSTOM" }.take(20)
                val sortOrder = (currentCount + 1).coerceAtMost(500)
                val batch = db.batch()
                batch.set(
                    ref,
                    mapOf(
                        "schemaVersion" to 1L,
                        "code" to code,
                        "nameEn" to cleanEn,
                        "nameMl" to cleanMl,
                        "defaultRatePaise" to safeRate,
                        "estimatedMinutes" to safeMinutes.toLong(),
                        "sortOrder" to sortOrder.toLong(),
                        "systemType" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    templatesCol.document(targetId),
                    mapOf(
                        "schemaVersion" to 1L,
                        "garmentTypeId" to targetId,
                        "version" to 1L,
                        "fields" to listOf(
                            mapOf(
                                "fieldId" to "${targetId}_len",
                                "labelEn" to "Length",
                                "labelMl" to "നീളം",
                                "unitKind" to "LENGTH",
                                "sortOrder" to 1L,
                                "active" to true
                            )
                        ),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.commit().await()
                syncState.reportWriteSuccess(serverConfirmed = false)
                Result.success(
                    GarmentTypeEntity(
                        id = targetId,
                        code = code,
                        nameEn = cleanEn,
                        nameMl = cleanMl,
                        defaultRatePaise = safeRate,
                        estimatedMinutes = safeMinutes,
                        sortOrder = sortOrder,
                        isSystem = false
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "${garmentTypesCol.path}/$targetId")
            syncState.reportError(classifyFirestoreError(e), e.localizedMessage ?: "Failed to save garment type")
            Result.failure(e)
        }
    }

    suspend fun addTemplateField(
        garmentTypeId: String,
        labelEn: String,
        labelMl: String
    ): Result<MeasurementTemplateFieldEntity> {
        val cleanEn = labelEn.trim().take(80)
        val cleanMl = labelMl.trim().ifEmpty { cleanEn }.take(80)
        val fieldId = UUID.randomUUID().toString()

        return try {
            requireOwner()
            val ref = templatesCol.document(garmentTypeId)
            val snap = runCatching { ref.get().await() }.getOrNull()
            val existing = snap?.takeIf { it.exists() }
                ?.toObject(FsMeasurementTemplate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val currentFields = existing?.fields.orEmpty().toMutableList()
            require(currentFields.size < 40) { "Maximum 40 fields allowed per measurement template" }
            val nextSort = currentFields.maxOfOrNull { (it["sortOrder"] as? Number)?.toInt() ?: 0 }?.plus(1) ?: 1
            currentFields.add(
                mapOf(
                    "fieldId" to fieldId,
                    "labelEn" to cleanEn,
                    "labelMl" to cleanMl,
                    "unitKind" to "LENGTH",
                    "sortOrder" to nextSort.toLong(),
                    "active" to true
                )
            )
            if (existing != null) {
                ref.update(
                    mapOf(
                        "version" to (existing.version + 1L),
                        "fields" to currentFields,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "schemaVersion" to 1L,
                        "garmentTypeId" to garmentTypeId,
                        "version" to 1L,
                        "fields" to currentFields,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            syncState.reportWriteSuccess(serverConfirmed = false)
            Result.success(
                MeasurementTemplateFieldEntity(
                    id = fieldId,
                    garmentTypeId = garmentTypeId,
                    labelEn = cleanEn,
                    labelMl = cleanMl,
                    sortOrder = nextSort,
                    active = true
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "${templatesCol.path}/$garmentTypeId")
            syncState.reportError(classifyFirestoreError(e), e.localizedMessage ?: "Failed to add template field")
            Result.failure(e)
        }
    }

    suspend fun updateTemplateField(field: MeasurementTemplateFieldEntity): Result<Unit> {
        return try {
            requireOwner()
            val ref = templatesCol.document(field.garmentTypeId)
            val snap = ref.get().await()
            val existing = snap.toObject(FsMeasurementTemplate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Template not found"))
            val updatedFields = existing.fields.map { item ->
                if ((item["fieldId"] as? String) == field.id) {
                    mapOf(
                        "fieldId" to field.id,
                        "labelEn" to field.labelEn.trim().take(80),
                        "labelMl" to field.labelMl.trim().take(80),
                        "unitKind" to field.unitKind,
                        "sortOrder" to field.sortOrder.toLong(),
                        "active" to field.active
                    )
                } else {
                    item
                }
            }
            ref.update(
                mapOf(
                    "version" to (existing.version + 1L),
                    "fields" to updatedFields,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            syncState.reportWriteSuccess(serverConfirmed = false)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "${templatesCol.path}/${field.garmentTypeId}")
            syncState.reportError(classifyFirestoreError(e), e.localizedMessage ?: "Failed to update template field")
            Result.failure(e)
        }
    }

    /**
     * Always creates a NEW immutable measurement revision document linked via previousVersionId.
     * Past measurement snapshots are never overwritten.
     */
    suspend fun saveNewMeasurementRevision(
        wearerId: String,
        garmentTypeId: String,
        values: List<MeasurementFieldValueInput>,
        notes: String?,
        measuredAt: Long = System.currentTimeMillis()
    ): Result<MeasurementSetEntity> {
        val setId = UUID.randomUUID().toString()
        return try {
            requireOwner()
            val wearer = customerRepository.getWearerById(wearerId)
                ?: return Result.failure(IllegalStateException("Wearer not found"))

            val existingSets = setsCol
                .whereEqualTo("wearerId", wearerId)
                .whereEqualTo("garmentTypeId", garmentTypeId)
                .get()
                .await()
                .toObjects(FsMeasurementSet::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val latest = existingSets.maxByOrNull { it.measuredAtMillis }
            val nextRevision = (existingSets.maxOfOrNull { it.revisionNumber } ?: 0L) + 1L

            val templateSnap = runCatching { templatesCol.document(garmentTypeId).get().await() }.getOrNull()
            val templateVersion = templateSnap?.getLong("version")?.coerceAtLeast(1L) ?: 1L

            val boundedValues = values.take(40).map { v ->
                mapOf(
                    "fieldId" to v.fieldId,
                    "labelSnapshotEn" to v.labelSnapshotEn.take(80),
                    "labelSnapshotMl" to v.labelSnapshotMl.take(80),
                    "valueMicrometers" to v.canonicalMicrometers.coerceAtLeast(0L),
                    "originalUnit" to v.originalUnit.code
                )
            }
            val cleanNotes = notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() }
            val measuredDateIso = FirestoreDateCodec.millisToIsoDate(measuredAt)

            setsCol.document(setId).set(
                mapOf(
                    "schemaVersion" to 1L,
                    "wearerId" to wearerId,
                    "customerId" to wearer.customerId,
                    "garmentTypeId" to garmentTypeId,
                    "templateVersion" to templateVersion,
                    "revisionNumber" to nextRevision,
                    "previousVersionId" to latest?.id,
                    "measuredDate" to measuredDateIso,
                    "measuredAtMillis" to measuredAt.coerceAtLeast(1L),
                    "notes" to cleanNotes,
                    "values" to boundedValues,
                    "createdAt" to FieldValue.serverTimestamp()
                ).stripNulls()
            ).await()
            syncState.reportWriteSuccess(serverConfirmed = false)

            Result.success(
                MeasurementSetEntity(
                    id = setId,
                    wearerId = wearerId,
                    garmentTypeId = garmentTypeId,
                    version = nextRevision.toInt(),
                    measuredAt = measuredAt,
                    notes = cleanNotes,
                    previousVersionId = latest?.id
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "${setsCol.path}/$setId")
            syncState.reportError(classifyFirestoreError(e), e.localizedMessage ?: "Failed to save measurements")
            Result.failure(e)
        }
    }
}
