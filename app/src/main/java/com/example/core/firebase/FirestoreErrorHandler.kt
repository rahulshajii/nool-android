package com.example.core.firebase

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

enum class FirestoreErrorKind {
    PERMISSION_DENIED,
    QUOTA_EXCEEDED,
    OFFLINE_OR_UNAVAILABLE,
    CONFLICT_OR_PRECONDITION,
    INDEX_REQUIRED,
    UNKNOWN
}

fun unwrapFirestoreThrowable(exception: Throwable): Throwable {
    val causes = generateSequence(exception) { it.cause }
    return causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception
}

fun classifyFirestoreError(exception: Throwable): FirestoreErrorKind {
    val root = unwrapFirestoreThrowable(exception)
    val fsEx = root as? FirebaseFirestoreException
    val msg = root.message.orEmpty()
    return when {
        fsEx?.code == FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED ||
            msg.contains("Quota exceeded", ignoreCase = true) -> FirestoreErrorKind.QUOTA_EXCEEDED
        fsEx?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED -> FirestoreErrorKind.PERMISSION_DENIED
        fsEx?.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
            fsEx?.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> FirestoreErrorKind.OFFLINE_OR_UNAVAILABLE
        fsEx?.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION &&
            msg.contains("index", ignoreCase = true) -> FirestoreErrorKind.INDEX_REQUIRED
        fsEx?.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION ||
            fsEx?.code == FirebaseFirestoreException.Code.ABORTED -> FirestoreErrorKind.CONFLICT_OR_PRECONDITION
        else -> FirestoreErrorKind.UNKNOWN
    }
}

/**
 * Mandatory structured JSON error logger for all Firestore read/write/listener operations.
 */
fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val rootError = unwrapFirestoreThrowable(exception)

    val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}
