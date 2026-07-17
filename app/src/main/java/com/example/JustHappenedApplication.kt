package com.example

import android.app.Application
import com.example.data.JustHappenedRepository
import com.example.database.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob

class JustHappenedApplication : Application() {
    
    val database by lazy { AppDatabase.getDatabase(this) }
    
    val repository by lazy {
        JustHappenedRepository(
            database.deviceEventDao(),
            database.userSettingsDao(),
            database.excludedApplicationDao(),
            database.generatedExplanationDao(),
            database.correlatedEventGroupDao()
        )
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    companion object {
        lateinit var instance: JustHappenedApplication
            private set
    }
}
