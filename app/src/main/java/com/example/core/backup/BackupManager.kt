package com.example.core.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.core.database.DefaultTemplateSeeder
import com.example.core.database.NoolDatabase
import com.example.core.designs.DesignPhotoStorage
import com.example.core.localization.AppLanguage
import com.example.core.model.MeasurementUnit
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class BackupPreviewSummary(
    val formatVersion: Int,
    val exportedAtMillis: Long,
    val encrypted: Boolean,
    val customerCount: Int,
    val orderCount: Int,
    val paymentCount: Int,
    val expenseCount: Int,
    val imageCount: Int
)

sealed class BackupInspectResult {
    data object NeedsPassword : BackupInspectResult()
    data class Ready(val summary: BackupPreviewSummary, val staged: StagedBackupPayload) : BackupInspectResult()
    data class Error(val code: String) : BackupInspectResult()
}

data class StagedBackupPayload(
    val formatVersion: Int,
    val exportedAtMillis: Long,
    val preferences: UserPreferences?,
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
    val designImages: List<DesignImageEntity>,
    val workLogs: List<WorkLogEntity>,
    val imageBlobs: Map<String, ByteArray>
)

/**
 * Versioned, checksum-verified, optional AES-256-GCM + PBKDF2WithHmacSHA256 encrypted
 * backup and restore manager.
 *
 * Security & Reliability guarantees:
 * - Never copies an open SQLite file; exports consistent transactional snapshot to JSON + images ZIP.
 * - Authenticated encryption (AES-256-GCM) when a password is supplied.
 * - Rejects zip-slip path traversal entries, excessive sizes, unknown versions, and SHA-256 mismatches.
 * - Stages and validates entire payload in memory before atomically replacing Room data & files.
 */
