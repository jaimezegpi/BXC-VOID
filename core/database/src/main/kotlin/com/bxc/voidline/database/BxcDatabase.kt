package com.bxc.voidline.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ProjectEntity::class, AssetEntity::class, AssetVersionEntity::class, InstalledPluginEntity::class, SettingEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class BxcDatabase : RoomDatabase() {
    abstract fun dao(): BxcDao

    companion object {
        fun create(context: Context): BxcDatabase =
            Room.databaseBuilder(context.applicationContext, BxcDatabase::class.java, "bxc.db").build()

        fun inMemory(context: Context): BxcDatabase =
            Room.inMemoryDatabaseBuilder(context.applicationContext, BxcDatabase::class.java).allowMainThreadQueries().build()
    }
}
