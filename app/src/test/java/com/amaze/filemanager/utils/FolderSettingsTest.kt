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

package com.amaze.filemanager.utils

import android.content.Context
import android.os.Build
import android.os.Build.VERSION_CODES.M
import android.os.Build.VERSION_CODES.P
import androidx.preference.PreferenceManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.amaze.filemanager.application.AppConfig
import com.amaze.filemanager.database.ExplorerDatabase
import com.amaze.filemanager.database.SortHandler
import com.amaze.filemanager.database.UtilitiesDatabase
import com.amaze.filemanager.database.UtilsHandler
import com.amaze.filemanager.database.models.OperationData
import com.amaze.filemanager.filesystem.files.sort.SortBy
import com.amaze.filemanager.filesystem.files.sort.SortOrder
import com.amaze.filemanager.filesystem.files.sort.SortType
import com.amaze.filemanager.shadows.ShadowMultiDex
import com.amaze.filemanager.test.ShadowPasswordUtil
import com.amaze.filemanager.ui.fragments.preferencefragments.PreferencesConstants.PREFERENCE_SORTBY_ONLY_THIS
import io.reactivex.android.plugins.RxAndroidPlugins
import io.reactivex.plugins.RxJavaPlugins
import io.reactivex.schedulers.Schedulers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Tests that a folder keeps its grid/list view and its "Only this folder" sort order when it is
 * renamed.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    shadows = [ShadowMultiDex::class, ShadowPasswordUtil::class],
    sdk = [M, P, Build.VERSION_CODES.R],
)
class FolderSettingsTest {
    companion object {
        private const val OLD_FOLDER = "/storage/TestA"
        private const val NEW_FOLDER = "/storage/TestB"
        private const val SUBFOLDER = "/storage/TestA/sub"
        private const val MOVED_SUBFOLDER = "/storage/TestB/sub"
        private const val SIBLING = "/storage/TestAB"
        private const val OLD_SORT_FOLDER = "/storage/SortMe"
        private const val NEW_SORT_FOLDER = "/storage/SortMe2"

        /**
         * Enforce use of in-mem databases during test.
         */
        @BeforeClass
        @JvmStatic
        fun bootstrap() {
            UtilitiesDatabase.overrideDatabaseBuilder = { context ->
                Room.inMemoryDatabaseBuilder(context, UtilitiesDatabase::class.java)
            }
            ExplorerDatabase.overrideDatabaseBuilder = { context ->
                Room.inMemoryDatabaseBuilder(context, ExplorerDatabase::class.java)
            }
        }
    }

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dataUtils = DataUtils.getInstance()
    private val utilsHandler: UtilsHandler = AppConfig.getInstance().utilsHandler

    /**
     * Runs the io scheduler inline and starts every test with empty tables and settings.
     */
    @Before
    fun setUp() {
        RxAndroidPlugins.reset()
        RxAndroidPlugins.setMainThreadSchedulerHandler { Schedulers.trampoline() }
        RxJavaPlugins.reset()
        RxJavaPlugins.setIoSchedulerHandler { Schedulers.trampoline() }
        AppConfig.getInstance().utilitiesDatabase.clearAllTables()
        AppConfig.getInstance().explorerDatabase.clearAllTables()
        dataUtils.clear()
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
    }

    private fun saveView(
        operation: UtilsHandler.Operation,
        path: String,
    ) {
        utilsHandler.saveToDatabase(OperationData(operation, path)).blockingAwait()
        dataUtils.setPathAsGridOrList(
            path,
            if (operation == UtilsHandler.Operation.GRID) DataUtils.GRID else DataUtils.LIST,
        )
    }

    /**
     * The grid view stored for a folder follows it to its new path.
     */
    @Test
    fun renamedFolderKeepsItsGridView() {
        saveView(UtilsHandler.Operation.GRID, OLD_FOLDER)

        FolderSettings.moveToRenamedPath(context, OLD_FOLDER, NEW_FOLDER)

        assertEquals(DataUtils.GRID, dataUtils.getListOrGridForPath(NEW_FOLDER, DataUtils.LIST))
        assertEquals(listOf(NEW_FOLDER), utilsHandler.gridViewList)
    }

    /**
     * A grid view that was never written to the database follows the folder too.
     */
    @Test
    fun renamedFolderKeepsAGridViewThatIsOnlyKnownInMemory() {
        dataUtils.setPathAsGridOrList(OLD_FOLDER, DataUtils.GRID)

        FolderSettings.moveToRenamedPath(context, OLD_FOLDER, NEW_FOLDER)

        assertEquals(DataUtils.GRID, dataUtils.getListOrGridForPath(NEW_FOLDER, DataUtils.LIST))
        assertEquals(DataUtils.LIST, dataUtils.getListOrGridForPath(OLD_FOLDER, DataUtils.LIST))
    }

    /**
     * A new folder created with the old name opens with the default view.
     */
    @Test
    fun newFolderWithTheOldNameDoesNotInheritTheGridView() {
        saveView(UtilsHandler.Operation.GRID, OLD_FOLDER)

        FolderSettings.moveToRenamedPath(context, OLD_FOLDER, NEW_FOLDER)

        assertEquals(DataUtils.LIST, dataUtils.getListOrGridForPath(OLD_FOLDER, DataUtils.LIST))
    }

    /**
     * Subfolders move with the renamed folder, a sibling with a similar name does not.
     */
    @Test
    fun renamedFolderKeepsTheViewOfItsSubfoldersAndLeavesSiblingsAlone() {
        saveView(UtilsHandler.Operation.LIST, SUBFOLDER)
        saveView(UtilsHandler.Operation.GRID, SIBLING)

        FolderSettings.moveToRenamedPath(context, OLD_FOLDER, NEW_FOLDER)

        assertEquals(listOf(MOVED_SUBFOLDER), utilsHandler.listViewList)
        assertEquals(listOf(SIBLING), utilsHandler.gridViewList)
        assertEquals(DataUtils.GRID, dataUtils.getListOrGridForPath(SIBLING, DataUtils.LIST))
    }

    /**
     * The 'Only this folder' sort follows the folder to its new path.
     */
    @Test
    fun renamedFolderKeepsItsOnlyThisFolderSort() {
        val sortType = SortType(SortBy.SIZE, SortOrder.DESC)
        val preferences = PreferenceManager.getDefaultSharedPreferences(context)
        preferences.edit().putStringSet(PREFERENCE_SORTBY_ONLY_THIS, setOf(OLD_SORT_FOLDER)).commit()
        SortHandler.getInstance().addEntry(OLD_SORT_FOLDER, sortType)

        FolderSettings.moveToRenamedPath(context, OLD_SORT_FOLDER, NEW_SORT_FOLDER)

        assertEquals(sortType, SortHandler.getSortType(context, NEW_SORT_FOLDER))
        assertNull(SortHandler.getInstance().findEntry(OLD_SORT_FOLDER))
        assertEquals(
            setOf(NEW_SORT_FOLDER),
            preferences.getStringSet(PREFERENCE_SORTBY_ONLY_THIS, emptySet()),
        )
    }
}
