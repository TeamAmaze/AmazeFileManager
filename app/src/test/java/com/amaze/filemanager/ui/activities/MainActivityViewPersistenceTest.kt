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

import android.os.Build
import androidx.lifecycle.Lifecycle
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import com.amaze.filemanager.R
import com.amaze.filemanager.application.AppConfig
import com.amaze.filemanager.database.UtilitiesDatabase
import io.reactivex.plugins.RxJavaPlugins
import io.reactivex.schedulers.Schedulers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.robolectric.annotation.Config
import org.robolectric.fakes.RoboMenuItem
import org.robolectric.shadows.ShadowLooper

/**
 * Tests that the grid/list view chosen from the options menu is written to the database, so that
 * it survives a restart of the app.
 */
@Config(sdk = [Build.VERSION_CODES.R])
class MainActivityViewPersistenceTest : AbstractMainActivityTestBase() {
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

    /**
     * Runs the io scheduler inline and starts with empty tables.
     */
    @Before
    fun runIoSchedulerSynchronously() {
        RxJavaPlugins.setIoSchedulerHandler { Schedulers.trampoline() }
        RxJavaPlugins.setErrorHandler { }
        AppConfig.getInstance().utilitiesDatabase.clearAllTables()
    }

    /**
     * Restores the default RxJava plugins so other tests are not affected.
     */
    @After
    fun resetRxPlugins() {
        RxJavaPlugins.reset()
    }

    /**
     * Choosing grid view from the options menu stores the folder in the grid table.
     */
    @Test
    fun switchingToGridViewIsWrittenToTheDatabase() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            ShadowLooper.idleMainLooper()
            scenario.moveToState(Lifecycle.State.STARTED)
            scenario.onActivity { activity: MainActivity ->
                val currentPath = activity.currentMainFragment?.currentPath

                activity.onOptionsItemSelected(RoboMenuItem(R.id.view))
                ShadowLooper.idleMainLooper()

                assertEquals(listOf(currentPath), AppConfig.getInstance().utilsHandler.gridViewList)
            }
            scenario.moveToState(Lifecycle.State.DESTROYED)
        }
    }

    /**
     * Choosing list view again moves the folder from the grid table to the list table.
     */
    @Test
    fun switchingBackToListViewReplacesTheGridEntryInTheDatabase() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            ShadowLooper.idleMainLooper()
            scenario.moveToState(Lifecycle.State.STARTED)
            scenario.onActivity { activity: MainActivity ->
                val currentPath = activity.currentMainFragment?.currentPath

                activity.onOptionsItemSelected(RoboMenuItem(R.id.view))
                ShadowLooper.idleMainLooper()
                activity.onOptionsItemSelected(RoboMenuItem(R.id.view))
                ShadowLooper.idleMainLooper()

                val utilsHandler = AppConfig.getInstance().utilsHandler
                assertEquals(emptyList<String>(), utilsHandler.gridViewList)
                assertEquals(listOf(currentPath), utilsHandler.listViewList)
            }
            scenario.moveToState(Lifecycle.State.DESTROYED)
        }
    }
}