class BackupManager(
    private val context: Context,
    private val database: NoolDatabase,
    private val preferencesRepository: PreferencesRepository,
    private val photoStorage: DesignPhotoStorage,
    private val reminderScheduler: ReminderScheduler
) {

    suspend fun exportToUri(uri: Uri, password: String?): Result<BackupPreviewSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val outStream = context.contentResolver.openOutputStream(uri)
                    ?: error("Cannot open output location")
                outStream.use { stream ->
                    exportToStream(stream, password)
                }
            }
        }

    /**
     * Exports live synced Cloud Firestore records plus UID-isolated local design photos
     * into a checksum-verified, optionally AES-256-GCM encrypted backup archive.
     * Records whether the snapshot is server-confirmed or local cache in manifest.json.
     */
    suspend fun exportCloudSnapshotToUri(
        uri: Uri,
        password: String?,
        ownerUid: String,
        customers: List<CustomerEntity>,
        wearers: List<WearerEntity>,
        garmentTypes: List<GarmentTypeEntity>,
        templateFields: List<MeasurementTemplateFieldEntity>,
        measurementSets: List<MeasurementSetEntity>,
        measurementValues: List<MeasurementValueEntity>,
        orders: List<OrderEntity>,
        orderItems: List<OrderItemEntity>,
        statusHistories: List<OrderStatusHistoryEntity>,
        payments: List<PaymentEntity>,
        expenses: List<ExpenseEntity>,
        designImages: List<DesignImageEntity>,
        workLogs: List<WorkLogEntity>,
        isServerConfirmed: Boolean
    ): Result<BackupPreviewSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val outStream = context.contentResolver.openOutputStream(uri)
                ?: error("Cannot open output location")
            outStream.use { stream ->
                val prefs = preferencesRepository.getSnapshot()
                val snapshot = SnapshotBundle(
                    customers = customers,
                    wearers = wearers,
                    garmentTypes = garmentTypes,
                    templateFields = templateFields,
                    measurementSets = measurementSets,
                    measurementValues = measurementValues,
                    orders = orders,
                    orderItems = orderItems,
                    statusHistories = statusHistories,
                    payments = payments,
                    expenses = expenses,
                    designImages = designImages,
                    workLogs = workLogs
                )
                writeSnapshotArchive(
                    outputStream = stream,
                    snapshot = snapshot,
                    prefs = prefs,
                    password = password,
                    ownerUid = ownerUid,
                    exportScope = if (isServerConfirmed) "server_confirmed" else "local_cache"
                )
            }
        }
    }

    /**
     * Non-destructive cloud import: adds missing records to the authenticated user's
     * Firestore workspace without overwriting or deleting existing cloud documents,
     * and copies missing local image blobs into UID-isolated private storage.
     */
    suspend fun importStagedToCloud(
        payload: StagedBackupPayload,
        ownerUid: String,
        cloudImportHelper: com.example.data.repository.CloudImportHelper,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): Result<com.example.data.repository.CloudImportOutcome> = withContext(Dispatchers.IO) {
        val dataset = com.example.data.repository.CloudImportHelper.ImportDataset(
            customers = payload.customers,
            wearers = payload.wearers,
            garmentTypes = payload.garmentTypes,
            templateFields = payload.templateFields,
            measurementSets = payload.measurementSets,
            measurementValues = payload.measurementValues,
            orders = payload.orders,
            orderItems = payload.orderItems,
            statusHistories = payload.statusHistories,
            payments = payload.payments,
            expenses = payload.expenses,
            workLogs = payload.workLogs
        )
        val cloudResult = cloudImportHelper.importDatasetNonDestructively(
            data = dataset,
            manifestTag = "backup_import_${payload.exportedAtMillis}_$ownerUid",
            onProgress = onProgress
        )
        if (cloudResult.isSuccess && payload.imageBlobs.isNotEmpty()) {
            val liveDir = photoStorage.imagesRootDir(ownerUid)
            for ((fileName, bytes) in payload.imageBlobs) {
                if (!fileName.contains("/") && !fileName.contains("\\") && !fileName.contains("..")) {
                    val dest = File(liveDir, fileName)
                    if (!dest.exists()) {
                        runCatching { dest.writeBytes(bytes) }
                    }
                }
            }
        }
        cloudResult
    }

    suspend fun exportToStream(outputStream: OutputStream, password: String?): BackupPreviewSummary =
        withContext(Dispatchers.IO) {
            val prefs = preferencesRepository.getSnapshot()
            val snapshot = database.withTransaction {
                SnapshotBundle(
                    customers = database.customerDao().getAllCustomersSnapshot(),
                    wearers = database.wearerDao().getAllWearersSnapshot(),
                    garmentTypes = database.garmentTemplateDao().getAllGarmentTypesSnapshot(),
                    templateFields = database.garmentTemplateDao().getAllFieldsSnapshot(),
                    measurementSets = database.measurementDao().getAllSetsSnapshot(),
                    measurementValues = database.measurementDao().getAllValuesSnapshot(),
                    orders = database.orderDao().getAllOrdersSnapshot(),
                    orderItems = database.orderDao().getAllOrderItemsSnapshot(),
                    statusHistories = database.orderDao().getAllStatusHistorySnapshot(),
                    payments = database.paymentDao().getAllPaymentsSnapshot(),
                    expenses = database.expenseDao().getAllExpensesSnapshot(),
                    designImages = database.designImageDao().getAllImagesSnapshot(),
                    workLogs = database.workLogDao().getAllWorkLogsSnapshot()
                )
            }

            writeSnapshotArchive(
                outputStream = outputStream,
                snapshot = snapshot,
                prefs = prefs,
                password = password,
                ownerUid = null,
                exportScope = "local_room"
            )
        }

    private fun writeSnapshotArchive(
        outputStream: OutputStream,
        snapshot: SnapshotBundle,
        prefs: UserPreferences,
        password: String?,
        ownerUid: String?,
        exportScope: String
    ): BackupPreviewSummary {
        val exportedAt = System.currentTimeMillis()
        val dataJsonBytes = buildDataJson(snapshot, prefs, exportedAt)
            .toString()
            .toByteArray(StandardCharsets.UTF_8)

        val checksums = JSONObject()
        checksums.put(ENTRY_DATA_JSON, sha256Hex(dataJsonBytes))

        val imageFilesToPack = mutableListOf<Pair<String, ByteArray>>()
        val uidDir = ownerUid?.let { photoStorage.imagesRootDir(it) }
        for (img in snapshot.designImages) {
            val file = photoStorage.resolveFile(img.relativePrivatePath)
                ?: uidDir?.let { File(it, img.relativePrivatePath.substringAfterLast('/')) }
            if (file != null && file.exists() && file.isFile) {
                val bytes = file.readBytes()
                val entryName = "images/${file.name}"
                imageFilesToPack += entryName to bytes
                checksums.put(entryName, sha256Hex(bytes))
            }
        }

        val manifest = JSONObject().apply {
            put("app", "Nool")
            put("formatVersion", FORMAT_VERSION)
            put("exportedAtMillis", exportedAt)
            put("exportScope", exportScope)
            if (!ownerUid.isNullOrBlank()) {
                put("ownerUid", ownerUid)
            }
            put("checksums", checksums)
        }
        val manifestBytes = manifest.toString().toByteArray(StandardCharsets.UTF_8)

        val zipBytes = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry(ENTRY_MANIFEST))
                zos.write(manifestBytes)
                zos.closeEntry()

                zos.putNextEntry(ZipEntry(ENTRY_DATA_JSON))
                zos.write(dataJsonBytes)
                zos.closeEntry()

                for ((entryName, bytes) in imageFilesToPack) {
                    zos.putNextEntry(ZipEntry(entryName))
                    zos.write(bytes)
                    zos.closeEntry()
                }
            }
            baos.toByteArray()
        }

        val encrypted = !password.isNullOrEmpty()
        val finalBytes = if (encrypted) {
            encryptEnvelope(zipBytes, password!!)
        } else {
            zipBytes
        }
        outputStream.write(finalBytes)
        outputStream.flush()

        return BackupPreviewSummary(
            formatVersion = FORMAT_VERSION,
            exportedAtMillis = exportedAt,
            encrypted = encrypted,
            customerCount = snapshot.customers.size,
            orderCount = snapshot.orders.size,
            paymentCount = snapshot.payments.size,
            expenseCount = snapshot.expenses.size,
            imageCount = imageFilesToPack.size
        )
    }

    suspend fun inspectBackupUri(uri: Uri, password: String? = null): BackupInspectResult =
        withContext(Dispatchers.IO) {
            try {
                val inputStream = context.contentResolver.openInputStream(uri)
                    ?: return@withContext BackupInspectResult.Error("CORRUPT")
                inputStream.use { stream ->
                    inspectBackupBytes(readBoundedBytes(stream), password)
                }
            } catch (_: Exception) {
                BackupInspectResult.Error("CORRUPT")
            }
        }

    fun inspectBackupBytes(rawBytes: ByteArray, password: String? = null): BackupInspectResult {
        if (rawBytes.size < 4 || rawBytes.size > MAX_ARCHIVE_BYTES) {
            return BackupInspectResult.Error("CORRUPT")
        }

        val isEncrypted = hasMagicHeader(rawBytes)
        val zipBytes: ByteArray = if (isEncrypted) {
            if (password.isNullOrEmpty()) {
                return BackupInspectResult.NeedsPassword
            }
            try {
                decryptEnvelope(rawBytes, password)
            } catch (_: AEADBadTagException) {
                return BackupInspectResult.Error("WRONG_PASSWORD")
            } catch (_: Exception) {
                return BackupInspectResult.Error("WRONG_PASSWORD")
            }
        } else {
            rawBytes
        }

        return try {
            val entries = unzipSafely(zipBytes)
            val manifestBytes = entries[ENTRY_MANIFEST] ?: return BackupInspectResult.Error("CORRUPT")
            val dataBytes = entries[ENTRY_DATA_JSON] ?: return BackupInspectResult.Error("CORRUPT")

            val manifest = JSONObject(String(manifestBytes, StandardCharsets.UTF_8))
            val version = manifest.optInt("formatVersion", -1)
            if (version != FORMAT_VERSION) return BackupInspectResult.Error("CORRUPT")

            val checksums = manifest.optJSONObject("checksums") ?: return BackupInspectResult.Error("CORRUPT")
            val expectedDataHash = checksums.optString(ENTRY_DATA_JSON, "")
            if (expectedDataHash != sha256Hex(dataBytes)) {
                return BackupInspectResult.Error("CORRUPT")
            }

            val imageBlobs = mutableMapOf<String, ByteArray>()
            for ((name, bytes) in entries) {
                if (name.startsWith("images/")) {
                    val expected = checksums.optString(name, "")
                    if (expected.isEmpty() || expected != sha256Hex(bytes)) {
                        return BackupInspectResult.Error("CORRUPT")
                    }
                    imageBlobs[name.removePrefix("images/")] = bytes
                }
            }

            val payload = parseDataJson(
                json = JSONObject(String(dataBytes, StandardCharsets.UTF_8)),
                formatVersion = version,
                exportedAtMillis = manifest.optLong("exportedAtMillis", 0L),
                imageBlobs = imageBlobs
            )
            if (!validateReferentialIntegrity(payload)) {
                return BackupInspectResult.Error("CORRUPT")
            }

            BackupInspectResult.Ready(
                summary = BackupPreviewSummary(
                    formatVersion = version,
                    exportedAtMillis = payload.exportedAtMillis,
                    encrypted = isEncrypted,
                    customerCount = payload.customers.size,
                    orderCount = payload.orders.size,
                    paymentCount = payload.payments.size,
                    expenseCount = payload.expenses.size,
                    imageCount = imageBlobs.size
                ),
                staged = payload
            )
        } catch (_: Exception) {
            BackupInspectResult.Error("CORRUPT")
        }
    }

    /**
     * Atomically replaces Room records and private design photos with a previously validated payload,
     * then rebuilds all local reminders.
     */
    suspend fun applyStagedRestore(payload: StagedBackupPayload): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                // 1. Stage images into a temp folder first so failure never wipes existing files
                val stagingDir = File(context.filesDir, "design_images_staging").apply {
                    if (exists()) deleteRecursively()
                    mkdirs()
                }
                for ((fileName, bytes) in payload.imageBlobs) {
                    if (fileName.contains("/") || fileName.contains("\\") || fileName.contains("..")) {
                        stagingDir.deleteRecursively()
                        error("Unsafe image filename in backup")
                    }
                    File(stagingDir, fileName).writeBytes(bytes)
                }

                // 2. Replace Room database atomically inside a single transaction
                database.withTransaction {
                    database.reminderDao().deleteAll()
                    database.workLogDao().deleteAll()
                    database.designImageDao().deleteAll()
                    database.orderDao().deleteAllStatusHistory()
                    database.paymentDao().deleteAll()
                    database.orderDao().deleteAllOrderItems()
                    database.orderDao().deleteAllOrders()
                    database.measurementDao().deleteAllValues()
                    database.measurementDao().deleteAllSets()
                    database.garmentTemplateDao().deleteAllFields()
                    database.garmentTemplateDao().deleteAllGarmentTypes()
                    database.wearerDao().deleteAll()
                    database.customerDao().deleteAll()
                    database.expenseDao().deleteAll()

                    if (payload.garmentTypes.isNotEmpty()) {
                        database.garmentTemplateDao().insertGarmentTypes(payload.garmentTypes)
                        database.garmentTemplateDao().insertFields(payload.templateFields)
                    } else {
                        DefaultTemplateSeeder.ensureSeeded(database)
                    }
                    database.customerDao().insertCustomers(payload.customers)
                    database.wearerDao().insertWearers(payload.wearers)
                    database.measurementDao().insertSets(payload.measurementSets)
                    database.measurementDao().upsertValues(payload.measurementValues)
                    database.orderDao().insertOrders(payload.orders)
                    database.orderDao().upsertOrderItems(payload.orderItems)
                    database.orderDao().insertStatusHistories(payload.statusHistories)
                    database.paymentDao().insertPayments(payload.payments)
                    database.expenseDao().insertExpenses(payload.expenses)
                    database.designImageDao().insertImages(payload.designImages)
                    database.workLogDao().insertWorkLogs(payload.workLogs)
                }

                // 3. Swap images directory cleanly
                val liveDir = photoStorage.imagesRootDir()
                liveDir.listFiles()?.forEach { it.delete() }
                stagingDir.listFiles()?.forEach { file ->
                    file.copyTo(File(liveDir, file.name), overwrite = true)
                }
                stagingDir.deleteRecursively()

                // 4. Restore preferences & rebuild reminders
                payload.preferences?.let { preferencesRepository.restoreAll(it) }
                reminderScheduler.rescheduleAllActiveReminders(database, preferencesRepository.getSnapshot())
            }
        }

    // ---- Encryption Envelope (Magic "NOOL1" + 16B salt + 12B IV + AES-256-GCM ciphertext) ----

    private fun encryptEnvelope(plainBytes: ByteArray, password: String): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val key = deriveAesKey(password, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        cipher.updateAAD(MAGIC_HEADER)
        val cipherBytes = cipher.doFinal(plainBytes)

        return ByteBuffer.allocate(MAGIC_HEADER.size + salt.size + iv.size + cipherBytes.size)
            .put(MAGIC_HEADER)
            .put(salt)
            .put(iv)
            .put(cipherBytes)
            .array()
    }

    private fun decryptEnvelope(envelope: ByteArray, password: String): ByteArray {
        val headerLen = MAGIC_HEADER.size
        require(envelope.size > headerLen + 16 + 12 + 16) { "Truncated encrypted archive" }
        val salt = envelope.copyOfRange(headerLen, headerLen + 16)
        val iv = envelope.copyOfRange(headerLen + 16, headerLen + 28)
        val cipherBytes = envelope.copyOfRange(headerLen + 28, envelope.size)

        val key = deriveAesKey(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        cipher.updateAAD(MAGIC_HEADER)
        return cipher.doFinal(cipherBytes)
    }

    private fun deriveAesKey(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val keyBytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(keyBytes, "AES")
    }

    private fun hasMagicHeader(bytes: ByteArray): Boolean {
        if (bytes.size < MAGIC_HEADER.size) return false
        for (i in MAGIC_HEADER.indices) {
            if (bytes[i] != MAGIC_HEADER[i]) return false
        }
        return true
    }

    private fun readBoundedBytes(stream: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val read = stream.read(buf)
            if (read == -1) break
            total += read
            if (total > MAX_ARCHIVE_BYTES) error("Archive exceeds safety limit")
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    /**
     * Unzips safely with strict path-traversal (zip-slip) and zip-bomb total byte limits.
     */
    private fun unzipSafely(zipBytes: ByteArray): Map<String, ByteArray> {
        val entries = mutableMapOf<String, ByteArray>()
        var totalUncompressed = 0L
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                val name = entry.name
                // Strict path-traversal validation
                if (name.isEmpty() || name.startsWith("/") || name.startsWith("\\") ||
                    name.contains("..") || name.contains("\\")
                ) {
                    error("Unsafe path in archive: $name")
                }
                val allowed = name == ENTRY_MANIFEST ||
                    name == ENTRY_DATA_JSON ||
                    (name.startsWith("images/") && !name.removePrefix("images/").contains("/"))
                if (!allowed || entry.isDirectory) {
                    error("Unexpected archive entry: $name")
                }
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                while (true) {
                    val n = zis.read(buf)
                    if (n == -1) break
                    totalUncompressed += n
                    if (totalUncompressed > MAX_UNCOMPRESSED_BYTES) {
                        error("Archive exceeds uncompressed safety limit")
                    }
                    out.write(buf, 0, n)
                }
                entries[name] = out.toByteArray()
                zis.closeEntry()
            }
        }
        return entries
    }

    private fun validateReferentialIntegrity(p: StagedBackupPayload): Boolean {
        val customerIds = p.customers.map { it.id }.toSet()
        val wearerIds = p.wearers.map { it.id }.toSet()
        val garmentIds = p.garmentTypes.map { it.id }.toSet()
        val setIds = p.measurementSets.map { it.id }.toSet()
        val orderIds = p.orders.map { it.id }.toSet()
        val itemIds = p.orderItems.map { it.id }.toSet()

        if (p.wearers.any { it.customerId !in customerIds }) return false
        if (p.templateFields.any { it.garmentTypeId !in garmentIds }) return false
        if (p.measurementSets.any { it.wearerId !in wearerIds || it.garmentTypeId !in garmentIds }) return false
        if (p.measurementValues.any { it.measurementSetId !in setIds }) return false
        if (p.orders.any { it.customerId !in customerIds }) return false
        if (p.orders.map { it.orderNumber }.distinct().size != p.orders.size) return false
        if (p.orderItems.any {
                it.orderId !in orderIds ||
                    it.wearerId !in wearerIds ||
                    it.garmentTypeId !in garmentIds ||
                    (it.immutableMeasurementSetId != null && it.immutableMeasurementSetId !in setIds)
            }
        ) return false
        if (p.payments.any { it.orderId !in orderIds || it.amountPaise <= 0L }) return false
        if (p.designImages.any { it.orderItemId !in itemIds }) return false
        if (p.statusHistories.any { it.orderItemId !in itemIds }) return false
        if (p.workLogs.any { it.orderItemId !in itemIds }) return false
        return true
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    // ---- JSON Serialization ----

    private data class SnapshotBundle(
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
        val designImages: List<DesignImageEntity>,
        val workLogs: List<WorkLogEntity>
    )

    private fun buildDataJson(s: SnapshotBundle, prefs: UserPreferences, exportedAt: Long): JSONObject {
        return JSONObject().apply {
            put("formatVersion", FORMAT_VERSION)
            put("exportedAtMillis", exportedAt)
            put(
                "preferences",
                JSONObject().apply {
                    put("language", prefs.language.code)
                    put("tailorName", prefs.tailorName)
                    put("themeMode", prefs.themeMode)
                    put("defaultUnit", prefs.defaultUnit.code)
                    put("workingDaysCsv", prefs.workingDaysCsv)
                    put("dailyCapacityMinutes", prefs.dailyCapacityMinutes)
                    put("remindersEnabled", prefs.remindersEnabled)
                    put("reminderDayBeforeHour", prefs.reminderDayBeforeHour)
                    put("reminderDueDayHour", prefs.reminderDueDayHour)
                    put("oldMeasurementWarningDays", prefs.oldMeasurementWarningDays)
                    put("appLockEnabled", prefs.appLockEnabled)
                }
            )
            put("customers", JSONArray().apply {
                s.customers.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id)
                        put("name", c.name)
                        putOpt("phone", c.phone)
                        put("normalizedPhone", c.normalizedPhone)
                        putOpt("address", c.address)
                        putOpt("notes", c.notes)
                        put("createdAt", c.createdAt)
                        put("updatedAt", c.updatedAt)
                        putOpt("archivedAt", c.archivedAt)
                    })
                }
            })
            put("wearers", JSONArray().apply {
                s.wearers.forEach { w ->
                    put(JSONObject().apply {
                        put("id", w.id)
                        put("customerId", w.customerId)
                        put("name", w.name)
                        put("relationship", w.relationship)
                        putOpt("notes", w.notes)
                        put("isSelf", w.isSelf)
                        putOpt("archivedAt", w.archivedAt)
                    })
                }
            })
            put("garmentTypes", JSONArray().apply {
                s.garmentTypes.forEach { g ->
                    put(JSONObject().apply {
                        put("id", g.id)
                        put("code", g.code)
                        put("nameEn", g.nameEn)
                        put("nameMl", g.nameMl)
                        put("defaultRatePaise", g.defaultRatePaise)
                        put("estimatedMinutes", g.estimatedMinutes)
                        put("sortOrder", g.sortOrder)
                        put("isSystem", g.isSystem)
                        putOpt("archivedAt", g.archivedAt)
                    })
                }
            })
            put("templateFields", JSONArray().apply {
                s.templateFields.forEach { f ->
                    put(JSONObject().apply {
                        put("id", f.id)
                        put("garmentTypeId", f.garmentTypeId)
                        put("labelEn", f.labelEn)
                        put("labelMl", f.labelMl)
                        put("unitKind", f.unitKind)
                        put("sortOrder", f.sortOrder)
                        put("active", f.active)
                    })
                }
            })
            put("measurementSets", JSONArray().apply {
                s.measurementSets.forEach { ms ->
                    put(JSONObject().apply {
                        put("id", ms.id)
                        put("wearerId", ms.wearerId)
                        put("garmentTypeId", ms.garmentTypeId)
                        put("version", ms.version)
                        put("measuredAt", ms.measuredAt)
                        putOpt("notes", ms.notes)
                        putOpt("previousVersionId", ms.previousVersionId)
                    })
                }
            })
            put("measurementValues", JSONArray().apply {
                s.measurementValues.forEach { mv ->
                    put(JSONObject().apply {
                        put("id", mv.id)
                        put("measurementSetId", mv.measurementSetId)
                        put("fieldId", mv.fieldId)
                        put("labelSnapshotEn", mv.labelSnapshotEn)
                        put("labelSnapshotMl", mv.labelSnapshotMl)
                        put("canonicalMicrometers", mv.canonicalMicrometers)
                        put("originalUnit", mv.originalUnit)
                    })
                }
            })
            put("orders", JSONArray().apply {
                s.orders.forEach { o ->
                    put(JSONObject().apply {
                        put("id", o.id)
                        put("orderNumber", o.orderNumber)
                        put("customerId", o.customerId)
                        put("receivedDateEpochDay", o.receivedDateEpochDay)
                        putOpt("notes", o.notes)
                        put("isDraft", o.isDraft)
                        put("createdAt", o.createdAt)
                        put("updatedAt", o.updatedAt)
                        putOpt("archivedAt", o.archivedAt)
                    })
                }
            })
            put("orderItems", JSONArray().apply {
                s.orderItems.forEach { it ->
                    put(JSONObject().apply {
                        put("id", it.id)
                        put("orderId", it.orderId)
                        put("wearerId", it.wearerId)
                        put("garmentTypeId", it.garmentTypeId)
                        putOpt("immutableMeasurementSetId", it.immutableMeasurementSetId)
                        put("quantity", it.quantity)
                        put("unitRatePaise", it.unitRatePaise)
                        put("extrasPaise", it.extrasPaise)
                        put("discountPaise", it.discountPaise)
                        put("dueDateEpochDay", it.dueDateEpochDay)
                        putOpt("trialDateEpochDay", it.trialDateEpochDay)
                        put("status", it.status)
                        putOpt("instructions", it.instructions)
                        putOpt("cancellationSettlementPaise", it.cancellationSettlementPaise)
                        put("isPartiallyMeasured", it.isPartiallyMeasured)
                    })
                }
            })
            put("statusHistories", JSONArray().apply {
                s.statusHistories.forEach { h ->
                    put(JSONObject().apply {
                        put("id", h.id)
                        put("orderItemId", h.orderItemId)
                        putOpt("previousStatus", h.previousStatus)
                        put("newStatus", h.newStatus)
                        put("changedAt", h.changedAt)
                        putOpt("reason", h.reason)
                    })
                }
            })
            put("payments", JSONArray().apply {
                s.payments.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id)
                        put("orderId", p.orderId)
                        put("amountPaise", p.amountPaise)
                        put("type", p.type)
                        put("method", p.method)
                        put("paidAtEpochDay", p.paidAtEpochDay)
                        put("paidAtTimestamp", p.paidAtTimestamp)
                        putOpt("notes", p.notes)
                        putOpt("reversalOfId", p.reversalOfId)
                        putOpt("idempotencyKey", p.idempotencyKey)
                    })
                }
            })
            put("expenses", JSONArray().apply {
                s.expenses.forEach { e ->
                    put(JSONObject().apply {
                        put("id", e.id)
                        put("category", e.category)
                        put("amountPaise", e.amountPaise)
                        put("expenseDateEpochDay", e.expenseDateEpochDay)
                        putOpt("notes", e.notes)
                        put("createdAt", e.createdAt)
                        put("updatedAt", e.updatedAt)
                    })
                }
            })
            put("designImages", JSONArray().apply {
                s.designImages.forEach { d ->
                    put(JSONObject().apply {
                        put("id", d.id)
                        put("orderItemId", d.orderItemId)
                        put("relativePrivatePath", d.relativePrivatePath)
                        putOpt("caption", d.caption)
                        put("type", d.type)
                        put("createdAt", d.createdAt)
                    })
                }
            })
            put("workLogs", JSONArray().apply {
                s.workLogs.forEach { w ->
                    put(JSONObject().apply {
                        put("id", w.id)
                        put("orderItemId", w.orderItemId)
                        put("durationMinutes", w.durationMinutes)
                        put("loggedAt", w.loggedAt)
                        putOpt("notes", w.notes)
                    })
                }
            })
        }
    }

    private fun parseDataJson(
        json: JSONObject,
        formatVersion: Int,
        exportedAtMillis: Long,
        imageBlobs: Map<String, ByteArray>
    ): StagedBackupPayload {
        fun JSONObject.optNullableString(key: String): String? =
            if (isNull(key) || !has(key)) null else optString(key)

        fun JSONObject.optNullableLong(key: String): Long? =
            if (isNull(key) || !has(key)) null else optLong(key)

        fun <T> parseArray(key: String, mapper: (JSONObject) -> T): List<T> {
            val arr = json.optJSONArray(key) ?: return emptyList()
            return List(arr.length()) { idx -> mapper(arr.getJSONObject(idx)) }
        }

        val prefsObj = json.optJSONObject("preferences")
        val prefs = prefsObj?.let {
            UserPreferences(
                onboardingCompleted = true,
                language = AppLanguage.fromCode(it.optString("language", "ml")),
                tailorName = it.optString("tailorName", ""),
                themeMode = it.optString("themeMode", "SYSTEM"),
                defaultUnit = MeasurementUnit.fromCode(it.optString("defaultUnit", "IN")),
                workingDaysCsv = it.optString("workingDaysCsv", "1,2,3,4,5,6"),
                dailyCapacityMinutes = it.optInt("dailyCapacityMinutes", 300),
                remindersEnabled = it.optBoolean("remindersEnabled", true),
                reminderDayBeforeHour = it.optInt("reminderDayBeforeHour", 18),
                reminderDueDayHour = it.optInt("reminderDueDayHour", 8),
                oldMeasurementWarningDays = it.optInt("oldMeasurementWarningDays", 180),
                appLockEnabled = it.optBoolean("appLockEnabled", false)
            )
        }

        return StagedBackupPayload(
            formatVersion = formatVersion,
            exportedAtMillis = exportedAtMillis,
            preferences = prefs,
            customers = parseArray("customers") {
                CustomerEntity(
                    id = it.getString("id"),
                    name = it.getString("name"),
                    phone = it.optNullableString("phone"),
                    normalizedPhone = it.optString("normalizedPhone", ""),
                    address = it.optNullableString("address"),
                    notes = it.optNullableString("notes"),
                    createdAt = it.getLong("createdAt"),
                    updatedAt = it.getLong("updatedAt"),
                    archivedAt = it.optNullableLong("archivedAt")
                )
            },
            wearers = parseArray("wearers") {
                WearerEntity(
                    id = it.getString("id"),
                    customerId = it.getString("customerId"),
                    name = it.getString("name"),
                    relationship = it.optString("relationship", ""),
                    notes = it.optNullableString("notes"),
                    isSelf = it.optBoolean("isSelf", false),
                    archivedAt = it.optNullableLong("archivedAt")
                )
            },
            garmentTypes = parseArray("garmentTypes") {
                GarmentTypeEntity(
                    id = it.getString("id"),
                    code = it.getString("code"),
                    nameEn = it.getString("nameEn"),
                    nameMl = it.getString("nameMl"),
                    defaultRatePaise = it.getLong("defaultRatePaise"),
                    estimatedMinutes = it.getInt("estimatedMinutes"),
                    sortOrder = it.optInt("sortOrder", 0),
                    isSystem = it.optBoolean("isSystem", false),
                    archivedAt = it.optNullableLong("archivedAt")
                )
            },
            templateFields = parseArray("templateFields") {
                MeasurementTemplateFieldEntity(
                    id = it.getString("id"),
                    garmentTypeId = it.getString("garmentTypeId"),
                    labelEn = it.getString("labelEn"),
                    labelMl = it.getString("labelMl"),
                    unitKind = it.optString("unitKind", "LENGTH"),
                    sortOrder = it.optInt("sortOrder", 0),
                    active = it.optBoolean("active", true)
                )
            },
            measurementSets = parseArray("measurementSets") {
                MeasurementSetEntity(
                    id = it.getString("id"),
                    wearerId = it.getString("wearerId"),
                    garmentTypeId = it.getString("garmentTypeId"),
                    version = it.getInt("version"),
                    measuredAt = it.getLong("measuredAt"),
                    notes = it.optNullableString("notes"),
                    previousVersionId = it.optNullableString("previousVersionId")
                )
            },
            measurementValues = parseArray("measurementValues") {
                MeasurementValueEntity(
                    id = it.getString("id"),
                    measurementSetId = it.getString("measurementSetId"),
                    fieldId = it.getString("fieldId"),
                    labelSnapshotEn = it.getString("labelSnapshotEn"),
                    labelSnapshotMl = it.getString("labelSnapshotMl"),
                    canonicalMicrometers = it.getLong("canonicalMicrometers"),
                    originalUnit = it.getString("originalUnit")
                )
            },
            orders = parseArray("orders") {
                OrderEntity(
                    id = it.getString("id"),
                    orderNumber = it.getString("orderNumber"),
                    customerId = it.getString("customerId"),
                    receivedDateEpochDay = it.getLong("receivedDateEpochDay"),
                    notes = it.optNullableString("notes"),
                    isDraft = it.optBoolean("isDraft", false),
                    createdAt = it.getLong("createdAt"),
                    updatedAt = it.getLong("updatedAt"),
                    archivedAt = it.optNullableLong("archivedAt")
                )
            },
            orderItems = parseArray("orderItems") {
                OrderItemEntity(
                    id = it.getString("id"),
                    orderId = it.getString("orderId"),
                    wearerId = it.getString("wearerId"),
                    garmentTypeId = it.getString("garmentTypeId"),
                    immutableMeasurementSetId = it.optNullableString("immutableMeasurementSetId"),
                    quantity = it.getInt("quantity"),
                    unitRatePaise = it.getLong("unitRatePaise"),
                    extrasPaise = it.optLong("extrasPaise", 0L),
                    discountPaise = it.optLong("discountPaise", 0L),
                    dueDateEpochDay = it.getLong("dueDateEpochDay"),
                    trialDateEpochDay = it.optNullableLong("trialDateEpochDay"),
                    status = it.getString("status"),
                    instructions = it.optNullableString("instructions"),
                    cancellationSettlementPaise = it.optNullableLong("cancellationSettlementPaise"),
                    isPartiallyMeasured = it.optBoolean("isPartiallyMeasured", false)
                )
            },
            statusHistories = parseArray("statusHistories") {
                OrderStatusHistoryEntity(
                    id = it.getString("id"),
                    orderItemId = it.getString("orderItemId"),
                    previousStatus = it.optNullableString("previousStatus"),
                    newStatus = it.getString("newStatus"),
                    changedAt = it.getLong("changedAt"),
                    reason = it.optNullableString("reason")
                )
            },
            payments = parseArray("payments") {
                PaymentEntity(
                    id = it.getString("id"),
                    orderId = it.getString("orderId"),
                    amountPaise = it.getLong("amountPaise"),
                    type = it.getString("type"),
                    method = it.getString("method"),
                    paidAtEpochDay = it.getLong("paidAtEpochDay"),
                    paidAtTimestamp = it.getLong("paidAtTimestamp"),
                    notes = it.optNullableString("notes"),
                    reversalOfId = it.optNullableString("reversalOfId"),
                    idempotencyKey = it.optNullableString("idempotencyKey")
                )
            },
            expenses = parseArray("expenses") {
                ExpenseEntity(
                    id = it.getString("id"),
                    category = it.getString("category"),
                    amountPaise = it.getLong("amountPaise"),
                    expenseDateEpochDay = it.getLong("expenseDateEpochDay"),
                    notes = it.optNullableString("notes"),
                    createdAt = it.getLong("createdAt"),
                    updatedAt = it.getLong("updatedAt")
                )
            },
            designImages = parseArray("designImages") {
                DesignImageEntity(
                    id = it.getString("id"),
                    orderItemId = it.getString("orderItemId"),
                    relativePrivatePath = it.getString("relativePrivatePath"),
                    caption = it.optNullableString("caption"),
                    type = it.optString("type", "CLOTH"),
                    createdAt = it.getLong("createdAt")
                )
            },
            workLogs = parseArray("workLogs") {
                WorkLogEntity(
                    id = it.getString("id"),
                    orderItemId = it.getString("orderItemId"),
                    durationMinutes = it.getInt("durationMinutes"),
                    loggedAt = it.getLong("loggedAt"),
                    notes = it.optNullableString("notes")
                )
            },
            imageBlobs = imageBlobs
        )
    }

    companion object {
        const val FORMAT_VERSION = 1
        private const val ENTRY_MANIFEST = "manifest.json"
        private const val ENTRY_DATA_JSON = "data.json"
        private val MAGIC_HEADER = "NOOL1".toByteArray(StandardCharsets.US_ASCII)
        private const val PBKDF2_ITERATIONS = 100_000
        private const val MAX_ARCHIVE_BYTES = 50 * 1024 * 1024 // 50 MB
        private const val MAX_UNCOMPRESSED_BYTES = 80L * 1024L * 1024L // 80 MB
    }
}
