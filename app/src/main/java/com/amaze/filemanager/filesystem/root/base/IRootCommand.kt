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

import android.util.Log
import com.amaze.filemanager.BuildConfig
import com.amaze.filemanager.exceptions.ShellCommandInvalidException
import com.amaze.filemanager.fileoperations.exceptions.ShellNotRunningException
import com.amaze.filemanager.filesystem.files.FileUtils
import com.amaze.filemanager.filesystem.root.MountPathCommand
import com.topjohnwu.superuser.Shell.Result

open class IRootCommand {
    companion object {
        private const val TAG = "IRootCommand"
    }

    /**
     * Runs the command with mount filesystem to readwrite before execution, and mount it back to
     * readonly after execution, no matter execution succeeded or not.
     */
    @Throws(ShellNotRunningException::class, ShellCommandInvalidException::class)
    fun runShellCommandToListWithMountReadWrite(
        cmd: String,
        targetDir: String,
        requiresRoot: Boolean = false,
    ): List<String> {
        val mountPoint =
            MountPathCommand.mountPath(targetDir, MountPathCommand.READ_WRITE)
        try {
            return runShellCommandToList(cmd, requiresRoot)
        } finally {
            mountPoint?.let {
                try {
                    MountPathCommand.mountPath(it, MountPathCommand.READ_ONLY)
                } catch (exception: ShellNotRunningException) {
                    if (BuildConfig.DEBUG) {
                        Log.e(TAG, "Failed to restore read-only mount: $it", exception)
                    }
                } catch (exception: ShellCommandInvalidException) {
                    if (BuildConfig.DEBUG) {
                        Log.e(TAG, "Failed to restore read-only mount: $it", exception)
                    }
                }
            }
        }
    }

    /**
     * Run specified shell command and filter the output lines where it contains filenames.
     *
     * Used by [com.amaze.filemanager.filesystem.root.ListFilesCommand].
     */
    @Throws(ShellNotRunningException::class, ShellCommandInvalidException::class)
    fun runShellCommandToListAllowPartialOutput(
        cmd: String,
        requiresRoot: Boolean = false,
        isStat: Boolean = false,
    ): List<String> {
        val selectedBackend = RootCommandExecutor.selectedBackend()
        val commandResult = RootCommandExecutor.run(cmd, requiresRoot, selectedBackend)
        val lines = commandResult.out
        if (hasRootCommandFailure(selectedBackend, commandResult.code)) {
            val usableLines =
                lines.filter { line ->
                    FileUtils.parseName(line, isStat) != null
                }
            if (usableLines.isEmpty()) {
                throw ShellCommandInvalidException(
                    "$cmd , error code - ${commandResult.code}",
                    commandResult.code,
                )
            }
            return usableLines
        }
        return lines
    }

    /**
     * Runs the command and stores output in a list using the selected root command backend.
     *
     * @param cmd the command
     * @return output lines from the command
     */
    @Throws(ShellNotRunningException::class, ShellCommandInvalidException::class)
    fun runShellCommandToList(
        cmd: String,
        requiresRoot: Boolean = false,
    ): List<String> {
        // callback being called on a background handler thread
        val selectedBackend = RootCommandExecutor.selectedBackend()
        val commandResult = RootCommandExecutor.run(cmd, requiresRoot, selectedBackend)
        if (hasRootCommandFailure(selectedBackend, commandResult.code)) {
            throw ShellCommandInvalidException(
                "$cmd , error code - ${commandResult.code}",
                commandResult.code,
            )
        }
        return commandResult.out
    }

    /**
     * Runs a command using the selected libsu or Shizuku backend.
     *
     * @param cmd the command
     * @param requiresRoot whether this operation requires UID 0 when using Shizuku
     */
    @Throws(ShellNotRunningException::class)
    fun runShellCommand(
        cmd: String,
        requiresRoot: Boolean = false,
    ): Result = RootCommandExecutor.run(cmd, requiresRoot)
}
