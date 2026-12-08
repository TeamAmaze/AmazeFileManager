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

package com.amaze.filemanager.filesystem.root

import com.amaze.filemanager.exceptions.ShellCommandInvalidException
import com.amaze.filemanager.fileoperations.exceptions.ShellNotRunningException
import com.amaze.filemanager.filesystem.RootHelper
import com.amaze.filemanager.filesystem.root.base.IRootCommand
import java.io.File

object ConcatenateFileCommand : IRootCommand() {
    /**
     * Concatenates (cat) file data to destination
     */
    @Throws(ShellNotRunningException::class, ShellCommandInvalidException::class)
    fun concatenateFile(
        sourceFile: File,
        destinationFile: File,
    ) {
        runShellCommandToListWithMountReadWrite(
            "cat \"${RootHelper.getCommandLineString(sourceFile.absolutePath)}\"" +
                " > \"${RootHelper.getCommandLineString(destinationFile.absolutePath)}\"",
            requireNotNull(destinationFile.parentFile).absolutePath,
        )
    }
}
