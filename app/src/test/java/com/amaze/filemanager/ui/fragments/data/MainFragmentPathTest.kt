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

package com.amaze.filemanager.ui.fragments.data

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.amaze.filemanager.fileoperations.filesystem.OpenMode
import com.amaze.filemanager.ui.fragments.preferencefragments.PreferencesConstants.PREFERENCE_ROOTMODE
import com.amaze.filemanager.ui.fragments.preferencefragments.PreferencesConstants.PREFERENCE_SAVED_PATHS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [Build.VERSION_CODES.R], application = Application::class)
class MainFragmentPathTest {
    @get:Rule
    val folders = TemporaryFolder()

    private lateinit var preferences: SharedPreferences
    private val arguments =
        Bundle().apply {
            putString("home", "/storage/home")
            putString("lastpath", "/storage/initial")
            putInt("no", 2)
        }

    @Before
    fun setUp() {
        preferences =
            ApplicationProvider.getApplicationContext<Context>()
                .getSharedPreferences("tab-path", Context.MODE_PRIVATE)
        // The temporary directory is outside Android's /storage prefix.
        preferences.edit().clear().putBoolean(PREFERENCE_ROOTMODE, true).apply()
    }

    private fun save(
        path: String,
        mode: OpenMode = OpenMode.FILE,
    ): Bundle {
        val original = MainFragmentViewModel()
        original.initBundleArguments(arguments)
        original.currentPath = path
        original.openMode = mode
        return Bundle().also { original.saveLocalPath(it, preferences) }
    }

    private fun restore(state: Bundle): MainFragmentViewModel =
        MainFragmentViewModel().apply {
            restoreLocalPath(state, preferences)
            initBundleArguments(arguments)
        }

    @Test
    fun recreatedTabResumesItsCurrentFolderAndKeepsItsHomeAndNumber() {
        val current = folders.newFolder("Music").absolutePath
        val restored = restore(save(current))
        assertEquals(current, restored.currentPath)
        assertEquals(OpenMode.FILE, restored.openMode)
        assertEquals("/storage/home", restored.home)
        assertEquals(2, restored.no)
    }

    @Test
    fun missingFolderFallsBackToLaunchArguments() {
        val folder = folders.newFolder("removed")
        val state = save(folder.absolutePath)
        assertTrue(folder.delete())
        assertEquals("/storage/initial", restore(state).currentPath)
    }

    @Test
    fun retainedViewModelKeepsNewerNavigation() {
        val state = save(folders.newFolder("earlier").absolutePath)
        val retained = MainFragmentViewModel()
        retained.initBundleArguments(arguments)
        retained.currentPath = "/storage/newer"
        retained.restoreLocalPath(state, preferences)
        assertEquals("/storage/newer", retained.currentPath)
    }

    @Test
    fun disabledPathSavingAndRemoteTabsDoNotSavePaths() {
        val folder = folders.newFolder("private").absolutePath
        assertTrue(save(folder, OpenMode.SMB).isEmpty)
        val saved = save(folder)
        preferences.edit().putBoolean(PREFERENCE_SAVED_PATHS, false).apply()
        assertEquals("/storage/initial", restore(saved).currentPath)
        assertTrue(save(folder).isEmpty)
    }
}
