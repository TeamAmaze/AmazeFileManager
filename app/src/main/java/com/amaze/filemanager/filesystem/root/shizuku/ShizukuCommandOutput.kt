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

import com.topjohnwu.superuser.Shell
import java.io.BufferedReader
import java.io.StringReader

internal const val SHIZUKU_COMMAND_STDOUT = 1
internal const val SHIZUKU_COMMAND_STDERR = 2

internal class ShizukuCommandOutput {
    private val stdout = StringBuilder()
    private val stderr = StringBuilder()

    fun append(
        stream: Int,
        chunk: String,
    ) {
        when (stream) {
            SHIZUKU_COMMAND_STDOUT -> stdout.append(chunk)
            SHIZUKU_COMMAND_STDERR -> stderr.append(chunk)
            else -> throw IllegalArgumentException("Unknown command output stream: $stream")
        }
    }

    fun toShellResult(exitCode: Int): Shell.Result {
        val outLines = stdout.toString().readLines()
        val errLines = stderr.toString().readLines()
        return object : Shell.Result() {
            override fun getOut(): MutableList<String> = outLines.toMutableList()

            override fun getErr(): MutableList<String> = errLines.toMutableList()

            override fun getCode(): Int = exitCode
        }
    }

    private fun String.readLines(): MutableList<String> = BufferedReader(StringReader(this)).use { it.readLines().toMutableList() }
}
