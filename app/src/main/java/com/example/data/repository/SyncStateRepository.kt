package com.example.data.repository

import com.example.core.firebase.FirestoreErrorKind
import com.example.core.firebase.NetworkMonitor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap

enum class SyncBadgeState {
    SYNCED,
    PENDING_SYNC,
    OFFLINE,
    SYNC_ERROR
}

data class CollectionMetadataStatus(
    val hasPendingWrites: Boolean = false,
    val isFromCache: Boolean = true
)

data class SyncUiStatus(
    val badge: SyncBadgeState = SyncBadgeState.OFFLINE,
    val isOnline: Boolean = false,
    val hasPendingWrites: Boolean = false,
    val isShowingCachedData: Boolean = true,
    val pendingCollectionsCount: Int = 0,
    val lastConfirmedSyncMillis: Long? = null,
    val lastErrorKind: FirestoreErrorKind? = null,
    val lastErrorMessage: String? = null
)

/**
 * Tracks honest synchronization state from actual Firestore SnapshotMetadata
 * (hasPendingWrites, isFromCache), write results, and ConnectivityManager status.
 * Cached reads alone are NEVER reported as server-confirmed sync.
 */
class SyncStateRepository(
    private val networkMonitor: NetworkMonitor
) {
    private val collectionStates = ConcurrentHashMap<String, CollectionMetadataStatus>()
    private val _status = MutableStateFlow(
        SyncUiStatus(
            badge = if (networkMonitor.isOnline()) SyncBadgeState.PENDING_SYNC else SyncBadgeState.OFFLINE,
            isOnline = networkMonitor.isOnline()
        )
    )
    val status: StateFlow<SyncUiStatus> = _status.asStateFlow()

    fun updateNetworkOnline(online: Boolean) {
        recompute(onlineOverride = online)
    }

    fun reportSnapshotMetadata(
        collectionKey: String,
        hasPendingWrites: Boolean,
        isFromCache: Boolean
    ) {
        collectionStates[collectionKey] = CollectionMetadataStatus(
            hasPendingWrites = hasPendingWrites,
            isFromCache = isFromCache
        )
        val confirmedNow = !hasPendingWrites && !isFromCache && networkMonitor.isOnline()
        recompute(
            confirmedSyncMillis = if (confirmedNow) System.currentTimeMillis() else null,
            clearError = confirmedNow
        )
    }

    fun reportWriteSuccess(serverConfirmed: Boolean) {
        recompute(
            confirmedSyncMillis = if (serverConfirmed) System.currentTimeMillis() else null,
            clearError = true
        )
    }

    fun reportError(kind: FirestoreErrorKind, message: String) {
        _status.update { current ->
            current.copy(
                badge = if (kind == FirestoreErrorKind.OFFLINE_OR_UNAVAILABLE && !networkMonitor.isOnline()) {
                    SyncBadgeState.OFFLINE
                } else {
                    SyncBadgeState.SYNC_ERROR
                },
                lastErrorKind = kind,
                lastErrorMessage = message
            )
        }
    }

    fun clearError() {
        recompute(clearError = true)
    }

    fun resetForAccountChange() {
        collectionStates.clear()
        val online = networkMonitor.isOnline()
        _status.value = SyncUiStatus(
            badge = if (online) SyncBadgeState.PENDING_SYNC else SyncBadgeState.OFFLINE,
            isOnline = online
        )
    }

    private fun recompute(
        onlineOverride: Boolean? = null,
        confirmedSyncMillis: Long? = null,
        clearError: Boolean = false
    ) {
        val online = onlineOverride ?: networkMonitor.isOnline()
        val values = collectionStates.values.toList()
        val pendingCount = values.count { it.hasPendingWrites }
        val anyPending = pendingCount > 0
        val anyFromCache = values.isEmpty() || values.any { it.isFromCache }

        _status.update { prev ->
            val errKind = if (clearError) null else prev.lastErrorKind
            val errMsg = if (clearError) null else prev.lastErrorMessage
            val lastSync = confirmedSyncMillis ?: prev.lastConfirmedSyncMillis

            val badge = when {
                errKind != null && errKind != FirestoreErrorKind.OFFLINE_OR_UNAVAILABLE -> SyncBadgeState.SYNC_ERROR
                !online -> if (anyPending) SyncBadgeState.PENDING_SYNC else SyncBadgeState.OFFLINE
                anyPending -> SyncBadgeState.PENDING_SYNC
                lastSync != null && !anyFromCache -> SyncBadgeState.SYNCED
                else -> SyncBadgeState.PENDING_SYNC
            }

            prev.copy(
                badge = badge,
                isOnline = online,
                hasPendingWrites = anyPending,
                isShowingCachedData = anyFromCache,
                pendingCollectionsCount = pendingCount,
                lastConfirmedSyncMillis = lastSync,
                lastErrorKind = errKind,
                lastErrorMessage = errMsg
            )
        }
    }
}
