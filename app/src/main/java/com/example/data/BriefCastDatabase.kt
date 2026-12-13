package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [DigestEntity::class], version = 1, exportSchema = false)
abstract class BriefCastDatabase : RoomDatabase() {
    abstract fun digestDao(): DigestDao

    companion object {
        @Volatile
        private var INSTANCE: BriefCastDatabase? = null

        fun getInstance(context: Context): BriefCastDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BriefCastDatabase::class.java,
                    "briefcast_digests.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
