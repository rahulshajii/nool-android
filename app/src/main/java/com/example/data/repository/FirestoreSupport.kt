package com.example.data.repository

import com.example.core.firebase.OperationType
import com.example.core.firebase.classifyFirestoreError
import com.example.core.firebase.handleFirestoreError
import com.example.core.localization.AppLanguage
import com.example.core.model.MeasurementUnit
import com.example.data.preferences.UserPreferences
import com.example.data.remote.FsBusinessSettings
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.time.ZoneId

internal fun Map<String, Any?>.stripNulls(): Map<String, Any> {
    val result = LinkedHashMap<String, Any>(size)
    for ((k, v) in this) {
        if (v != null) result[k] = v
    }
    return result
}

internal fun <T : Any> Query.observeCollection(
    ownerUid: String,
    collectionKey: String,
    pathForLogging: String,
    clazz: Class<T>,
    syncState: SyncStateRepository,
    auth: FirebaseAuth = Firebase.auth
): Flow<List<T>> = snapshots(MetadataChanges.INCLUDE)
    .map { querySnapshot ->
        syncState.reportSnapshotMetadata(
            collectionKey = collectionKey,
            hasPendingWrites = querySnapshot.metadata.hasPendingWrites(),
            isFromCache = querySnapshot.metadata.isFromCache()
        )
        querySnapshot.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    }
    .catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        if (auth.currentUser?.uid == ownerUid) {
            handleFirestoreError(root, OperationType.LIST, pathForLogging)
            syncState.reportError(
                kind = classifyFirestoreError(root),
                message = root.localizedMessage ?: "Failed to load $collectionKey"
            )
        }
        throw error
    }

internal fun userDoc(db: FirebaseFirestore, uid: String): DocumentReference =
    db.collection("users").document(uid)

