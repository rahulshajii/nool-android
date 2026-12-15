package com.example.core.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.NoolApplication
import com.example.R
import com.example.core.database.NoolDatabase
import com.example.core.localization.localizedResources
import com.example.core.model.OrderItemStatus
import com.example.core.model.ReminderKind
import com.example.data.entity.ReminderEntity
import com.example.data.preferences.UserPreferences
import com.example.data.repository.OrderSummaryModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.TimeUnit

class ReminderScheduler(private val context: Context) {

    fun ensureNotificationChannel(prefs: UserPreferences) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val res = context.localizedResources(prefs.language)
        val channel = NotificationChannel(
            CHANNEL_ID,
            res.getString(R.string.reminder_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = res.getString(R.string.reminder_channel_desc)
        }
        manager.createNotificationChannel(channel)
    }

    /**
     * Schedules device-local delivery reminders derived from synced Cloud Firestore order summaries.
     * Stores lightweight schedule metadata in app-private SharedPreferences so ReminderBootReceiver
     * can rebuild reminders after reboot or timezone change even while offline.
     */
    suspend fun rescheduleFromOrderSummaries(
        summaries: List<OrderSummaryModel>,
        prefs: UserPreferences
    ) {
        ensureNotificationChannel(prefs)
        val workManager = runCatching { WorkManager.getInstance(context) }.getOrNull()
        workManager?.cancelAllWorkByTag(WORK_TAG)

        if (!prefs.remindersEnabled) {
            saveBootSnapshot(emptyList())
            return
        }

        val nowMillis = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val bootRecords = mutableListOf<ScheduledReminderRecord>()

        for (summary in summaries) {
            if (summary.order.isDraft || summary.order.archivedAt != null) continue
            val customerName = summary.customer?.name.orEmpty()
            for (detail in summary.items) {
                if (!detail.statusEnum.isActive()) continue
                val item = detail.item
                val dueDate = LocalDate.ofEpochDay(item.dueDateEpochDay)
                val garmentEn = detail.garmentType?.nameEn.orEmpty()
                val garmentMl = detail.garmentType?.nameMl.orEmpty()

                val dayBeforeMillis = dueDate.minusDays(1)
                    .atTime(LocalTime.of(prefs.reminderDayBeforeHour.coerceIn(0, 23), 0))
                    .atZone(zone)
                    .toInstant()
                    .toEpochMilli()

                if (dayBeforeMillis > nowMillis) {
                    val rec = ScheduledReminderRecord(
                        uniqueKey = "nool_rem_${item.id}_${ReminderKind.DAY_BEFORE.code}",
                        orderId = summary.order.id,
                        itemId = item.id,
                        kind = ReminderKind.DAY_BEFORE.code,
                        orderNumber = summary.order.orderNumber,
                        customerName = customerName,
                        garmentEn = garmentEn,
                        garmentMl = garmentMl,
                        quantity = item.quantity,
                        triggerAtMillis = dayBeforeMillis
                    )
                    bootRecords += rec
                    enqueueWork(workManager, rec, dayBeforeMillis - nowMillis)
                }

                val dueDayMillis = dueDate
                    .atTime(LocalTime.of(prefs.reminderDueDayHour.coerceIn(0, 23), 0))
                    .atZone(zone)
                    .toInstant()
                    .toEpochMilli()

                if (dueDayMillis > nowMillis) {
                    val rec = ScheduledReminderRecord(
                        uniqueKey = "nool_rem_${item.id}_${ReminderKind.DUE_DAY.code}",
                        orderId = summary.order.id,
                        itemId = item.id,
                        kind = ReminderKind.DUE_DAY.code,
                        orderNumber = summary.order.orderNumber,
                        customerName = customerName,
                        garmentEn = garmentEn,
                        garmentMl = garmentMl,
                        quantity = item.quantity,
                        triggerAtMillis = dueDayMillis
                    )
                    bootRecords += rec
                    enqueueWork(workManager, rec, dueDayMillis - nowMillis)
                }
            }
        }

        saveBootSnapshot(bootRecords)
    }

