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

package com.amaze.filemanager.filesystem.root.base

import com.amaze.filemanager.fileoperations.exceptions.ShellNotRunningException
import com.amaze.filemanager.filesystem.root.RootCommandBackend
import com.topjohnwu.superuser.Shell
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * Tests for [RootCommandDispatcher].
 */
class RootCommandDispatcherTest {
    /**
     * Test [RootCommandDispatcher] with LIBSU backend.
     */
    @Test
    fun libsuBackendUsesLibsuRunner() {
        val expected = shellResult()
        var libsuCommand: String? = null
        val dispatcher =
            RootCommandDispatcher(
                backend = { RootCommandBackend.LIBSU },
                libsuRunner = { command ->
                    libsuCommand = command
                    expected
                },
                shizukuRunner = { _, _ -> throw AssertionError("Shizuku runner should not run") },
            )

        assertSame(expected, dispatcher.run("id"))
        assertEquals("id", libsuCommand)
    }

    /**
     * Test [RootCommandDispatcher] with SHIZUKU backend and root requirement is true.
     */
    @Test
    fun shizukuBackendUsesShizukuRunnerAndPreservesRootRequirement() {
        val expected = shellResult()
        var receivedCommand: String? = null
        var receivedRootRequirement: Boolean? = null
        val dispatcher =
            RootCommandDispatcher(
                backend = { RootCommandBackend.SHIZUKU },
                libsuRunner = { throw AssertionError("libsu runner should not run") },
                shizukuRunner = { command, requiresRoot ->
                    receivedCommand = command
                    receivedRootRequirement = requiresRoot
                    expected
                },
            )

        assertSame(expected, dispatcher.run("mount -o rw,remount /system", requiresRoot = true))
        assertEquals("mount -o rw,remount /system", receivedCommand)
        assertEquals(true, receivedRootRequirement)
    }

    /**
     * Test [RootCommandDispatcher] will not fallback to libsu if Shizuku is unavailable.
     */
    @Test
    fun shizukuFailureDoesNotFallBackToLibsu() {
        val failure = ShellNotRunningException("Shizuku unavailable")
        var libsuCalled = false
        val dispatcher =
            RootCommandDispatcher(
                backend = { RootCommandBackend.SHIZUKU },
                libsuRunner = {
                    libsuCalled = true
                    shellResult()
                },
                shizukuRunner = { _, _ -> throw failure },
            )

        assertSame(failure, assertThrows(ShellNotRunningException::class.java) { dispatcher.run("id") })
        assertEquals(false, libsuCalled)
    }

    /**
     * Test [RootCommandBackend.fromPreference] returns default LIBSU for unknown preference values.
     */
    @Test
    fun unknownPreferenceDefaultsToLibsu() {
        assertEquals(RootCommandBackend.LIBSU, RootCommandBackend.fromPreference(null))
        assertEquals(RootCommandBackend.LIBSU, RootCommandBackend.fromPreference("other"))
    }

    /**
     * Test non-zero exit code from Shizuku does not affect LIBSU backend behaviour.
     */
    @Test
    fun nonzeroShizukuExitCodeIsAFailureWithoutChangingLibsuBehavior() {
        assertEquals(true, hasRootCommandFailure(RootCommandBackend.SHIZUKU, 128))
        assertEquals(false, hasRootCommandFailure(RootCommandBackend.LIBSU, 128))
    }

    private fun shellResult(): Shell.Result =
        object : Shell.Result() {
            override fun getOut(): MutableList<String> = mutableListOf()

            override fun getErr(): MutableList<String> = mutableListOf()

            override fun getCode(): Int = 0
        }
}
