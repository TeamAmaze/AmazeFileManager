/*
 * Copyright (C) 2014-2026 Arpit Khurana <arpitkh96@gmail.com>, Vishal Nehra <vishalmeham2@gmail.com>,
 * Emmanuel Messulam<emmanuelbendavid@gmail.com>, Raymond Lai <airwave209gt at gmail.com> and Contributors.
 *
 * This file is part of Amaze File Manager.
 *
 * Amaze File Manager is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.amaze.filemanager.ui.activities

import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.Settings
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

/**
 * Test for opt-out back gesture callback, which caused issue when using back button to navigate
 * to parent directory.
 */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 30)
@Suppress("StringLiteralDuplication")
class ParentDirectoryBackGestureTest {
    private companion object {
        const val TIMEOUT_MILLIS = 15_000L
        const val SWIPE_STEPS = 40
        const val GESTURE_NAVIGATION_MODE = 2
    }

    /**
     * test back gesture should continue to display directory contents after applying the opt-out.
     */
    @Test
    fun backGestureShowsParentDirectoryContents() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val navigationMode = Settings.Secure.getInt(context.contentResolver, "navigation_mode", -1)
        assumeTrue("Gesture navigation is required", navigationMode == GESTURE_NAVIGATION_MODE)
        val device = UiDevice.getInstance(instrumentation)
        ParcelFileDescriptor.AutoCloseInputStream(
            instrumentation.uiAutomation.executeShellCommand(
                "appops set ${context.packageName} MANAGE_EXTERNAL_STORAGE allow",
            ),
        ).bufferedReader().use { it.readText() }
        assertTrue(Environment.isExternalStorageManager())

        val parent =
            File(
                Environment.getExternalStorageDirectory(),
                "AmazeBackGesture-${UUID.randomUUID()}",
            )
        val child = File(parent, "child")
        val sibling = File(parent, "sibling")
        try {
            assertTrue(child.mkdirs())
            assertTrue(sibling.mkdir())
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                assertNotNull(device.wait(Until.findObject(By.res(context.packageName, "fullpath")), TIMEOUT_MILLIS))
                scenario.onActivity { it.goToMain(child.absolutePath) }
                assertNotNull(
                    device.wait(
                        Until.findObject(By.res(context.packageName, "fullpath").text(child.absolutePath)),
                        TIMEOUT_MILLIS,
                    ),
                )

                val y = device.displayHeight / 2
                assertTrue(device.swipe(5, y, device.displayWidth / 2, y, SWIPE_STEPS))

                assertNotNull(
                    device.wait(
                        Until.findObject(By.res(context.packageName, "fullpath").text(parent.absolutePath)),
                        TIMEOUT_MILLIS,
                    ),
                )
                assertNotNull(device.wait(Until.findObject(By.text(sibling.name)), TIMEOUT_MILLIS))
            }
        } finally {
            if (sibling.exists()) check(sibling.delete())
            if (child.exists()) check(child.delete())
            if (parent.exists()) check(parent.delete())
        }
    }
}
