package com.example.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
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
import com.example.data.entity.ReminderEntity
import com.example.data.entity.WearerEntity
import com.example.data.entity.WorkLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomerDao {
    @Query("SELECT * FROM customers WHERE archivedAt IS NULL ORDER BY name COLLATE NOCASE ASC")
    fun observeActiveCustomers(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers ORDER BY CASE WHEN archivedAt IS NULL THEN 0 ELSE 1 END, name COLLATE NOCASE ASC")
    fun observeAllCustomers(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers WHERE id = :id LIMIT 1")
    fun observeCustomerById(id: String): Flow<CustomerEntity?>

    @Query("SELECT * FROM customers WHERE id = :id LIMIT 1")
    suspend fun getCustomerById(id: String): CustomerEntity?

    @Query("SELECT * FROM customers")
    suspend fun getAllCustomersSnapshot(): List<CustomerEntity>

    @Query(
        """
        SELECT * FROM customers 
        WHERE archivedAt IS NULL 
        AND (:excludeId IS NULL OR id != :excludeId)
        AND (LOWER(TRIM(name)) = LOWER(TRIM(:name)) 
             OR (:normalizedPhone != '' AND normalizedPhone = :normalizedPhone))
        """
    )
    suspend fun findPotentialDuplicates(
        name: String,
        normalizedPhone: String,
        excludeId: String? = null
    ): List<CustomerEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCustomer(customer: CustomerEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomers(customers: List<CustomerEntity>)

    @Update
    suspend fun updateCustomer(customer: CustomerEntity)

    @Query("UPDATE customers SET archivedAt = :archivedAt, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setArchived(id: String, archivedAt: Long?, updatedAt: Long)

    @Query("DELETE FROM customers")
    suspend fun deleteAll()
}

@Dao
interface WearerDao {
    @Query("SELECT * FROM wearers WHERE customerId = :customerId AND archivedAt IS NULL ORDER BY isSelf DESC, name COLLATE NOCASE ASC")
    fun observeWearersForCustomer(customerId: String): Flow<List<WearerEntity>>

    @Query("SELECT * FROM wearers WHERE archivedAt IS NULL ORDER BY name COLLATE NOCASE ASC")
    fun observeAllActiveWearers(): Flow<List<WearerEntity>>

    @Query("SELECT * FROM wearers")
    suspend fun getAllWearersSnapshot(): List<WearerEntity>

    @Query("SELECT * FROM wearers WHERE customerId = :customerId AND archivedAt IS NULL ORDER BY isSelf DESC, name COLLATE NOCASE ASC")
    suspend fun getWearersForCustomer(customerId: String): List<WearerEntity>

    @Query("SELECT * FROM wearers WHERE id = :id LIMIT 1")
    suspend fun getWearerById(id: String): WearerEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertWearer(wearer: WearerEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWearers(wearers: List<WearerEntity>)

    @Update
    suspend fun updateWearer(wearer: WearerEntity)

    @Query("UPDATE wearers SET archivedAt = :archivedAt WHERE id = :id")
    suspend fun setArchived(id: String, archivedAt: Long?)

    @Query("DELETE FROM wearers")
    suspend fun deleteAll()
}

@Dao
interface GarmentTemplateDao {
    @Query("SELECT * FROM garment_types WHERE archivedAt IS NULL ORDER BY sortOrder ASC, nameEn ASC")
    fun observeActiveGarmentTypes(): Flow<List<GarmentTypeEntity>>

    @Query("SELECT * FROM garment_types ORDER BY sortOrder ASC, nameEn ASC")
    fun observeAllGarmentTypes(): Flow<List<GarmentTypeEntity>>

    @Query("SELECT * FROM garment_types")
    suspend fun getAllGarmentTypesSnapshot(): List<GarmentTypeEntity>

    @Query("SELECT * FROM garment_types WHERE id = :id LIMIT 1")
    suspend fun getGarmentTypeById(id: String): GarmentTypeEntity?

    @Query("SELECT COUNT(*) FROM garment_types")
    suspend fun countGarmentTypes(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGarmentType(type: GarmentTypeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGarmentTypes(types: List<GarmentTypeEntity>)

    @Update
    suspend fun updateGarmentType(type: GarmentTypeEntity)

    @Query("SELECT * FROM measurement_template_fields WHERE garmentTypeId = :garmentTypeId AND active = 1 ORDER BY sortOrder ASC")
    fun observeActiveFieldsForGarment(garmentTypeId: String): Flow<List<MeasurementTemplateFieldEntity>>

    @Query("SELECT * FROM measurement_template_fields WHERE garmentTypeId = :garmentTypeId ORDER BY sortOrder ASC")
    fun observeAllFieldsForGarment(garmentTypeId: String): Flow<List<MeasurementTemplateFieldEntity>>

    @Query("SELECT * FROM measurement_template_fields ORDER BY garmentTypeId, sortOrder ASC")
    fun observeAllFields(): Flow<List<MeasurementTemplateFieldEntity>>

    @Query("SELECT * FROM measurement_template_fields")
    suspend fun getAllFieldsSnapshot(): List<MeasurementTemplateFieldEntity>

    @Query("SELECT * FROM measurement_template_fields WHERE garmentTypeId = :garmentTypeId AND active = 1 ORDER BY sortOrder ASC")
    suspend fun getActiveFieldsForGarment(garmentTypeId: String): List<MeasurementTemplateFieldEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertField(field: MeasurementTemplateFieldEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFields(fields: List<MeasurementTemplateFieldEntity>)

    @Update
    suspend fun updateField(field: MeasurementTemplateFieldEntity)

    @Query("DELETE FROM measurement_template_fields")
    suspend fun deleteAllFields()

    @Query("DELETE FROM garment_types")
    suspend fun deleteAllGarmentTypes()
}

@Dao
interface MeasurementDao {
    @Query("SELECT * FROM measurement_sets WHERE wearerId = :wearerId ORDER BY measuredAt DESC, version DESC")
    fun observeSetsForWearer(wearerId: String): Flow<List<MeasurementSetEntity>>

    @Query("SELECT * FROM measurement_sets ORDER BY measuredAt DESC, version DESC")
    fun observeAllSets(): Flow<List<MeasurementSetEntity>>

    @Query("SELECT * FROM measurement_values")
    fun observeAllValues(): Flow<List<MeasurementValueEntity>>

    @Query("SELECT * FROM measurement_sets WHERE wearerId = :wearerId AND garmentTypeId = :garmentTypeId ORDER BY version DESC")
    fun observeSetsForWearerAndGarment(wearerId: String, garmentTypeId: String): Flow<List<MeasurementSetEntity>>

    @Query("SELECT * FROM measurement_sets WHERE wearerId = :wearerId AND garmentTypeId = :garmentTypeId ORDER BY version DESC LIMIT 1")
    suspend fun getLatestSet(wearerId: String, garmentTypeId: String): MeasurementSetEntity?

    @Query("SELECT MAX(version) FROM measurement_sets WHERE wearerId = :wearerId AND garmentTypeId = :garmentTypeId")
    suspend fun getMaxVersion(wearerId: String, garmentTypeId: String): Int?

    @Query("SELECT * FROM measurement_sets WHERE id = :setId LIMIT 1")
    suspend fun getSetById(setId: String): MeasurementSetEntity?

    @Query("SELECT * FROM measurement_values WHERE measurementSetId = :setId")
    fun observeValuesForSet(setId: String): Flow<List<MeasurementValueEntity>>

    @Query("SELECT * FROM measurement_values WHERE measurementSetId = :setId")
    suspend fun getValuesForSet(setId: String): List<MeasurementValueEntity>

    @Query("SELECT * FROM measurement_sets")
    suspend fun getAllSetsSnapshot(): List<MeasurementSetEntity>

    @Query("SELECT * FROM measurement_values")
    suspend fun getAllValuesSnapshot(): List<MeasurementValueEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSet(set: MeasurementSetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSets(sets: List<MeasurementSetEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertValues(values: List<MeasurementValueEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertValues(values: List<MeasurementValueEntity>)

    @Query("DELETE FROM measurement_values")
    suspend fun deleteAllValues()

    @Query("DELETE FROM measurement_sets")
    suspend fun deleteAllSets()
}

@Dao
interface OrderDao {
    @Query("SELECT * FROM orders WHERE archivedAt IS NULL ORDER BY createdAt DESC")
    fun observeAllOrders(): Flow<List<OrderEntity>>

    @Query("SELECT * FROM orders WHERE customerId = :customerId AND archivedAt IS NULL ORDER BY createdAt DESC")
    fun observeOrdersForCustomer(customerId: String): Flow<List<OrderEntity>>

    @Query("SELECT * FROM orders WHERE id = :orderId LIMIT 1")
    fun observeOrderById(orderId: String): Flow<OrderEntity?>

    @Query("SELECT * FROM orders WHERE id = :orderId LIMIT 1")
    suspend fun getOrderById(orderId: String): OrderEntity?

    @Query("SELECT * FROM orders WHERE orderNumber = :orderNumber LIMIT 1")
    suspend fun getOrderByNumber(orderNumber: String): OrderEntity?

    @Query("SELECT orderNumber FROM orders WHERE orderNumber LIKE :prefixPattern")
    suspend fun getOrderNumbersMatching(prefixPattern: String): List<String>

    @Query("SELECT * FROM orders")
    suspend fun getAllOrdersSnapshot(): List<OrderEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertOrder(order: OrderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrders(orders: List<OrderEntity>)

    @Update
    suspend fun updateOrder(order: OrderEntity)

    @Query("SELECT * FROM order_items")
    fun observeAllOrderItems(): Flow<List<OrderItemEntity>>

    @Query("SELECT * FROM order_items WHERE orderId = :orderId")
    fun observeItemsForOrder(orderId: String): Flow<List<OrderItemEntity>>

    @Query("SELECT * FROM order_items WHERE orderId = :orderId")
    suspend fun getItemsForOrder(orderId: String): List<OrderItemEntity>

    @Query("SELECT * FROM order_items WHERE id = :itemId LIMIT 1")
    suspend fun getItemById(itemId: String): OrderItemEntity?

    @Query("SELECT * FROM order_items")
    suspend fun getAllOrderItemsSnapshot(): List<OrderItemEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertOrderItems(items: List<OrderItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOrderItems(items: List<OrderItemEntity>)

    @Update
    suspend fun updateOrderItem(item: OrderItemEntity)

    @Query("SELECT * FROM order_status_history WHERE orderItemId IN (SELECT id FROM order_items WHERE orderId = :orderId) ORDER BY changedAt DESC")
    fun observeStatusHistoryForOrder(orderId: String): Flow<List<OrderStatusHistoryEntity>>

    @Query("SELECT * FROM order_status_history")
    suspend fun getAllStatusHistorySnapshot(): List<OrderStatusHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertStatusHistory(history: OrderStatusHistoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStatusHistories(histories: List<OrderStatusHistoryEntity>)

    @Query("DELETE FROM order_status_history")
    suspend fun deleteAllStatusHistory()

    @Query("DELETE FROM order_items")
    suspend fun deleteAllOrderItems()

    @Query("DELETE FROM orders")
    suspend fun deleteAllOrders()
}

@Dao
interface PaymentDao {
    @Query("SELECT * FROM payments ORDER BY paidAtTimestamp DESC")
    fun observeAllPayments(): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payments WHERE orderId = :orderId ORDER BY paidAtTimestamp DESC")
    fun observePaymentsForOrder(orderId: String): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payments WHERE orderId = :orderId ORDER BY paidAtTimestamp ASC")
    suspend fun getPaymentsForOrder(orderId: String): List<PaymentEntity>

    @Query("SELECT * FROM payments WHERE idempotencyKey = :key LIMIT 1")
    suspend fun getByIdempotencyKey(key: String): PaymentEntity?

    @Query("SELECT * FROM payments")
    suspend fun getAllPaymentsSnapshot(): List<PaymentEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPayment(payment: PaymentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayments(payments: List<PaymentEntity>)

    @Query("DELETE FROM payments")
    suspend fun deleteAll()
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses ORDER BY expenseDateEpochDay DESC, createdAt DESC")
    fun observeAllExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE id = :id LIMIT 1")
    suspend fun getExpenseById(id: String): ExpenseEntity?

    @Query("SELECT * FROM expenses")
    suspend fun getAllExpensesSnapshot(): List<ExpenseEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertExpense(expense: ExpenseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpenses(expenses: List<ExpenseEntity>)

    @Update
    suspend fun updateExpense(expense: ExpenseEntity)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteExpense(id: String)

    @Query("DELETE FROM expenses")
    suspend fun deleteAll()
}

@Dao
interface DesignImageDao {
    @Query("SELECT * FROM design_images WHERE orderItemId IN (SELECT id FROM order_items WHERE orderId = :orderId) ORDER BY createdAt DESC")
    fun observeImagesForOrder(orderId: String): Flow<List<DesignImageEntity>>

    @Query("SELECT * FROM design_images WHERE orderItemId = :orderItemId ORDER BY createdAt DESC")
    fun observeImagesForItem(orderItemId: String): Flow<List<DesignImageEntity>>

    @Query("SELECT * FROM design_images")
    suspend fun getAllImagesSnapshot(): List<DesignImageEntity>

    @Query("SELECT * FROM design_images WHERE id = :id LIMIT 1")
    suspend fun getImageById(id: String): DesignImageEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertImage(image: DesignImageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertImages(images: List<DesignImageEntity>)

    @Update
    suspend fun updateImage(image: DesignImageEntity)

    @Query("DELETE FROM design_images WHERE id = :id")
    suspend fun deleteImageById(id: String)

    @Query("DELETE FROM design_images")
    suspend fun deleteAll()
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders WHERE enabled = 1")
    suspend fun getEnabledReminders(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE orderItemId = :orderItemId")
    suspend fun getRemindersForItem(orderItemId: String): List<ReminderEntity>

    @Query("SELECT * FROM reminders")
    suspend fun getAllRemindersSnapshot(): List<ReminderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReminder(reminder: ReminderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReminders(reminders: List<ReminderEntity>)

    @Query("DELETE FROM reminders WHERE orderItemId = :orderItemId")
    suspend fun deleteRemindersForItem(orderItemId: String)

    @Query("DELETE FROM reminders")
    suspend fun deleteAll()
}

@Dao
interface WorkLogDao {
    @Query("SELECT * FROM work_logs ORDER BY loggedAt DESC")
    fun observeAllWorkLogs(): Flow<List<WorkLogEntity>>

    @Query("SELECT * FROM work_logs WHERE orderItemId = :orderItemId ORDER BY loggedAt DESC")
    fun observeWorkLogsForItem(orderItemId: String): Flow<List<WorkLogEntity>>

    @Query("SELECT * FROM work_logs")
    suspend fun getAllWorkLogsSnapshot(): List<WorkLogEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertWorkLog(workLog: WorkLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkLogs(workLogs: List<WorkLogEntity>)

    @Query("DELETE FROM work_logs")
    suspend fun deleteAll()
}
