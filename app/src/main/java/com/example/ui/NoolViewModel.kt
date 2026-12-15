package com.example.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.NoolApplication
import com.example.R
import com.example.core.backup.BackupInspectResult
import com.example.core.backup.BackupManager
import com.example.core.backup.BackupPreviewSummary
import com.example.core.backup.StagedBackupPayload
import com.example.core.designs.DesignPhotoStorage
import com.example.core.firebase.FirestoreProvider
import com.example.core.firebase.classifyFirestoreError
import com.example.core.firebase.unwrapFirestoreThrowable
import com.example.core.localization.AppLanguage
import com.example.core.model.AggregateOrderStatus
import com.example.core.model.DateUtils
import com.example.core.model.DesignImageType
import com.example.core.model.ExpenseCategory
import com.example.core.model.MeasurementUnit
import com.example.core.model.OrderItemStatus
import com.example.core.model.PaymentMethod
import com.example.core.model.PaymentType
import com.example.core.notifications.ReminderScheduler
import com.example.data.entity.CustomerEntity
import com.example.data.entity.DesignImageEntity
import com.example.data.entity.ExpenseEntity
import com.example.data.entity.GarmentTypeEntity
import com.example.data.entity.MeasurementTemplateFieldEntity
import com.example.data.entity.OrderEntity
import com.example.data.entity.PaymentEntity
import com.example.data.entity.WearerEntity
import com.example.data.entity.WorkLogEntity
import com.example.data.preferences.PreferencesRepository
import com.example.data.preferences.UserPreferences
import com.example.data.repository.CloudImportHelper
import com.example.data.repository.CloudImportOutcome
import com.example.data.repository.LocalMigrationPreview
import com.example.data.repository.MeasurementFieldValueInput
import com.example.data.repository.MeasurementSetWithValues
import com.example.data.repository.NewOrderItemInput
import com.example.data.repository.NoolRepository
import com.example.data.repository.OrderItemDetail
import com.example.data.repository.OrderSummaryModel
import com.example.data.repository.PaymentValidationResult
import com.example.data.repository.SyncBadgeState
import com.example.data.repository.SyncStateRepository
import com.example.data.repository.SyncUiStatus
import com.example.domain.usecase.ParsedVoiceOrder
import com.example.domain.usecase.WorkloadEstimator
import com.example.domain.usecase.WorkloadEvaluation
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DashboardMetrics(
    val activeOrdersCount: Int = 0,
    val itemsDueTodayCount: Int = 0,
    val readyItemsCount: Int = 0,
    val overdueItemsCount: Int = 0,
    val totalOutstandingPaise: Long = 0L,
    val overdueItems: List<Pair<OrderSummaryModel, OrderItemDetail>> = emptyList(),
    val todayItems: List<Pair<OrderSummaryModel, OrderItemDetail>> = emptyList(),
    val recentOrders: List<OrderSummaryModel> = emptyList()
)