    fun rescheduleFromBootCache(prefs: UserPreferences) {
        ensureNotificationChannel(prefs)
        val workManager = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
        workManager.cancelAllWorkByTag(WORK_TAG)
        if (!prefs.remindersEnabled) return

        val nowMillis = System.currentTimeMillis()
        val cached = loadBootSnapshot()
        for (rec in cached) {
            if (rec.triggerAtMillis > nowMillis) {
                enqueueWork(workManager, rec, rec.triggerAtMillis - nowMillis)
            }
        }
    }

    fun cancelAllDeviceReminders() {
        runCatching { WorkManager.getInstance(context).cancelAllWorkByTag(WORK_TAG) }
        saveBootSnapshot(emptyList())
    }

    /**
     * Legacy Room-backed rescheduler retained for local unit/backup compatibility.
     */
    suspend fun rescheduleAllActiveReminders(
        database: NoolDatabase,
        prefs: UserPreferences
    ) {
        ensureNotificationChannel(prefs)
        val workManager = runCatching { WorkManager.getInstance(context) }.getOrNull()
        workManager?.cancelAllWorkByTag(WORK_TAG)
        database.reminderDao().deleteAll()

        if (!prefs.remindersEnabled) return

        val orders = database.orderDao().getAllOrdersSnapshot()
            .filter { !it.isDraft && it.archivedAt == null }
            .associateBy { it.id }
        val customers = database.customerDao().getAllCustomersSnapshot().associateBy { it.id }
        val garments = database.garmentTemplateDao().getAllGarmentTypesSnapshot().associateBy { it.id }
        val items = database.orderDao().getAllOrderItemsSnapshot()
        val nowMillis = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()

        val remindersToStore = mutableListOf<ReminderEntity>()

        for (item in items) {
            val order = orders[item.orderId] ?: continue
            val status = OrderItemStatus.fromCode(item.status)
            if (!status.isActive()) continue

            val dueDate = LocalDate.ofEpochDay(item.dueDateEpochDay)
            val customerName = customers[order.customerId]?.name.orEmpty()
            val garment = garments[item.garmentTypeId]

            val dayBeforeMillis = dueDate.minusDays(1)
                .atTime(LocalTime.of(prefs.reminderDayBeforeHour.coerceIn(0, 23), 0))
                .atZone(zone)
                .toInstant()
                .toEpochMilli()

            if (dayBeforeMillis > nowMillis) {
                val key = "nool_rem_${item.id}_${ReminderKind.DAY_BEFORE.code}"
                remindersToStore += ReminderEntity(
                    id = UUID.randomUUID().toString(),
                    orderItemId = item.id,
                    kind = ReminderKind.DAY_BEFORE.code,
                    scheduledAtMillis = dayBeforeMillis,
                    enabled = true,
                    schedulingKey = key
                )
                enqueueWork(
                    workManager,
                    ScheduledReminderRecord(
                        uniqueKey = key,
                        orderId = order.id,
                        itemId = item.id,
                        kind = ReminderKind.DAY_BEFORE.code,
                        orderNumber = order.orderNumber,
                        customerName = customerName,
                        garmentEn = garment?.nameEn.orEmpty(),
                        garmentMl = garment?.nameMl.orEmpty(),
                        quantity = item.quantity,
                        triggerAtMillis = dayBeforeMillis
                    ),
                    dayBeforeMillis - nowMillis
                )
            }

            val dueDayMillis = dueDate
                .atTime(LocalTime.of(prefs.reminderDueDayHour.coerceIn(0, 23), 0))
                .atZone(zone)
                .toInstant()
                .toEpochMilli()

            if (dueDayMillis > nowMillis) {
                val key = "nool_rem_${item.id}_${ReminderKind.DUE_DAY.code}"
                remindersToStore += ReminderEntity(
                    id = UUID.randomUUID().toString(),
                    orderItemId = item.id,
                    kind = ReminderKind.DUE_DAY.code,
                    scheduledAtMillis = dueDayMillis,
                    enabled = true,
                    schedulingKey = key
                )
                enqueueWork(
                    workManager,
                    ScheduledReminderRecord(
                        uniqueKey = key,
                        orderId = order.id,
                        itemId = item.id,
                        kind = ReminderKind.DUE_DAY.code,
                        orderNumber = order.orderNumber,
                        customerName = customerName,
                        garmentEn = garment?.nameEn.orEmpty(),
                        garmentMl = garment?.nameMl.orEmpty(),
                        quantity = item.quantity,
                        triggerAtMillis = dueDayMillis
                    ),
                    dueDayMillis - nowMillis
                )
            }
        }

        if (remindersToStore.isNotEmpty()) {
            database.reminderDao().insertReminders(remindersToStore)
        }
    }

