package com.example

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

    @Test
    fun appName_isRoomTape() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        assertEquals("RoomTape", ctx.getString(R.string.app_name))
    }
}