class NoolViewModel(
    val ownerUid: String,
    val ownerDisplayName: String?,
    val ownerEmail: String?,
    val repository: NoolRepository,
    val preferencesRepository: PreferencesRepository,
    val backupManager: BackupManager,
    val photoStorage: DesignPhotoStorage,
    val reminderScheduler: ReminderScheduler,
    val cloudImportHelper: CloudImportHelper
) : ViewModel() {

    val syncStatus: StateFlow<SyncUiStatus> = repository.syncStateRepository.status

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())

    private fun <T> Flow<T>.safeFirestoreStateIn(initial: T): StateFlow<T> =
        this.catch { error ->
            val rootError = unwrapFirestoreThrowable(error)
            if (rootError !is com.google.firebase.firestore.FirebaseFirestoreException && error is CancellationException) {
                throw error
            }
            repository.syncStateRepository.reportError(
                classifyFirestoreError(rootError),
                rootError.localizedMessage ?: "Sync error"
            )
            emit(initial)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), initial)

    val allCustomers: StateFlow<List<CustomerEntity>> =
        repository.observeAllCustomers().safeFirestoreStateIn(emptyList())

    val activeCustomers: StateFlow<List<CustomerEntity>> =
        repository.observeActiveCustomers().safeFirestoreStateIn(emptyList())

    val allWearers: StateFlow<List<WearerEntity>> =
        repository.observeAllActiveWearers().safeFirestoreStateIn(emptyList())

    val allGarmentTypes: StateFlow<List<GarmentTypeEntity>> =
        repository.observeAllGarmentTypes().safeFirestoreStateIn(emptyList())

    val activeGarmentTypes: StateFlow<List<GarmentTypeEntity>> =
        repository.observeActiveGarmentTypes().safeFirestoreStateIn(emptyList())

    val allTemplateFields: StateFlow<List<MeasurementTemplateFieldEntity>> =
        repository.observeAllTemplateFields().safeFirestoreStateIn(emptyList())

    val allMeasurementSets: StateFlow<List<MeasurementSetWithValues>> =
        repository.observeAllMeasurementSetsWithValues().safeFirestoreStateIn(emptyList())

    val allOrders: StateFlow<List<OrderSummaryModel>> =
        repository.observeAllOrderSummaries().safeFirestoreStateIn(emptyList())

    val allPayments: StateFlow<List<PaymentEntity>> =
        repository.observeAllPayments().safeFirestoreStateIn(emptyList())

    val allExpenses: StateFlow<List<ExpenseEntity>> =
        repository.observeAllExpenses().safeFirestoreStateIn(emptyList())

    val allWorkLogs: StateFlow<List<WorkLogEntity>> =
        repository.observeAllWorkLogs().safeFirestoreStateIn(emptyList())

    val allDesignImages: StateFlow<List<DesignImageEntity>> =
        repository.observeAllDesignImages().safeFirestoreStateIn(emptyList())

    val dashboardMetrics: StateFlow<DashboardMetrics> = allOrders
        .combine(preferences) { orders, _ ->
            val today = DateUtils.todayEpochDay()
            val activeOrders = orders.filter {
                !it.order.isDraft &&
                    it.aggregateStatus != AggregateOrderStatus.DELIVERED &&
                    it.aggregateStatus != AggregateOrderStatus.CANCELLED
            }
            val allNonDraftPairs = orders
                .filter { !it.order.isDraft }
                .flatMap { summary -> summary.items.map { summary to it } }

            val todayDue = allNonDraftPairs.filter { (_, item) ->
                item.statusEnum.isActive() && item.item.dueDateEpochDay == today
            }
            val overdue = allNonDraftPairs
                .filter { (_, item) -> item.isOverdue }
                .sortedBy { it.second.item.dueDateEpochDay }
            val ready = allNonDraftPairs.filter { (_, item) ->
                item.statusEnum == OrderItemStatus.READY
            }
            val totalOutstanding = orders
                .filter { !it.order.isDraft }
                .sumOf { it.finance.outstandingPaise }

            DashboardMetrics(
                activeOrdersCount = activeOrders.size,
                itemsDueTodayCount = todayDue.size,
                readyItemsCount = ready.size,
                overdueItemsCount = overdue.size,
                totalOutstandingPaise = totalOutstanding,
                overdueItems = overdue,
                todayItems = todayDue,
                recentOrders = orders.take(5)
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardMetrics())

    private val _pendingVoiceOrder = MutableStateFlow<ParsedVoiceOrder?>(null)
    val pendingVoiceOrder: StateFlow<ParsedVoiceOrder?> = _pendingVoiceOrder.asStateFlow()

    private val _ordersFilterRequest = MutableStateFlow<String?>(null)
    val ordersFilterRequest: StateFlow<String?> = _ordersFilterRequest.asStateFlow()

    private val _legacyMigrationPreview = MutableStateFlow<LocalMigrationPreview?>(null)
    val legacyMigrationPreview: StateFlow<LocalMigrationPreview?> = _legacyMigrationPreview.asStateFlow()

    private val _localPhotoCount = MutableStateFlow(photoStorage.countLocalPhotos(ownerUid))
    val localPhotoCount: StateFlow<Int> = _localPhotoCount.asStateFlow()

    init {
        // Observe connectivity changes for honest sync badge state
        viewModelScope.launch {
            repository.networkMonitor.isOnlineFlow.collectLatest { online ->
                repository.syncStateRepository.updateNetworkOnline(online)
            }
        }

        // Bootstrap owner profile, default garment templates, and sync settings on sign-in
        viewModelScope.launch {
            repository.initializeOwnerWorkspace()
        }

        // Check whether a legacy on-device Room install has local records to offer explicit migration
        viewModelScope.launch {
            runCatching { cloudImportHelper.inspectLegacyRoomDatabase(repository.localDatabase) }
                .onSuccess { preview ->
                    _legacyMigrationPreview.value = if (preview.hasLegacyData) preview else null
                }
        }

        // Keep device-local WorkManager delivery reminders in sync with live Firestore orders
        @OptIn(kotlinx.coroutines.FlowPreview::class)
        viewModelScope.launch {
            combine(allOrders, preferences) { orders, prefs -> orders to prefs }
                .debounce(600L)
                .collectLatest { (orders, prefs) ->
                    runCatching { reminderScheduler.rescheduleFromOrderSummaries(orders, prefs) }
                }
        }
    }

    fun setPendingVoiceOrder(parsed: ParsedVoiceOrder?) {
        _pendingVoiceOrder.value = parsed
    }

    fun requestOrdersFilter(filterKey: String?) {
        _ordersFilterRequest.value = filterKey
    }

    fun refreshLocalPhotoCount() {
        _localPhotoCount.value = photoStorage.countLocalPhotos(ownerUid)
    }

    suspend fun refreshSync(): Result<Unit> = repository.verifyServerSync()

    suspend fun runLegacyRoomMigration(): Result<CloudImportOutcome> {
        val result = cloudImportHelper.migrateLegacyRoomToCloud(repository.localDatabase)
        if (result.isSuccess) {
            _legacyMigrationPreview.value = null
        }
        return result
    }

    // ---- Preferences Actions (local DataStore + cloud businessSettings) ----

    private fun pushPrefsAfterUpdate() {
        viewModelScope.launch {
            val snapshot = preferencesRepository.getSnapshot()
            repository.pushPreferencesToCloud(snapshot)
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            preferencesRepository.setLanguage(language)
            val snap = preferencesRepository.getSnapshot()
            repository.pushPreferencesToCloud(snap)
            reminderScheduler.rescheduleFromOrderSummaries(allOrders.value, snap)
        }
    }

    fun completeOnboarding(language: AppLanguage, tailorName: String, workingDaysCsv: String) {
        viewModelScope.launch {
            preferencesRepository.completeOnboarding(language, tailorName, workingDaysCsv)
            pushPrefsAfterUpdate()
        }
    }

    fun updateTailorName(name: String) {
        viewModelScope.launch {
            preferencesRepository.updateTailorName(name)
            pushPrefsAfterUpdate()
        }
    }

    fun updateThemeMode(mode: String) {
        viewModelScope.launch {
            preferencesRepository.updateThemeMode(mode)
            pushPrefsAfterUpdate()
        }
    }

    fun updateDefaultUnit(unit: MeasurementUnit) {
        viewModelScope.launch {
            preferencesRepository.updateDefaultUnit(unit)
            pushPrefsAfterUpdate()
        }
    }

    fun updateWorkingSchedule(workingDaysCsv: String, dailyCapacityMinutes: Int) {
        viewModelScope.launch {
            preferencesRepository.updateWorkingSchedule(workingDaysCsv, dailyCapacityMinutes)
            pushPrefsAfterUpdate()
        }
    }

    fun updateReminders(enabled: Boolean, dayBeforeHour: Int, dueDayHour: Int) {
        viewModelScope.launch {
            preferencesRepository.updateReminders(enabled, dayBeforeHour, dueDayHour)
            val snap = preferencesRepository.getSnapshot()
            repository.pushPreferencesToCloud(snap)
            reminderScheduler.rescheduleFromOrderSummaries(allOrders.value, snap)
        }
    }

    fun updateOldMeasurementWarningDays(days: Int) {
        viewModelScope.launch {
            preferencesRepository.updateOldMeasurementWarningDays(days)
            pushPrefsAfterUpdate()
        }
    }

    fun updateAppLockEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.updateAppLockEnabled(enabled) }
    }

    // ---- Customers & Wearers ----

    suspend fun findDuplicateCustomers(name: String, phone: String?, excludeId: String? = null) =
        repository.findPotentialDuplicateCustomers(name, phone, excludeId)

    suspend fun createCustomer(
        name: String,
        phone: String?,
        address: String?,
        notes: String?,
        selfLabel: String
    ): Pair<CustomerEntity, WearerEntity> =
        repository.createCustomerWithSelfWearer(name, phone, address, notes, selfLabel)

    fun updateCustomer(customerId: String, name: String, phone: String?, address: String?, notes: String?) {
        viewModelScope.launch {
            repository.updateCustomer(customerId, name, phone, address, notes)
        }
    }

    fun setCustomerArchived(customerId: String, archived: Boolean) {
        viewModelScope.launch { repository.setCustomerArchived(customerId, archived) }
    }

    suspend fun addWearer(customerId: String, name: String, relationship: String, notes: String?) =
        repository.addWearer(customerId, name, relationship, notes)

    // ---- Templates & Measurements ----

    fun saveGarmentType(id: String?, nameEn: String, nameMl: String, ratePaise: Long, minutes: Int) {
        viewModelScope.launch {
            repository.saveGarmentType(id, nameEn, nameMl, ratePaise, minutes)
        }
    }

    fun addTemplateField(garmentTypeId: String, labelEn: String, labelMl: String) {
        viewModelScope.launch {
            repository.addTemplateField(garmentTypeId, labelEn, labelMl)
        }
    }

    fun toggleTemplateFieldActive(field: MeasurementTemplateFieldEntity) {
        viewModelScope.launch {
            repository.updateTemplateField(field.copy(active = !field.active))
        }
    }

    suspend fun saveMeasurementRevision(
        wearerId: String,
        garmentTypeId: String,
        values: List<MeasurementFieldValueInput>,
        notes: String?
    ) = repository.saveNewMeasurementRevision(wearerId, garmentTypeId, values, notes)

    // ---- Orders, Payments, Photos, Work Logs ----

    suspend fun createOrder(
        customerId: String,
        receivedDateEpochDay: Long,
        notes: String?,
        isDraft: Boolean,
        items: List<NewOrderItemInput>,
        advancePaise: Long,
        advanceMethod: PaymentMethod
    ): OrderEntity = repository.createOrderAtomically(
        customerId = customerId,
        receivedDateEpochDay = receivedDateEpochDay,
        notes = notes,
        isDraft = isDraft,
        items = items,
        advanceAmountPaise = advancePaise,
        advanceMethod = advanceMethod
    )

    fun confirmDraftOrder(orderId: String) {
        viewModelScope.launch { repository.confirmDraftOrder(orderId) }
    }

    fun updateItemStatus(
        orderItemId: String,
        newStatus: OrderItemStatus,
        reason: String? = null,
        cancellationSettlementPaise: Long? = null
    ) {
        viewModelScope.launch {
            repository.updateOrderItemStatus(orderItemId, newStatus, reason, cancellationSettlementPaise)
        }
    }

    fun updateItemDueDate(orderItemId: String, newDueDateEpochDay: Long, trialDateEpochDay: Long? = null) {
        viewModelScope.launch {
            repository.updateOrderItemDueDate(orderItemId, newDueDateEpochDay, trialDateEpochDay)
        }
    }

    suspend fun recordPayment(
        orderId: String,
        amountPaise: Long,
        type: PaymentType,
        method: PaymentMethod,
        paidAtEpochDay: Long = DateUtils.todayEpochDay(),
        notes: String? = null,
        reversalOfId: String? = null,
        idempotencyKey: String? = null
    ): PaymentValidationResult = repository.recordPaymentTransaction(
        orderId = orderId,
        amountPaise = amountPaise,
        type = type,
        method = method,
        paidAtEpochDay = paidAtEpochDay,
        notes = notes,
        reversalOfId = reversalOfId,
        idempotencyKey = idempotencyKey
    )

    suspend fun attachPhotoFromUri(
        orderId: String,
        orderItemId: String,
        uri: Uri,
        type: DesignImageType,
        caption: String?
    ): Result<Unit> {
        val copyResult = photoStorage.copyFromUriToPrivateStorage(uri, ownerUid)
        return copyResult.map { (fileName, sizeBytes) ->
            repository.attachDesignImage(
                orderId = orderId,
                orderItemId = orderItemId,
                localFileName = fileName,
                sizeBytes = sizeBytes,
                type = type,
                caption = caption
            )
            refreshLocalPhotoCount()
        }
    }

    fun removeDesignPhoto(imageId: String) {
        viewModelScope.launch {
            val removed = repository.removeDesignImage(imageId)
            removed?.let { photoStorage.deleteRelativeFile(it.relativePrivatePath) }
            refreshLocalPhotoCount()
        }
    }

    fun addWorkLog(orderId: String, orderItemId: String, durationMinutes: Int, notes: String?) {
        viewModelScope.launch { repository.addWorkLog(orderId, orderItemId, durationMinutes, notes) }
    }

    // ---- Expenses ----

    fun saveExpense(
        id: String?,
        category: ExpenseCategory,
        amountPaise: Long,
        dateEpochDay: Long,
        notes: String?
    ) {
        viewModelScope.launch {
            repository.saveExpense(id, category, amountPaise, dateEpochDay, notes)
        }
    }

    fun deleteExpense(id: String) {
        viewModelScope.launch { repository.deleteExpense(id) }
    }

    // ---- Workload Estimation ----

    fun evaluateWorkload(
        proposedDueDateEpochDay: Long,
        proposedItemsMinutes: Int
    ): WorkloadEvaluation {
        val prefs = preferences.value
        val activeItems = allOrders.value
            .filter { !it.order.isDraft }
            .flatMap { it.items }
            .map { it.item }
        val itemsById = activeItems.associateBy { it.id }
        val garmentsById = allGarmentTypes.value.associateBy { it.id }
        return WorkloadEstimator.evaluateNewOrderDeadline(
            proposedDueDateEpochDay = proposedDueDateEpochDay,
            proposedItemsMinutes = proposedItemsMinutes,
            activeExistingItems = activeItems,
            garmentsById = garmentsById,
            workLogs = allWorkLogs.value,
            itemsById = itemsById,
            workingDays = prefs.workingDaySet(),
            dailyCapacityMinutes = prefs.dailyCapacityMinutes
        )
    }

    // ---- Cloud Backup & Non-Destructive Cloud Import ----

    suspend fun exportBackup(uri: Uri, password: String?): Result<BackupPreviewSummary> {
        val status = syncStatus.value
        val isServerConfirmed = status.badge == SyncBadgeState.SYNCED &&
            !status.hasPendingWrites && !status.isShowingCachedData
        val orders = allOrders.value.map { it.order }
        val orderItems = allOrders.value.flatMap { summary -> summary.items.map { it.item } }
        val sets = allMeasurementSets.value.map { it.set }
        val values = allMeasurementSets.value.flatMap { it.values }
        return backupManager.exportCloudSnapshotToUri(
            uri = uri,
            password = password,
            ownerUid = ownerUid,
            customers = allCustomers.value,
            wearers = allWearers.value,
            garmentTypes = allGarmentTypes.value,
            templateFields = allTemplateFields.value,
            measurementSets = sets,
            measurementValues = values,
            orders = orders,
            orderItems = orderItems,
            statusHistories = emptyList(),
            payments = allPayments.value,
            expenses = allExpenses.value,
            designImages = allDesignImages.value,
            workLogs = allWorkLogs.value,
            isServerConfirmed = isServerConfirmed
        )
    }

    suspend fun inspectBackup(uri: Uri, password: String? = null): BackupInspectResult =
        backupManager.inspectBackupUri(uri, password)

    suspend fun importBackupToCloud(
        payload: StagedBackupPayload,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): Result<CloudImportOutcome> {
        if (!repository.networkMonitor.isOnline()) {
            return Result.failure(IllegalStateException("ONLINE_REQUIRED"))
        }
        val res = backupManager.importStagedToCloud(
            payload = payload,
            ownerUid = ownerUid,
            cloudImportHelper = cloudImportHelper,
            onProgress = onProgress
        )
        refreshLocalPhotoCount()
        return res
    }

    companion object {
        fun factory(app: NoolApplication, user: FirebaseUser): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    val databaseId = app.getString(R.string.firestore_database_id)
                    val firestore = FirestoreProvider.getInstance(databaseId)
                    val syncStateRepo = SyncStateRepository(app.networkMonitor)
                    val repository = NoolRepository(
                        firestore = firestore,
                        ownerUid = user.uid,
                        localDatabase = app.database,
                        syncStateRepository = syncStateRepo,
                        networkMonitor = app.networkMonitor,
                        preferencesRepository = app.preferencesRepository,
                        reminderScheduler = app.reminderScheduler
                    )
                    NoolViewModel(
                        ownerUid = user.uid,
                        ownerDisplayName = user.displayName,
                        ownerEmail = user.email,
                        repository = repository,
                        preferencesRepository = app.preferencesRepository,
                        backupManager = app.backupManager,
                        photoStorage = app.designPhotoStorage,
                        reminderScheduler = app.reminderScheduler,
                        cloudImportHelper = CloudImportHelper(firestore, user.uid)
                    )
                }
            }
    }
}
