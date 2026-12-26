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
    companion object {
        private const val OLD_NAME = "old.jpg"
        private const val NEW_NAME = "new.jpg"
        private const val CONTENT = "photo"
        private const val CHILD_NAME = "a.txt"
    }

    @Rule
    @JvmField
    val temporaryFolder = TemporaryFolder()

    private lateinit var context: Context

    /** Gets the context that every rename needs. */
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
        val source = notRenamable(OLD_NAME).apply { writeText(CONTENT) }
        val target = File(temporaryFolder.root, NEW_NAME)

        assertTrue(RenameOperation.renameFolder(source, target, context))

        assertFalse(source.exists())
        assertTrue(target.isFile)
        assertEquals(CONTENT, target.readText())
    }

    /** A copy that differs from the source must be discarded, with nothing left under the new name. */
    @Test
    fun testRenameKeepsSourceWhenCopyFails() {
        val source =
            object : NotRenamableFile(File(temporaryFolder.root, OLD_NAME).path) {
                // The copy never has the length that the source reports
                override fun length(): Long = super.length() + 1
            }
        source.writeText(CONTENT)
        val target = File(temporaryFolder.root, NEW_NAME)

        assertFalse(RenameOperation.renameFolder(source, target, context))

        assertEquals(CONTENT, source.readText())
        assertFalse(target.exists())
    }

    /** The files inside are copied to the new folder, and the old folder is deleted. */
    @Test
    fun testRenameFolderWhenSystemRenameFails() {
        val source = notRenamable("old").apply { mkdir() }
        File(source, CHILD_NAME).writeText("a")
        File(source, "b.txt").writeText("b")
        val target = File(temporaryFolder.root, "new")

        assertTrue(RenameOperation.renameFolder(source, target, context))

        assertFalse(source.exists())
        assertEquals("a", File(target, CHILD_NAME).readText())
        assertEquals("b", File(target, "b.txt").readText())
    }

    /** Subfolders can't be copied, so nothing may be deleted nor left half copied. */
    @Test
    fun testRenameFolderKeepsSourceWhenCopyFails() {
        val source = notRenamable("old").apply { mkdir() }
        File(source, CHILD_NAME).writeText("a")
        File(source, "subfolder").mkdir()
        File(source, "subfolder/b.txt").writeText("b")
        val target = File(temporaryFolder.root, "new")

        assertFalse(RenameOperation.renameFolder(source, target, context))

        assertEquals("a", File(source, CHILD_NAME).readText())
        assertEquals("b", File(source, "subfolder/b.txt").readText())
        assertFalse(target.exists())
    }

    /** A file that already has the new name is left as it was, and so is the source. */
    @Test
    fun testRenameDoesNotOverwriteTarget() {
        val source = notRenamable(OLD_NAME).apply { writeText(CONTENT) }
        val target = File(temporaryFolder.root, NEW_NAME).apply { writeText("other") }

        assertFalse(RenameOperation.renameFolder(source, target, context))

        assertEquals(CONTENT, source.readText())
        assertEquals("other", target.readText())
    }
}
