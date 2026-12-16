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

package com.amaze.filemanager.filesystem.root.shizuku

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Tests for [ShizukuCommandOutput].
 */
class ShizukuCommandOutputTest {
    /**
     * Test combining bounded chunks and keep streams and exit code separate.
     */
    @Test
    fun combinesBoundedChunksAndKeepsStreamsAndExitCodeSeparate() {
        val output = ShizukuCommandOutput()
        output.append(SHIZUKU_COMMAND_STDOUT, "first\n")
        output.append(SHIZUKU_COMMAND_STDOUT, "second\n")
        output.append(SHIZUKU_COMMAND_STDERR, "permission ")
        output.append(SHIZUKU_COMMAND_STDERR, "denied\n")

        val result = output.toShellResult(13)

        assertEquals(listOf("first", "second"), result.out)
        assertEquals(listOf("permission denied"), result.err)
        assertEquals(13, result.code)
    }

    /**
     * Test returns success (0) for commands returning empty output.
     */
    @Test
    fun emptyOutputRemainsEmptyForSuccessfulCommands() {
        val result = ShizukuCommandOutput().toShellResult(0)

        assertEquals(emptyList<String>(), result.out)
        assertEquals(emptyList<String>(), result.err)
        assertEquals(0, result.code)
    }

    /**
     * Test collect outputs across many binder chunks.
     */
    @Test
    fun collectsOutputAcrossManyBinderChunks() {
        val output = ShizukuCommandOutput()
        val chunk = "x".repeat(8 * 1024)
        repeat(32) {
            output.append(SHIZUKU_COMMAND_STDOUT, chunk)
        }

        assertEquals(32 * 8 * 1024, output.toShellResult(0).out.single().length)
    }
}
