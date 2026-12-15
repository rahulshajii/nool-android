package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.backup.BackupInspectResult
import com.example.core.backup.BackupManager
import com.example.core.database.DefaultTemplateSeeder
import com.example.core.database.NoolDatabase
import com.example.core.designs.DesignPhotoStorage
import com.example.core.model.DateUtils
import com.example.core.model.DesignImageType
import com.example.core.model.OrderItemStatus
import com.example.core.model.PaymentMethod
import com.example.core.model.PaymentType
import com.example.core.notifications.ReminderScheduler
import com.example.data.entity.CustomerEntity
import com.example.data.entity.DesignImageEntity
import com.example.data.entity.OrderEntity
import com.example.data.entity.OrderItemEntity
import com.example.data.entity.PaymentEntity
import com.example.data.entity.WearerEntity
import com.example.data.preferences.PreferencesRepository
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NoolPersistenceAndBackupRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: NoolDatabase
    private lateinit var prefsRepo: PreferencesRepository
    private lateinit var photoStorage: DesignPhotoStorage
    private lateinit var reminderScheduler: ReminderScheduler
    private lateinit var backupManager: BackupManager

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, NoolDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefsRepo = PreferencesRepository(context)
        photoStorage = DesignPhotoStorage(context)
        reminderScheduler = ReminderScheduler(context)
        backupManager = BackupManager(context, db, prefsRepo, photoStorage, reminderScheduler)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun freshSeedHasTemplatesOnlyAndZeroFakeCustomers() = runTest {
        DefaultTemplateSeeder.ensureSeeded(db)
        val garments = db.garmentTemplateDao().getAllGarmentTypesSnapshot()
        val customers = db.customerDao().getAllCustomersSnapshot()
        assertTrue(garments.size >= 6)
        assertEquals(0, customers.size)
    }

    @Test
    fun encryptedBackupAndRestore_roundTripAndPathTraversalRejection() = runTest {
        DefaultTemplateSeeder.ensureSeeded(db)
        val now = System.currentTimeMillis()
        val today = DateUtils.todayEpochDay()

        db.customerDao().insertCustomer(
            CustomerEntity(
                id = "cust_1",
                name = "മീര",
                phone = "9847099999",
                normalizedPhone = "9847099999",
                address = null,
                notes = null,
                createdAt = now,
                updatedAt = now
            )
        )
        db.wearerDao().insertWearer(
            WearerEntity(
                id = "wearer_1",
                customerId = "cust_1",
                name = "മീര",
                relationship = "Self",
                notes = null,
                isSelf = true
            )
        )
        db.orderDao().insertOrder(
            OrderEntity(
                id = "order_1",
                orderNumber = "NOOL-2026-TEST01",
                customerId = "cust_1",
                receivedDateEpochDay = today,
                notes = "Onam blouse",
                isDraft = false,
                createdAt = now,
                updatedAt = now
            )
        )
        db.orderDao().upsertOrderItems(
            listOf(
                OrderItemEntity(
                    id = "item_1",
                    orderId = "order_1",
                    wearerId = "wearer_1",
                    garmentTypeId = "garment_blouse",
                    immutableMeasurementSetId = null,
                    quantity = 1,
                    unitRatePaise = 500_00L,
                    extrasPaise = 0L,
                    discountPaise = 0L,
                    dueDateEpochDay = today + 2,
                    trialDateEpochDay = null,
                    status = OrderItemStatus.RECEIVED.code,
                    instructions = null
                )
            )
        )
        db.paymentDao().insertPayment(
            PaymentEntity(
                id = "pay_1",
                orderId = "order_1",
                amountPaise = 200_00L,
                type = PaymentType.RECEIPT.code,
                method = PaymentMethod.CASH.code,
                paidAtEpochDay = today,
                paidAtTimestamp = now,
                notes = "Advance"
            )
        )

        val imgFile = File(photoStorage.imagesRootDir(), "test_cloth.jpg")
        imgFile.writeBytes(byteArrayOf(1, 2, 3, 4, 5))
        db.designImageDao().insertImage(
            DesignImageEntity(
                id = "img_1",
                orderItemId = "item_1",
                relativePrivatePath = "design_images/test_cloth.jpg",
                caption = "Silk",
                type = DesignImageType.CLOTH.code,
                createdAt = now
            )
        )

        val encryptedBytes = ByteArrayOutputStream().use { out ->
            val summary = backupManager.exportToStream(out, password = "noolSecret123")
            assertTrue(summary.encrypted)
            assertEquals(1, summary.customerCount)
            assertEquals(1, summary.imageCount)
            out.toByteArray()
        }

        assertTrue(backupManager.inspectBackupBytes(encryptedBytes, null) is BackupInspectResult.NeedsPassword)
        val wrongPwd = backupManager.inspectBackupBytes(encryptedBytes, "wrongPass")
        assertTrue(wrongPwd is BackupInspectResult.Error && wrongPwd.code == "WRONG_PASSWORD")

        val ready = backupManager.inspectBackupBytes(encryptedBytes, "noolSecret123")
        assertTrue(ready is BackupInspectResult.Ready)
        val staged = (ready as BackupInspectResult.Ready).staged

        db.designImageDao().deleteAll()
        db.orderDao().deleteAllStatusHistory()
        db.paymentDao().deleteAll()
        db.orderDao().deleteAllOrderItems()
        db.orderDao().deleteAllOrders()
        db.wearerDao().deleteAll()
        db.customerDao().deleteAll()
        imgFile.delete()

        val restoreResult = backupManager.applyStagedRestore(staged)
        assertTrue(restoreResult.isSuccess)
        assertEquals(1, db.customerDao().getAllCustomersSnapshot().size)
        assertEquals("NOOL-2026-TEST01", db.orderDao().getAllOrdersSnapshot().single().orderNumber)
        assertTrue(imgFile.exists())

        val evilZip = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry("../../evil.txt"))
                zos.write("pwn".toByteArray())
                zos.closeEntry()
            }
            baos.toByteArray()
        }
        val evilResult = backupManager.inspectBackupBytes(evilZip, null)
        assertTrue(evilResult is BackupInspectResult.Error)
        assertEquals(1, db.customerDao().getAllCustomersSnapshot().size)
    }
}
