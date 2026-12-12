package com.bxc.voidline.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [ProjectEntity::class, AssetEntity::class, AssetVersionEntity::class, InstalledPluginEntity::class, SettingEntity::class],
    version = 2,
    exportSchema = true,
)
abstract class BxcDatabase : RoomDatabase() {
    abstract fun dao(): BxcDao

    companion object {
        fun create(context: Context): BxcDatabase =
            Room.databaseBuilder(context.applicationContext, BxcDatabase::class.java, "bxc.db").addMigrations(MIGRATION_1_2).build()

        /** v2: each version can point to its own real image. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE asset_versions ADD COLUMN uri TEXT")
            }
        }

        fun inMemory(context: Context): BxcDatabase =
            Room.inMemoryDatabaseBuilder(context.applicationContext, BxcDatabase::class.java).allowMainThreadQueries().build()
    }
}
