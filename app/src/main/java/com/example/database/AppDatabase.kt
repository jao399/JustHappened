package com.example.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        DeviceEvent::class,
        GeneratedExplanation::class,
        CorrelatedEventGroup::class,
        ExcludedApplication::class,
        UserSettings::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun deviceEventDao(): DeviceEventDao
    abstract fun userSettingsDao(): UserSettingsDao
    abstract fun excludedApplicationDao(): ExcludedApplicationDao
    abstract fun generatedExplanationDao(): GeneratedExplanationDao
    abstract fun correlatedEventGroupDao(): CorrelatedEventGroupDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "just_happened_database"
                )
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
