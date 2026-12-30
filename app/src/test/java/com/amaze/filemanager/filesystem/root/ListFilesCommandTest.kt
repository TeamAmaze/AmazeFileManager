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

package com.amaze.filemanager.filesystem.root

import android.content.SharedPreferences
import android.os.Build
import android.os.Build.VERSION_CODES.M
import android.os.Build.VERSION_CODES.P
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.amaze.filemanager.fileoperations.exceptions.ShellNotRunningException
import com.amaze.filemanager.fileoperations.filesystem.OpenMode
import com.amaze.filemanager.filesystem.FileProperties
import com.amaze.filemanager.filesystem.HybridFileParcelable
import com.amaze.filemanager.filesystem.files.FileUtils
import com.amaze.filemanager.shadows.ShadowMultiDex
import com.amaze.filemanager.test.ShadowNativeOperations
import com.amaze.filemanager.ui.fragments.preferencefragments.PreferencesConstants
import com.topjohnwu.superuser.Shell
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyBoolean
import org.mockito.ArgumentMatchers.anyString
import org.mockito.kotlin.argumentCaptor
import org.robolectric.annotation.Config
import java.io.InputStreamReader

/**
 * Unit test for [ListFilesCommand].
 *
 * stat and ls outputs are captured from busybox or toybox, and used as fixed outputs from
 * mocked object to ensure command output.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    shadows = [ShadowMultiDex::class, ShadowNativeOperations::class],
    sdk = [M, P, Build.VERSION_CODES.R],
)
class ListFilesCommandTest {
    private val sharedPreferences: SharedPreferences =
        PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext())
    private val statLines =
        InputStreamReader(javaClass.getResourceAsStream("/rootCommands/stat-bin.txt"))
            .readLines()
    private val statRootLines =
        InputStreamReader(javaClass.getResourceAsStream("/rootCommands/stat-root.txt"))
            .readLines()
    private val lsLines =
        InputStreamReader(javaClass.getResourceAsStream("/rootCommands/ls-bin.txt"))
            .readLines()
    private val lsRootLines =
        InputStreamReader(javaClass.getResourceAsStream("/rootCommands/ls-root.txt"))
            .readLines()

    /**
     * test setup.
     */
    @Before
    fun setUp() {
        mockkObject(ListFilesCommand)
        every {
            ListFilesCommand.listFiles(
                anyString(),
                anyBoolean(),
                anyBoolean(),
                argumentCaptor<(OpenMode) -> Unit>().capture(),
                argumentCaptor<(HybridFileParcelable) -> Unit>().capture(),
            )
        } answers { callOriginal() }
        every {
            ListFilesCommand.executeRootCommand(anyString(), anyBoolean(), anyBoolean())
        } answers { callOriginal() }
        every { ListFilesCommand.runShellCommand("pwd") }.answers {
            object : Shell.Result() {
                override fun getOut(): MutableList<String> = listOf("/").toMutableList()

                override fun getErr(): MutableList<String> = emptyList<String>().toMutableList()

                override fun getCode(): Int = 0
            }
        }
        every { ListFilesCommand.runShellCommandToList("ls -l \"/bin\"") } answers { lsLines }
        every { ListFilesCommand.runShellCommandToList("ls -l \"/\"") } answers { lsRootLines }
        every {
            ListFilesCommand.runShellCommandToList("stat -c '%A %h %G %U %B %Y %N' /bin/*")
        } answers { statLines }
        every {
            ListFilesCommand.runShellCommandToList("stat -c '%A %h %G %U %B %Y %N' *")
        } answers { statRootLines }
        every {
            ListFilesCommand.runShellCommandToListAllowPartialOutput(
                "ls -l \"/bin\"",
                false,
                false,
            )
        } answers { lsLines }
        every {
            ListFilesCommand.runShellCommandToListAllowPartialOutput(
                "ls -l \"/\"",
                false,
                false,
            )
        } answers { lsRootLines }
        every {
            ListFilesCommand.runShellCommandToListAllowPartialOutput(
                "stat -c '%A %h %G %U %B %Y %N' /bin/*",
                false,
                true,
            )
        } answers { statLines }
        every {
            ListFilesCommand.runShellCommandToListAllowPartialOutput(
                "stat -c '%A %h %G %U %B %Y %N' *",
                false,
                true,
            )
        } answers { statRootLines }
    }

    /**
     * Test command run.
     *
     * FIXME: Due to some (mysterious) limitations on mocking singletons, have to make both
     * conditions run in one go.
     */
    @Test
    fun testCommandRun() {
        sharedPreferences.edit()
            .putBoolean(PreferencesConstants.PREFERENCE_ROOT_LEGACY_LISTING, false).commit()
        var statCount = 0
        ListFilesCommand.listFiles(
            "/bin",
            root = true,
            showHidden = false,
            openModeCallback = {},
            onFileFoundCallback = { ++statCount },
        )
        assertEquals(statLines.size, statCount)
        statCount = 0
        ListFilesCommand.listFiles(
            "/",
            root = true,
            showHidden = false,
            openModeCallback = {},
            onFileFoundCallback = { ++statCount },
        )
        assertEquals(statRootLines.size, statCount)

        sharedPreferences.edit()
            .putBoolean(PreferencesConstants.PREFERENCE_ROOT_LEGACY_LISTING, true).commit()
        var lsCount = 0
        ListFilesCommand.listFiles(
            "/bin",
            root = true,
            showHidden = false,
            openModeCallback = {},
            onFileFoundCallback = { ++lsCount },
        )
        assertEquals(lsLines.size - 1, lsCount)
        lsCount = 0
        ListFilesCommand.listFiles(
            "/",
            root = true,
            showHidden = false,
            openModeCallback = {},
            onFileFoundCallback = { ++lsCount },
        )
        assertEquals(lsRootLines.size - 1, lsCount)
    }

    /**
     * Test list files command doesn't produce empty list when app is disconnected from Shizuku.
     */
    @Test
    fun disconnectedRootCommandDoesNotProduceAnEmptyListing() {
        every { ListFilesCommand.runShellCommand("pwd") } throws ShellNotRunningException()
        var openModeCallbackCalled = false

        assertThrows(RootCommandFailureException::class.java) {
            ListFilesCommand.listFiles(
                "/",
                root = true,
                showHidden = false,
                openModeCallback = { openModeCallbackCalled = true },
                onFileFoundCallback = {},
            )
        }
        assertFalse(openModeCallbackCalled)
    }

    /**
     * Test root list restricted directories and their children.
     */
    @Test
    @Config(sdk = [Build.VERSION_CODES.R])
    fun testRootListsRestrictedStorageDirectoriesAndTheirChildren() {
        mockkStatic(FileUtils::class)
        every { FileUtils.isRunningAboveStorage(any()) } returns false
        try {
            val dataPath = FileProperties.ANDROID_DEVICE_DATA_DIRS.first()
            val childPath = "$dataPath/com.example"
            val rootPaths = listOf(dataPath, "$dataPath/", childPath, FileProperties.ANDROID_DEVICE_DATA_DIRS.last())
            rootPaths.forEach { path ->
                assertEquals(OpenMode.ROOT, ListFilesCommand.getOpenMode(path, true))
                assertEquals(OpenMode.FILE, ListFilesCommand.getOpenMode(path, false))
            }
            assertEquals(OpenMode.FILE, ListFilesCommand.getOpenMode("${dataPath}Backup", true))

            every { ListFilesCommand.executeRootCommand(childPath, false, false) } returns
                Pair(listOf("drwxrwx--- 2 group owner 512 1234567890 'files'"), false)
            val files = mutableListOf<HybridFileParcelable>()
            var mode: OpenMode? = null
            ListFilesCommand.listFiles(childPath, true, false, { mode = it }, { files.add(it) })

            assertEquals(OpenMode.ROOT, mode)
            assertEquals(listOf("$childPath/files"), files.map { it.path })
            assertEquals(OpenMode.ROOT, files.single().mode)
        } finally {
            unmockkStatic(FileUtils::class)
        }
    }

    /**
     * Test list restricted directories before Android 9 keeps FILE mode = no workarounds required.
     */
    @Test
    @Config(sdk = [P])
    fun restrictedStorageUsesNormalListingBeforeAndroidQ() {
        assertEquals(OpenMode.FILE, ListFilesCommand.getOpenMode("/storage/emulated/0/Android/data", true))
    }
}
