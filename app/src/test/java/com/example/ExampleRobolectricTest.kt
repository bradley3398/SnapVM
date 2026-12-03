package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.engine.ProcTelemetryReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("SnapVM Studio", appName)
    }

    @Test
    fun `telemetry reader returns zero when no qemu process is running`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val reader = ProcTelemetryReader(context)
        val snapshot = reader.sampleProcessTelemetry(pid = null, allocatedCores = 4, previousHistory = null)

        assertFalse(snapshot.isRunning)
        assertEquals(0f, snapshot.cpuPercent, 0.001f)
        assertEquals(0, snapshot.ramRssMb)
        assertEquals(0, snapshot.threadCount)
    }
}