class SettingsRepository(
    private val db: FirebaseFirestore,
    private val ownerUid: String,
    private val syncState: SyncStateRepository,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val profileRef get() = userDoc(db, ownerUid)
    private val settingsRef get() = profileRef.collection("settings").document("business")

    private fun requireOwner(): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == ownerUid) { "Signed-in user changed; refusing cross-user access." }
        return uid
    }

    suspend fun ensureOwnerProfileAndSeedDefaults(): Result<Boolean> {
        return try {
            val uid = requireOwner()
            val user = auth.currentUser
            val profileSnap = runCatching { profileRef.get().await() }.getOrNull()
            if (profileSnap == null || !profileSnap.exists()) {
                val payload = mapOf(
                    "schemaVersion" to 1L,
                    "displayName" to user?.displayName?.trim()?.take(120)?.takeIf { it.isNotEmpty() },
                    "email" to user?.email?.trim()?.take(200)?.takeIf { it.isNotEmpty() },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).stripNulls()
                profileRef.set(payload).await()
            }

            // Seed default garment types and templates ONLY if none exist yet (never inserts fake customers/orders)
            val existingGarments = profileRef.collection("garmentTypes").limit(1).get().await()
            if (existingGarments.isEmpty) {
                DefaultFirestoreSeeder.seedDefaultGarmentsAndTemplates(db, uid)
            }

            // Check if owner already has synced business settings or existing data (for seamless new-device restore)
            val existingSettings = runCatching { settingsRef.get().await() }.getOrNull()
            val existingCustomers = runCatching { profileRef.collection("customers").limit(1).get().await() }.getOrNull()
            val hasExistingWorkspace = (existingSettings?.exists() == true) ||
                (existingCustomers != null && !existingCustomers.isEmpty)

            syncState.reportWriteSuccess(serverConfirmed = true)
            Result.success(hasExistingWorkspace)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$ownerUid")
            syncState.reportError(classifyFirestoreError(e), e.localizedMessage ?: "Failed to initialize workspace")
            Result.failure(e)
        }
    }

    suspend fun fetchBusinessSettings(): FsBusinessSettings? {
        return try {
            requireOwner()
            val snap = settingsRef.get().await()
            if (!snap.exists()) null
            else snap.toObject(FsBusinessSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, settingsRef.path)
            null
        }
    }

    suspend fun saveBusinessSettings(prefs: UserPreferences): Result<Unit> {
        return try {
            requireOwner()
            val existing = runCatching { settingsRef.get().await() }.getOrNull()
            val tz = ZoneId.systemDefault().id.take(80).ifBlank { "Asia/Kolkata" }
            if (existing != null && existing.exists()) {
                val updateMap = mapOf(
                    "language" to prefs.language.code,
                    "defaultUnit" to prefs.defaultUnit.code,
                    "timezone" to tz,
                    "tailorName" to prefs.tailorName.trim().take(120),
                    "themeMode" to prefs.themeMode.takeIf { it in setOf("SYSTEM", "LIGHT", "DARK") }.orEmpty().ifBlank { "SYSTEM" },
                    "workingDaysCsv" to prefs.workingDaysCsv.ifBlank { "1,2,3,4,5,6" }.take(30),
                    "dailyCapacityMinutes" to prefs.dailyCapacityMinutes.coerceIn(30, 960).toLong(),
                    "remindersEnabled" to prefs.remindersEnabled,
                    "reminderDayBeforeHour" to prefs.reminderDayBeforeHour.coerceIn(0, 23).toLong(),
                    "reminderDueDayHour" to prefs.reminderDueDayHour.coerceIn(0, 23).toLong(),
                    "oldMeasurementWarningDays" to prefs.oldMeasurementWarningDays.coerceIn(7, 3650).toLong(),
                    "onboardingCompleted" to prefs.onboardingCompleted,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                settingsRef.update(updateMap).await()
            } else {
                val createMap = mapOf(
                    "schemaVersion" to 1L,
                    "language" to prefs.language.code,
                    "currency" to "INR",
                    "defaultUnit" to prefs.defaultUnit.code,
                    "timezone" to tz,
                    "tailorName" to prefs.tailorName.trim().take(120).takeIf { it.isNotEmpty() },
                    "themeMode" to prefs.themeMode.takeIf { it in setOf("SYSTEM", "LIGHT", "DARK") }.orEmpty().ifBlank { "SYSTEM" },
                    "workingDaysCsv" to prefs.workingDaysCsv.ifBlank { "1,2,3,4,5,6" }.take(30),
                    "dailyCapacityMinutes" to prefs.dailyCapacityMinutes.coerceIn(30, 960).toLong(),
                    "remindersEnabled" to prefs.remindersEnabled,
                    "reminderDayBeforeHour" to prefs.reminderDayBeforeHour.coerceIn(0, 23).toLong(),
                    "reminderDueDayHour" to prefs.reminderDueDayHour.coerceIn(0, 23).toLong(),
                    "oldMeasurementWarningDays" to prefs.oldMeasurementWarningDays.coerceIn(7, 3650).toLong(),
                    "onboardingCompleted" to prefs.onboardingCompleted,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).stripNulls()
                settingsRef.set(createMap).await()
            }
            if (prefs.tailorName.isNotBlank()) {
                runCatching {
                    profileRef.update(
                        mapOf(
                            "businessName" to prefs.tailorName.trim().take(120),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            syncState.reportWriteSuccess(serverConfirmed = false)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, settingsRef.path)
            syncState.reportError(classifyFirestoreError(e), e.localizedMessage ?: "Failed to save settings")
            Result.failure(e)
        }
    }

    suspend fun verifyServerSync(): Result<Unit> {
        return try {
            requireOwner()
            profileRef.get(Source.SERVER).await()
            syncState.reportWriteSuccess(serverConfirmed = true)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, profileRef.path)
            syncState.reportError(classifyFirestoreError(e), e.localizedMessage ?: "Unable to reach server")
            Result.failure(e)
        }
    }
}

object DefaultFirestoreSeeder {
    private data class SeedGarment(
        val id: String,
        val code: String,
        val nameEn: String,
        val nameMl: String,
        val ratePaise: Long,
        val minutes: Long,
        val sortOrder: Long,
        val fields: List<Triple<String, String, String>> // fieldId, en, ml
    )

    private val defaults = listOf(
        SeedGarment(
            id = "blouse",
            code = "BLOUSE",
            nameEn = "Blouse",
            nameMl = "ബ്ലൗസ്",
            ratePaise = 45000L,
            minutes = 90L,
            sortOrder = 1L,
            fields = listOf(
                Triple("blouse_bust", "Bust / Chest", "ചെസ്റ്റ് / മാറിടം"),
                Triple("blouse_waist", "Waist", "അരക്കെട്ട്"),
                Triple("blouse_shoulder", "Shoulder", "തോൾ"),
                Triple("blouse_armhole", "Armhole", "കൈക്കുഴി"),
                Triple("blouse_sleeve_len", "Sleeve length", "കൈ നീളം"),
                Triple("blouse_sleeve_rnd", "Sleeve round", "കൈ വണ്ണം"),
                Triple("blouse_front_neck", "Front neck depth", "മുൻ കഴുത്ത്"),
                Triple("blouse_back_neck", "Back neck depth", "പിൻ കഴുത്ത്"),
                Triple("blouse_length", "Blouse length", "ബ്ലൗസ് നീളം")
            )
        ),
        SeedGarment(
            id = "churidar",
            code = "CHURIDAR",
            nameEn = "Churidar",
            nameMl = "ചുരിദാർ",
            ratePaise = 65000L,
            minutes = 120L,
            sortOrder = 2L,
            fields = listOf(
                Triple("churi_chest", "Chest", "ചെസ്റ്റ്"),
                Triple("churi_waist", "Waist", "അരക്കെട്ട്"),
                Triple("churi_hip", "Hip", "ഹിപ്പ്"),
                Triple("churi_shoulder", "Shoulder", "തോൾ"),
                Triple("churi_armhole", "Armhole", "കൈക്കുഴി"),
                Triple("churi_sleeve_len", "Sleeve length", "കൈ നീളം"),
                Triple("churi_top_len", "Top length", "ടോപ്പ് നീളം"),
                Triple("churi_bottom_len", "Bottom length", "പാന്റ് നീളം"),
                Triple("churi_thigh", "Thigh", "തുട"),
                Triple("churi_ankle", "Ankle / Bottom round", "കാൽ വണ്ണം")
            )
        ),
        SeedGarment(
            id = "kurti",
            code = "KURTI",
            nameEn = "Kurti",
            nameMl = "കുർത്തി",
            ratePaise = 40000L,
            minutes = 90L,
            sortOrder = 3L,
            fields = listOf(
                Triple("kurti_bust", "Bust", "ചെസ്റ്റ്"),
                Triple("kurti_waist", "Waist", "അരക്കെട്ട്"),
                Triple("kurti_hip", "Hip", "ഹിപ്പ്"),
                Triple("kurti_shoulder", "Shoulder", "തോൾ"),
                Triple("kurti_armhole", "Armhole", "കൈക്കുഴി"),
                Triple("kurti_sleeve_len", "Sleeve length", "കൈ നീളം"),
                Triple("kurti_neck", "Neck depth", "കഴുത്ത്"),
                Triple("kurti_full_len", "Full length", "ആകെ നീളം")
            )
        ),
        SeedGarment(
            id = "petticoat",
            code = "PETTICOAT",
            nameEn = "Petticoat",
            nameMl = "അടിപ്പാവാട",
            ratePaise = 20000L,
            minutes = 45L,
            sortOrder = 4L,
            fields = listOf(
                Triple("petti_waist", "Waist", "അരക്കെട്ട്"),
                Triple("petti_hip", "Hip", "ഹിപ്പ്"),
                Triple("petti_length", "Length", "നീളം"),
                Triple("petti_bottom", "Bottom width", "താഴത്തെ വീതി")
            )
        ),
        SeedGarment(
            id = "alterations",
            code = "ALTERATIONS",
            nameEn = "Alterations",
            nameMl = "അൾട്ടറേഷൻ",
            ratePaise = 15000L,
            minutes = 30L,
            sortOrder = 5L,
            fields = listOf(
                Triple("alt_custom_1", "Length / Adjust 1", "നീളം / മാറ്റം 1"),
                Triple("alt_custom_2", "Width / Adjust 2", "വീതി / മാറ്റം 2")
            )
        ),
        SeedGarment(
            id = "other",
            code = "OTHER",
            nameEn = "Other",
            nameMl = "മറ്റുള്ളവ",
            ratePaise = 30000L,
            minutes = 60L,
            sortOrder = 6L,
            fields = listOf(
                Triple("other_length", "Length", "നീളം"),
                Triple("other_chest", "Chest / Waist", "ചെസ്റ്റ് / അരക്കെട്ട്")
            )
        )
    )

    suspend fun seedDefaultGarmentsAndTemplates(db: FirebaseFirestore, uid: String) {
        val ownerRef = userDoc(db, uid)
        val batch = db.batch()
        defaults.forEach { g ->
            val garmentRef = ownerRef.collection("garmentTypes").document(g.id)
            batch.set(
                garmentRef,
                mapOf(
                    "schemaVersion" to 1L,
                    "code" to g.code,
                    "nameEn" to g.nameEn,
                    "nameMl" to g.nameMl,
                    "defaultRatePaise" to g.ratePaise,
                    "estimatedMinutes" to g.minutes,
                    "sortOrder" to g.sortOrder,
                    "systemType" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val templateRef = ownerRef.collection("measurementTemplates").document(g.id)
            val fieldsList = g.fields.mapIndexed { idx, (fId, en, ml) ->
                mapOf(
                    "fieldId" to fId,
                    "labelEn" to en,
                    "labelMl" to ml,
                    "unitKind" to "LENGTH",
                    "sortOrder" to (idx + 1).toLong(),
                    "active" to true
                )
            }
            batch.set(
                templateRef,
                mapOf(
                    "schemaVersion" to 1L,
                    "garmentTypeId" to g.id,
                    "version" to 1L,
                    "fields" to fieldsList,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
        batch.commit().await()
    }
}

fun FsBusinessSettings.toUserPreferences(existingAppLock: Boolean): UserPreferences = UserPreferences(
    onboardingCompleted = onboardingCompleted,
    language = AppLanguage.fromCode(language),
    tailorName = tailorName.orEmpty(),
    themeMode = themeMode.ifBlank { "SYSTEM" },
    defaultUnit = MeasurementUnit.fromCode(defaultUnit),
    workingDaysCsv = workingDaysCsv.ifBlank { "1,2,3,4,5,6" },
    dailyCapacityMinutes = dailyCapacityMinutes.toInt().coerceIn(30, 960),
    remindersEnabled = remindersEnabled,
    reminderDayBeforeHour = reminderDayBeforeHour.toInt().coerceIn(0, 23),
    reminderDueDayHour = reminderDueDayHour.toInt().coerceIn(0, 23),
    oldMeasurementWarningDays = oldMeasurementWarningDays.toInt().coerceIn(7, 3650),
    appLockEnabled = existingAppLock
)
