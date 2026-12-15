package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        PersonEntity::class,
        SourceFileEntity::class,
        DocumentEntity::class,
        MeasurementEntity::class,
        MedicineEntity::class,
        BillEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class HealthDatabase : RoomDatabase() {
    abstract fun healthDao(): HealthDao

    companion object {
        @Volatile
        private var INSTANCE: HealthDatabase? = null

        fun getInstance(context: Context): HealthDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    HealthDatabase::class.java,
                    "healthfile_local.db",
                ).build().also { INSTANCE = it }
            }
        }
    }
}
