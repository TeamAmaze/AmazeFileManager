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

package com.amaze.filemanager.filesystem.files

import com.amaze.filemanager.database.models.explorer.EncryptedEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Tests for [EncryptDecryptUtils.findClosestEntry].
 */
class EncryptDecryptUtilsTest {
    private companion object {
        const val VAULT_NOTE = "/storage/emulated/0/Vault/note.txt.aze"
    }

    private fun entry(
        id: Int,
        path: String,
        password: String,
    ) = EncryptedEntry(path, password).apply { setId(id) }

    /**
     * No stored entry matches the path.
     */
    @Test
    fun findClosestEntryReturnsNullWithoutMatch() {
        val path = "/storage/emulated/0/note.txt.aze"
        val entries = arrayOf(entry(1, "/storage/emulated/0/other.txt.aze", "pw"))

        assertNull(EncryptDecryptUtils.findClosestEntry(path, entries))
        assertNull(EncryptDecryptUtils.findClosestEntry(path, emptyArray<EncryptedEntry>()))
    }

    /**
     * The entry with the longest path contained in the file path wins over a shorter one.
     */
    @Test
    fun findClosestEntryPrefersTheLongestMatchingPath() {
        val folder = entry(1, "/storage/emulated/0/Vault", "folder-password")
        val file = entry(2, VAULT_NOTE, "file-password")

        val found =
            EncryptDecryptUtils.findClosestEntry(
                VAULT_NOTE,
                arrayOf(folder, file),
            )

        assertEquals("file-password", found?.password?.value)
    }

    /**
     * A file deleted and encrypted again at the same path leaves two entries for that path. The
     * password of the newest one is the one that was just set, so it has to win.
     */
    @Test
    fun findClosestEntryPrefersTheNewestEntryOfTheSamePath() {
        val path = VAULT_NOTE
        val old = entry(1, path, "old1")
        val new = entry(2, path, "new2")

        assertEquals("new2", EncryptDecryptUtils.findClosestEntry(path, arrayOf(old, new))?.password?.value)
        assertEquals("new2", EncryptDecryptUtils.findClosestEntry(path, arrayOf(new, old))?.password?.value)
    }
}
