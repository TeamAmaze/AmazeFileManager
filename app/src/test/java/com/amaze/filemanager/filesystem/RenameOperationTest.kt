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

package com.amaze.filemanager.filesystem

import android.content.Context
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.amaze.filemanager.shadows.ShadowMultiDex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(
    shadows = [ShadowMultiDex::class],
    sdk = [Build.VERSION_CODES.M, Build.VERSION_CODES.P, Build.VERSION_CODES.R],
)
class RenameOperationTest {
    @Rule
    @JvmField
    val temporaryFolder = TemporaryFolder()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    /** A file for which the system always refuses the rename. */
    private open class NotRenamableFile(path: String) : File(path) {
        override fun renameTo(dest: File): Boolean = false
    }

    private fun notRenamable(name: String) = NotRenamableFile(File(temporaryFolder.root, name).path)

    /** The file is copied, and it must not become a folder with the new name. */
    @Test
    fun testRenameFileWhenSystemRenameFails() {
        val source = notRenamable("old.jpg").apply { writeText("photo") }
        val target = File(temporaryFolder.root, "new.jpg")

        assertTrue(RenameOperation.renameFolder(source, target, context))

        assertFalse(source.exists())
        assertTrue(target.isFile)
        assertEquals("photo", target.readText())
    }

    /** A copy that differs from the source must be discarded, with nothing left under the new name. */
    @Test
    fun testRenameKeepsSourceWhenCopyFails() {
        val source =
            object : NotRenamableFile(File(temporaryFolder.root, "old.jpg").path) {
                // The copy never has the length that the source reports
                override fun length(): Long = super.length() + 1
            }
        source.writeText("photo")
        val target = File(temporaryFolder.root, "new.jpg")

        assertFalse(RenameOperation.renameFolder(source, target, context))

        assertEquals("photo", source.readText())
        assertFalse(target.exists())
    }

    @Test
    fun testRenameFolderWhenSystemRenameFails() {
        val source = notRenamable("old").apply { mkdir() }
        File(source, "a.txt").writeText("a")
        File(source, "b.txt").writeText("b")
        val target = File(temporaryFolder.root, "new")

        assertTrue(RenameOperation.renameFolder(source, target, context))

        assertFalse(source.exists())
        assertEquals("a", File(target, "a.txt").readText())
        assertEquals("b", File(target, "b.txt").readText())
    }

    /** Subfolders can't be copied, so nothing may be deleted nor left half copied. */
    @Test
    fun testRenameFolderKeepsSourceWhenCopyFails() {
        val source = notRenamable("old").apply { mkdir() }
        File(source, "a.txt").writeText("a")
        File(source, "subfolder").mkdir()
        File(source, "subfolder/b.txt").writeText("b")
        val target = File(temporaryFolder.root, "new")

        assertFalse(RenameOperation.renameFolder(source, target, context))

        assertEquals("a", File(source, "a.txt").readText())
        assertEquals("b", File(source, "subfolder/b.txt").readText())
        assertFalse(target.exists())
    }

    @Test
    fun testRenameDoesNotOverwriteTarget() {
        val source = notRenamable("old.jpg").apply { writeText("photo") }
        val target = File(temporaryFolder.root, "new.jpg").apply { writeText("other") }

        assertFalse(RenameOperation.renameFolder(source, target, context))

        assertEquals("photo", source.readText())
        assertEquals("other", target.readText())
    }
}
