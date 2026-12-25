package com.example.roomtape.core

import android.content.Context
import com.example.roomtape.core.data.RoomTapeDatabase
import com.example.roomtape.core.data.RoomTapeRepository
import com.example.roomtape.core.data.SettingsStore

class AppContainer(context: Context) {
    val database: RoomTapeDatabase = RoomTapeDatabase.getInstance(context)
    val repository: RoomTapeRepository = RoomTapeRepository(context.applicationContext, database)
    val settingsStore: SettingsStore = SettingsStore(context.applicationContext)
}
