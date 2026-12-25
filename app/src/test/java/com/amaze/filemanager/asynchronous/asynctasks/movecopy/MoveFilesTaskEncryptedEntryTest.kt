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

package com.amaze.filemanager.asynchronous.asynctasks.movecopy

import android.content.Context
import android.os.Build.VERSION_CODES.M
import android.os.Build.VERSION_CODES.P
import android.os.Build.VERSION_CODES.R
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.amaze.filemanager.database.CryptHandler
import com.amaze.filemanager.database.models.explorer.EncryptedEntry
import com.amaze.filemanager.fileoperations.filesystem.OpenMode
import com.amaze.filemanager.filesystem.HybridFileParcelable
import com.amaze.filemanager.shadows.ShadowMultiDex
import com.amaze.filemanager.test.ShadowPasswordUtil
import io.reactivex.plugins.RxJavaPlugins
import io.reactivex.schedulers.Schedulers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/**
 * Moving files within the same storage must keep the stored password entries of Amaze encrypted
 * files pointing at them, including files nested inside a moved folder.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    shadows = [ShadowMultiDex::class, ShadowPasswordUtil::class],
    sdk = [M, P, R],
)
class MoveFilesTaskEncryptedEntryTest {
    @Rule
    @JvmField
    val temporaryFolder = TemporaryFolder()

    private lateinit var context: Context

    /**
     * Run database queries on the calling thread.
     */
    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        RxJavaPlugins.reset()
        RxJavaPlugins.setIoSchedulerHandler { Schedulers.trampoline() }
    }

    /**
     * Restore RxJava schedulers.
     */
    @After
    fun tearDown() {
        RxJavaPlugins.reset()
    }

    /**
     * Entries of files at any depth below a moved folder follow it, and keep their id and password.
     */
    @Test
    fun testMoveFolderUpdatesEncryptedEntriesInside() {
        val root = temporaryFolder.root
        val folder = File(root, "F1").apply { mkdir() }
        val destination = File(root, "Dest").apply { mkdir() }
        val top = createEncryptedFile(File(folder, "a.txt.aze"), "password1")
        val nested = createEncryptedFile(File(folder, "sub/b.txt.aze"), "password2")
        val encryptedFolder = createEncryptedFile(File(folder, "c.aze/c.txt.aze"), "password3")
        val sibling = createEncryptedFile(File(root, "F1-old/a.txt.aze"), "password4")

        move(folder, destination)

        assertEntry(top, File(destination, "F1/a.txt.aze"))
        assertEntry(nested, File(destination, "F1/sub/b.txt.aze"))
        assertEntry(encryptedFolder, File(destination, "F1/c.aze/c.txt.aze"))
        assertEntry(sibling, File(root, "F1-old/a.txt.aze"))
    }

    /**
     * Entry of a single moved encrypted file follows it.
     */
    @Test
    fun testMoveFileUpdatesEncryptedEntry() {
        val destination = temporaryFolder.newFolder("Dest")
        val file = createEncryptedFile(File(temporaryFolder.root, "a.txt.aze"), "password1")

        move(File(file.path), destination)

        assertEntry(file, File(destination, "a.txt.aze"))
    }

    private fun createEncryptedFile(
        file: File,
        password: String,
    ): EncryptedEntry {
        file.parentFile!!.mkdirs()
        file.writeText("ciphertext")
        CryptHandler.addEntry(EncryptedEntry(file.path, password))
        return CryptHandler.findEntry(file.path)!!
    }

    private fun move(
        source: File,
        destination: File,
    ) {
        val sourceFile = HybridFileParcelable(source.path).apply { isDirectory = source.isDirectory }
        val files = arrayListOf(arrayListOf(sourceFile))
        val paths = arrayListOf(destination.path)
        val task = MoveFilesTask(files, false, source.parent!!, context, OpenMode.FILE, paths)

        val result = task.getTask().call()
        assertTrue(result.movedCorrectly)
        task.onFinish(result)
    }

    private fun assertEntry(
        original: EncryptedEntry,
        expected: File,
    ) {
        val entry = CryptHandler.allEntries.single { it.id == original.id }
        assertEquals(expected.path, entry.path)
        assertEquals(original.password.value, entry.password.value)
    }
}
