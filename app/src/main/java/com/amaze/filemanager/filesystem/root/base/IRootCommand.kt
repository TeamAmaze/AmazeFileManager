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

import com.amaze.filemanager.exceptions.ShellCommandInvalidException
import com.amaze.filemanager.fileoperations.exceptions.ShellNotRunningException
import com.topjohnwu.superuser.Shell.Result

open class IRootCommand {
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
