package com.example

import android.app.Application
import com.example.data.local.StockBookDatabase
import com.example.data.preferences.SecureTokenVault
import com.example.data.preferences.UserPreferences
import com.example.data.repository.StockBookRepository
import com.example.data.sync.SyncEngine
import com.example.data.sync.SyncWorker

class MyStockBookApp : Application() {

    lateinit var database: StockBookDatabase
        private set
    lateinit var userPreferences: UserPreferences
        private set
    lateinit var tokenVault: SecureTokenVault
        private set
    lateinit var syncEngine: SyncEngine
        private set
    lateinit var repository: StockBookRepository
        private set

    override fun onCreate() {
        super.onCreate()
        database = StockBookDatabase.getInstance(this)
        userPreferences = UserPreferences(this)
        tokenVault = SecureTokenVault(this)
        syncEngine = SyncEngine(this, database, userPreferences, tokenVault)
        repository = StockBookRepository(database, userPreferences, tokenVault) { syncEngine.deviceId() }
        SyncWorker.schedulePeriodic(this)
    }
}
