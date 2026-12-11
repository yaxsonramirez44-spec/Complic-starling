package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [CompiledBuildEntity::class], version = 1, exportSchema = false)
abstract class StarlingDatabase : RoomDatabase() {
    abstract fun compiledBuildDao(): CompiledBuildDao

    companion object {
        @Volatile
        private var INSTANCE: StarlingDatabase? = null

        fun getInstance(context: Context): StarlingDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StarlingDatabase::class.java,
                    "starling_forge.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
