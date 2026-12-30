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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GenericExtTest {
    @Test
    fun testToHexFormatsEachByteWithTwoDigits() {
        val bytes = byteArrayOf(0, 15, 127, -128, -1)

        assertEquals("000f7f80ff", bytes.toHex())
        assertEquals("00:0f:7f:80:ff", bytes.toHex(":"))
        assertEquals("", byteArrayOf().toHex(":"))
    }

    @Test
    fun testContainsPathAcceptsAnOptionalTrailingSlash() {
        val directories = listOf("/storage/Android/data", "/storage/Android/obb")

        assertTrue(directories.containsPath("/storage/Android/data"))
        assertTrue(directories.containsPath("/storage/Android/obb/"))
    }

    @Test
    fun testContainsPathRequiresTheWholeDirectoryName() {
        val directories = listOf("/storage/Android/data")

        assertFalse(directories.containsPath("/storage/Android"))
        assertFalse(directories.containsPath("/storage/Android/database"))
        assertFalse(directories.containsPath("/storage/Android/data/files"))
        assertFalse(directories.containsPath("/storage/Android/data/files/"))
    }

    @Test
    fun testUrlEncodingDistinguishesSpacesFromLiteralPlusSigns() {
        val name = "café + 50%.txt"
        val encoded = "caf%C3%A9+%2B+50%25.txt"

        assertEquals(encoded, name.urlEncoded())
        assertEquals(name, encoded.urlDecoded())
    }

    @Test
    fun testUrlEncodingRespectsTheSpecifiedCharset() {
        assertEquals("caf%E9", "café".urlEncoded(Charsets.ISO_8859_1))
        assertEquals("café", "caf%E9".urlDecoded(Charsets.ISO_8859_1))
    }
}
