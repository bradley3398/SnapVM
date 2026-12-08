package com.example

import android.app.Application
import com.example.data.DiskImageEngine
import com.example.data.HostTelemetryReader
import com.example.data.SnapVmDatabase
import com.example.data.SnapVmRepository
import com.example.data.ThemePreferencesRepository

class SnapVmApplication : Application() {
    val database by lazy { SnapVmDatabase.getInstance(this) }
    val diskEngine by lazy { DiskImageEngine(this) }
    val repository by lazy { SnapVmRepository(database, diskEngine) }
    val themeRepository by lazy { ThemePreferencesRepository(this) }
    val telemetryReader by lazy { HostTelemetryReader(this) }
}
