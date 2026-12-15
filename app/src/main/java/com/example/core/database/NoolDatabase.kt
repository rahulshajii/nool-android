package com.example.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.dao.CustomerDao
import com.example.data.dao.DesignImageDao
import com.example.data.dao.ExpenseDao
import com.example.data.dao.GarmentTemplateDao
import com.example.data.dao.MeasurementDao
import com.example.data.dao.OrderDao
import com.example.data.dao.PaymentDao
import com.example.data.dao.ReminderDao
import com.example.data.dao.WearerDao
import com.example.data.dao.WorkLogDao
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

@Database(
    entities = [
        CustomerEntity::class,
        WearerEntity::class,
        GarmentTypeEntity::class,
        MeasurementTemplateFieldEntity::class,
        MeasurementSetEntity::class,
        MeasurementValueEntity::class,
        OrderEntity::class,
        OrderItemEntity::class,
        OrderStatusHistoryEntity::class,
        PaymentEntity::class,
        ExpenseEntity::class,
        DesignImageEntity::class,
        ReminderEntity::class,
        WorkLogEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class NoolDatabase : RoomDatabase() {
    abstract fun customerDao(): CustomerDao
    abstract fun wearerDao(): WearerDao
    abstract fun garmentTemplateDao(): GarmentTemplateDao
    abstract fun measurementDao(): MeasurementDao
    abstract fun orderDao(): OrderDao
    abstract fun paymentDao(): PaymentDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun designImageDao(): DesignImageDao
    abstract fun reminderDao(): ReminderDao
    abstract fun workLogDao(): WorkLogDao

    companion object {
        const val DB_NAME = "nool_tailoring.db"

        fun build(context: Context): NoolDatabase {
            // Never use fallbackToDestructiveMigration() — preserve real customer data across upgrades.
            return Room.databaseBuilder(
                context.applicationContext,
                NoolDatabase::class.java,
                DB_NAME
            ).build()
        }
    }
}

/**
 * Seeds ONLY default garment types and measurement template fields on first launch.
 * Never inserts fake customers, orders, or payments into the real database.
 */
object DefaultTemplateSeeder {
    suspend fun ensureSeeded(database: NoolDatabase) {
        val dao = database.garmentTemplateDao()
        if (dao.countGarmentTypes() > 0) return

        val garments = listOf(
            GarmentTypeEntity(
                id = "garment_blouse",
                code = "BLOUSE",
                nameEn = "Blouse",
                nameMl = "ബ്ലൗസ്",
                defaultRatePaise = 450_00L,
                estimatedMinutes = 90,
                sortOrder = 1,
                isSystem = true
            ),
            GarmentTypeEntity(
                id = "garment_churidar",
                code = "CHURIDAR",
                nameEn = "Churidar",
                nameMl = "ചുരിദാർ",
                defaultRatePaise = 650_00L,
                estimatedMinutes = 120,
                sortOrder = 2,
                isSystem = true
            ),
            GarmentTypeEntity(
                id = "garment_kurti",
                code = "KURTI",
                nameEn = "Kurti",
                nameMl = "കുർത്തി",
                defaultRatePaise = 400_00L,
                estimatedMinutes = 90,
                sortOrder = 3,
                isSystem = true
            ),
            GarmentTypeEntity(
                id = "garment_petticoat",
                code = "PETTICOAT",
                nameEn = "Petticoat",
                nameMl = "അടിപ്പാവാട",
                defaultRatePaise = 200_00L,
                estimatedMinutes = 45,
                sortOrder = 4,
                isSystem = true
            ),
            GarmentTypeEntity(
                id = "garment_alteration",
                code = "ALTERATION",
                nameEn = "Alterations",
                nameMl = "അൾട്ടറേഷൻ",
                defaultRatePaise = 100_00L,
                estimatedMinutes = 30,
                sortOrder = 5,
                isSystem = true
            ),
            GarmentTypeEntity(
                id = "garment_other",
                code = "OTHER",
                nameEn = "Other",
                nameMl = "മറ്റുള്ളവ",
                defaultRatePaise = 300_00L,
                estimatedMinutes = 60,
                sortOrder = 6,
                isSystem = true
            )
        )

        val fields = buildList {
            fun addFields(garmentId: String, items: List<Triple<String, String, String>>) {
                items.forEachIndexed { idx, (code, en, ml) ->
                    add(
                        MeasurementTemplateFieldEntity(
                            id = "${garmentId}_$code",
                            garmentTypeId = garmentId,
                            labelEn = en,
                            labelMl = ml,
                            unitKind = "LENGTH",
                            sortOrder = idx + 1,
                            active = true
                        )
                    )
                }
            }

            addFields(
                "garment_blouse",
                listOf(
                    Triple("bust", "Bust / Chest", "ചെസ്റ്റ് / ബസ്റ്റ്"),
                    Triple("waist", "Waist", "അരക്കെട്ട്"),
                    Triple("shoulder", "Shoulder", "ഷോൾഡർ"),
                    Triple("armhole", "Armhole", "കൈക്കുഴി"),
                    Triple("sleeve_length", "Sleeve length", "കൈ നീളം"),
                    Triple("sleeve_round", "Sleeve round", "കൈ വണ്ണം"),
                    Triple("front_neck", "Front neck depth", "മുൻ കഴുത്ത് ഇറക്കം"),
                    Triple("back_neck", "Back neck depth", "പിൻ കഴുത്ത് ഇറക്കം"),
                    Triple("blouse_length", "Blouse length", "ബ്ലൗസ് നീളം")
                )
            )

            addFields(
                "garment_churidar",
                listOf(
                    Triple("chest", "Chest", "ചെസ്റ്റ്"),
                    Triple("waist", "Waist", "അരക്കെട്ട്"),
                    Triple("hip", "Hip", "ഹിപ്പ്"),
                    Triple("shoulder", "Shoulder", "ഷോൾഡർ"),
                    Triple("armhole", "Armhole", "കൈക്കുഴി"),
                    Triple("sleeve_length", "Sleeve length", "കൈ നീളം"),
                    Triple("top_length", "Top length", "ടോപ്പ് നീളം"),
                    Triple("bottom_length", "Bottom length", "ബോട്ടം നീളം"),
                    Triple("thigh", "Thigh", "തുട വണ്ണം"),
                    Triple("ankle", "Ankle / Bottom round", "കാൽവണ്ണം / ബോട്ടം")
                )
            )

            addFields(
                "garment_kurti",
                listOf(
                    Triple("bust", "Bust", "ബസ്റ്റ്"),
                    Triple("waist", "Waist", "അരക്കെട്ട്"),
                    Triple("hip", "Hip", "ഹിപ്പ്"),
                    Triple("shoulder", "Shoulder", "ഷോൾഡർ"),
                    Triple("armhole", "Armhole", "കൈക്കുഴി"),
                    Triple("sleeve_length", "Sleeve length", "കൈ നീളം"),
                    Triple("neck_depth", "Neck depth", "കഴുത്ത് ഇറക്കം"),
                    Triple("full_length", "Full length", "ആകെ നീളം")
                )
            )

            addFields(
                "garment_petticoat",
                listOf(
                    Triple("waist", "Waist", "അരക്കെട്ട്"),
                    Triple("hip", "Hip", "ഹിപ്പ്"),
                    Triple("length", "Length", "നീളം"),
                    Triple("bottom_width", "Bottom width", "താഴെ വീതി")
                )
            )

            addFields(
                "garment_alteration",
                listOf(
                    Triple("length_adjust", "Length adjustment", "നീളം മാറ്റം"),
                    Triple("width_adjust", "Width / fit adjustment", "വണ്ണം മാറ്റം")
                )
            )

            addFields(
                "garment_other",
                listOf(
                    Triple("chest", "Chest", "ചെസ്റ്റ്"),
                    Triple("waist", "Waist", "അരക്കെട്ട്"),
                    Triple("length", "Length", "നീളം")
                )
            )
        }

        dao.insertGarmentTypes(garments)
        dao.insertFields(fields)
    }
}
