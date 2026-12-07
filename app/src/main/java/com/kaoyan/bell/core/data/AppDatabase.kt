package com.kaoyan.bell.core.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.kaoyan.bell.core.model.BellGroup
import com.kaoyan.bell.core.model.BellSlot

@Database(
    entities = [BellGroup::class, BellSlot::class],
    version = 3,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun bellGroupDao(): BellGroupDao

    abstract fun bellSlotDao(): BellSlotDao

    companion object {
        private const val NAME = "kaoyan_bell.db"

        /** v1 → v2: slots gain a user-controlled display order. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE bell_slot ADD COLUMN sortOrder INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** v2 → v3: slots gain a per-slot ring background image. */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE bell_slot ADD COLUMN bgImageUri TEXT")
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    NAME,
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
    }
}
