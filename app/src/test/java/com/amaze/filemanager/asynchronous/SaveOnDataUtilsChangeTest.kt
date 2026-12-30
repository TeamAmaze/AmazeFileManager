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

package com.amaze.filemanager.asynchronous

import android.os.Build
import android.os.Build.VERSION_CODES.M
import android.os.Build.VERSION_CODES.P
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.amaze.filemanager.application.AppConfig
import com.amaze.filemanager.database.UtilitiesDatabase
import com.amaze.filemanager.shadows.ShadowMultiDex
import com.amaze.filemanager.test.ShadowPasswordUtil
import com.amaze.filemanager.ui.views.drawer.Drawer
import io.reactivex.android.plugins.RxAndroidPlugins
import io.reactivex.plugins.RxJavaPlugins
import io.reactivex.schedulers.Schedulers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.robolectric.annotation.Config

/**
 * Tests that what [SaveOnDataUtilsChange] is told about is actually written to the database.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    shadows = [ShadowMultiDex::class, ShadowPasswordUtil::class],
    sdk = [M, P, Build.VERSION_CODES.R],
)
class SaveOnDataUtilsChangeTest {
    companion object {
        /**
         * Enforce use of in-mem database during test.
         */
        @BeforeClass
        @JvmStatic
        fun bootstrap() {
            UtilitiesDatabase.overrideDatabaseBuilder = { context ->
                Room.inMemoryDatabaseBuilder(context, UtilitiesDatabase::class.java)
            }
        }
    }

    private val utilsHandler = AppConfig.getInstance().utilsHandler
    private val listener = SaveOnDataUtilsChange(mock(Drawer::class.java))

    /**
     * Runs the io scheduler inline and starts every test with empty tables.
     */
    @Before
    fun setUp() {
        RxAndroidPlugins.reset()
        RxAndroidPlugins.setMainThreadSchedulerHandler { Schedulers.trampoline() }
        RxJavaPlugins.reset()
        RxJavaPlugins.setIoSchedulerHandler { Schedulers.trampoline() }
        AppConfig.getInstance().utilitiesDatabase.clearAllTables()
    }

    /**
     * A hidden file added in memory is also stored in the database.
     */
    @Test
    fun hiddenFileIsWrittenToTheDatabase() {
        listener.onHiddenFileAdded("/storage/hidden")

        assertNotNull(utilsHandler.hiddenFilesConcurrentRadixTree.getValueForExactKey("/storage/hidden"))
    }

    /**
     * A history entry added in memory is also stored in the database.
     */
    @Test
    fun historyEntryIsWrittenToTheDatabase() {
        listener.onHistoryAdded("/storage/visited")

        assertEquals(listOf("/storage/visited"), utilsHandler.historyLinkedList.toList())
    }

    /**
     * A bookmark added in memory is also stored in the database.
     */
    @Test
    fun bookmarkIsWrittenToTheDatabase() {
        listener.onBookAdded(arrayOf("Shortcut", "/storage/shortcut"), false)

        assertEquals(
            listOf(listOf("Shortcut", "/storage/shortcut")),
            utilsHandler.bookmarksList.map { it.toList() },
        )
    }
}
