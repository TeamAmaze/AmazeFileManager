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

import androidx.preference.PreferenceManager
import com.amaze.filemanager.application.AppConfig
import com.amaze.filemanager.exceptions.ShellCommandInvalidException
import com.amaze.filemanager.fileoperations.exceptions.ShellNotRunningException
import com.amaze.filemanager.filesystem.root.RootCommandBackend
import com.amaze.filemanager.filesystem.root.shizuku.ShizukuRootRuntime
import com.amaze.filemanager.ui.fragments.preferencefragments.PreferencesConstants
import com.topjohnwu.superuser.Shell

internal fun hasRootCommandFailure(
    backend: RootCommandBackend,
    exitCode: Int,
): Boolean = exitCode in 1..127 || (backend == RootCommandBackend.SHIZUKU && exitCode != 0)

internal class RootCommandDispatcher(
    private val backend: () -> RootCommandBackend,
    private val libsuRunner: (String) -> Shell.Result,
    private val shizukuRunner: (String, Boolean) -> Shell.Result,
) {
    @Throws(ShellNotRunningException::class)
    fun run(
        command: String,
        requiresRoot: Boolean = false,
        selectedBackend: RootCommandBackend? = null,
    ): Shell.Result =
        when (selectedBackend ?: backend()) {
            RootCommandBackend.LIBSU -> libsuRunner(command)
            RootCommandBackend.SHIZUKU -> shizukuRunner(command, requiresRoot)
        }
}

internal object RootCommandExecutor {
    private val backend = {
        val value =
            PreferenceManager.getDefaultSharedPreferences(AppConfig.getInstance())
                .getString(
                    PreferencesConstants.PREFERENCE_ROOT_COMMAND_BACKEND,
                    PreferencesConstants.PREFERENCE_ROOT_COMMAND_BACKEND_DEFAULT,
                )
        RootCommandBackend.fromPreference(value)
    }

    private val dispatcher =
        RootCommandDispatcher(
            backend = backend,
            libsuRunner = { command ->
                if (!Shell.getShell().isRoot) {
                    throw ShellNotRunningException()
                }
                Shell.su(command).exec()
            },
            shizukuRunner = ShizukuRootRuntime::execute,
        )

    @Throws(ShellNotRunningException::class, ShellCommandInvalidException::class)
    fun run(
        command: String,
        requiresRoot: Boolean = false,
        selectedBackend: RootCommandBackend? = null,
    ): Shell.Result = dispatcher.run(command, requiresRoot, selectedBackend)

    fun selectedBackend(): RootCommandBackend = backend()
}
