package com.example

import android.app.Application
import com.example.core.backup.BackupManager
import com.example.core.database.NoolDatabase
import com.example.core.designs.DesignPhotoStorage
import com.example.core.firebase.NetworkMonitor
import com.example.core.notifications.ReminderScheduler
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.AuthRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class NoolApplication : Application() {
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Local Room DB is preserved strictly for inspecting/migrating legacy on-device installs
    lateinit var database: NoolDatabase
        private set
    lateinit var preferencesRepository: PreferencesRepository
        private set
    lateinit var designPhotoStorage: DesignPhotoStorage
        private set
    lateinit var reminderScheduler: ReminderScheduler
        private set
    lateinit var networkMonitor: NetworkMonitor
        private set
    lateinit var authRepository: AuthRepository
        private set
    lateinit var backupManager: BackupManager
        private set

    override fun onCreate() {
        super.onCreate()
        database = NoolDatabase.build(this)
        preferencesRepository = PreferencesRepository(this)
        designPhotoStorage = DesignPhotoStorage(this)
        reminderScheduler = ReminderScheduler(this)
        networkMonitor = NetworkMonitor(this)
        authRepository = AuthRepository()
        backupManager = BackupManager(
            context = this,
            database = database,
            preferencesRepository = preferencesRepository,
            photoStorage = designPhotoStorage,
            reminderScheduler = reminderScheduler
        )
    }
}