    private fun enqueueWork(
        workManager: WorkManager?,
        record: ScheduledReminderRecord,
        delayMillis: Long
    ) {
        if (workManager == null || delayMillis <= 0L) return
        val input = Data.Builder()
            .putString(KEY_ORDER_ID, record.orderId)
            .putString(KEY_ITEM_ID, record.itemId)
            .putString(KEY_KIND, record.kind)
            .putString(KEY_ORDER_NUMBER, record.orderNumber)
            .putString(KEY_CUSTOMER_NAME, record.customerName)
            .putString(KEY_GARMENT_EN, record.garmentEn)
            .putString(KEY_GARMENT_ML, record.garmentMl)
            .putInt(KEY_QUANTITY, record.quantity)
            .build()
        val request = OneTimeWorkRequestBuilder<DeliveryReminderWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setInputData(input)
            .addTag(WORK_TAG)
            .build()
        workManager.enqueueUniqueWork(record.uniqueKey, ExistingWorkPolicy.REPLACE, request)
    }

    private fun saveBootSnapshot(records: List<ScheduledReminderRecord>) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val arr = JSONArray()
        records.forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("k", r.uniqueKey)
                    put("o", r.orderId)
                    put("i", r.itemId)
                    put("t", r.kind)
                    put("n", r.orderNumber)
                    put("c", r.customerName)
                    put("ge", r.garmentEn)
                    put("gm", r.garmentMl)
                    put("q", r.quantity)
                    put("at", r.triggerAtMillis)
                }
            )
        }
        prefs.edit().putString(PREFS_KEY_RECORDS, arr.toString()).apply()
    }

    private fun loadBootSnapshot(): List<ScheduledReminderRecord> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(PREFS_KEY_RECORDS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { idx ->
                val obj = arr.getJSONObject(idx)
                ScheduledReminderRecord(
                    uniqueKey = obj.getString("k"),
                    orderId = obj.getString("o"),
                    itemId = obj.getString("i"),
                    kind = obj.getString("t"),
                    orderNumber = obj.optString("n", ""),
                    customerName = obj.optString("c", ""),
                    garmentEn = obj.optString("ge", ""),
                    garmentMl = obj.optString("gm", ""),
                    quantity = obj.optInt("q", 1),
                    triggerAtMillis = obj.getLong("at")
                )
            }
        }.getOrDefault(emptyList())
    }

    private data class ScheduledReminderRecord(
        val uniqueKey: String,
        val orderId: String,
        val itemId: String,
        val kind: String,
        val orderNumber: String,
        val customerName: String,
        val garmentEn: String,
        val garmentMl: String,
        val quantity: Int,
        val triggerAtMillis: Long
    )

    companion object {
        const val CHANNEL_ID = "nool_delivery_reminders"
        const val WORK_TAG = "nool_delivery_reminder"
        const val KEY_ORDER_ID = "order_id"
        const val KEY_ITEM_ID = "item_id"
        const val KEY_KIND = "kind"
        const val KEY_ORDER_NUMBER = "order_number"
        const val KEY_CUSTOMER_NAME = "customer_name"
        const val KEY_GARMENT_EN = "garment_en"
        const val KEY_GARMENT_ML = "garment_ml"
        const val KEY_QUANTITY = "quantity"
        const val EXTRA_OPEN_ORDER_ID = "extra_open_order_id"
        private const val PREFS_NAME = "nool_reminder_boot_cache"
        private const val PREFS_KEY_RECORDS = "records_json"
    }
}

class DeliveryReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? NoolApplication ?: return Result.success()
        val orderId = inputData.getString(ReminderScheduler.KEY_ORDER_ID) ?: return Result.success()
        val itemId = inputData.getString(ReminderScheduler.KEY_ITEM_ID) ?: return Result.success()
        val kind = ReminderKind.fromCode(inputData.getString(ReminderScheduler.KEY_KIND))

        val prefs = app.preferencesRepository.getSnapshot()
        if (!prefs.remindersEnabled) return Result.success()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return Result.success()
        }

        val isMl = prefs.language.code == "ml"
        val res = applicationContext.localizedResources(prefs.language)

        val orderNumberInput = inputData.getString(ReminderScheduler.KEY_ORDER_NUMBER)
        val customerName: String
        val garmentLabel: String
        val quantity: Int
        val orderNumber: String

        if (!orderNumberInput.isNullOrBlank()) {
            orderNumber = orderNumberInput
            customerName = inputData.getString(ReminderScheduler.KEY_CUSTOMER_NAME).orEmpty()
            garmentLabel = if (isMl) {
                inputData.getString(ReminderScheduler.KEY_GARMENT_ML).orEmpty()
                    .ifBlank { inputData.getString(ReminderScheduler.KEY_GARMENT_EN).orEmpty() }
            } else {
                inputData.getString(ReminderScheduler.KEY_GARMENT_EN).orEmpty()
            }
            quantity = inputData.getInt(ReminderScheduler.KEY_QUANTITY, 1)
        } else {
            val db = app.database
            val order = db.orderDao().getOrderById(orderId) ?: return Result.success()
            val item = db.orderDao().getItemById(itemId) ?: return Result.success()
            if (order.isDraft || !OrderItemStatus.fromCode(item.status).isActive()) {
                return Result.success()
            }
            val customer = db.customerDao().getCustomerById(order.customerId)
            val garment = db.garmentTemplateDao().getGarmentTypeById(item.garmentTypeId)
            orderNumber = order.orderNumber
            customerName = customer?.name.orEmpty()
            garmentLabel = if (isMl) garment?.nameMl.orEmpty() else garment?.nameEn.orEmpty()
            quantity = item.quantity
        }

        val titleRes = if (kind == ReminderKind.DAY_BEFORE) {
            R.string.reminder_day_before_title
        } else {
            R.string.reminder_due_day_title
        }
        val title = res.getString(titleRes, customerName)
        val body = res.getString(
            R.string.reminder_notification_body,
            garmentLabel,
            quantity,
            customerName,
            orderNumber
        )

        val tapIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(ReminderScheduler.EXTRA_OPEN_ORDER_ID, orderId)
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            itemId.hashCode(),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        app.reminderScheduler.ensureNotificationChannel(prefs)
        val notification = NotificationCompat.Builder(applicationContext, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(applicationContext).notify(
            (itemId + kind.code).hashCode(),
            notification
        )
        return Result.success()
    }
}

class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_TIMEZONE_CHANGED ||
            action == Intent.ACTION_TIME_CHANGED
        ) {
            val app = context.applicationContext as? NoolApplication ?: return
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val prefs = app.preferencesRepository.getSnapshot()
                    app.reminderScheduler.rescheduleFromBootCache(prefs)
                } finally {
                    pending.finish()
                }
            }
        }
    }
}
