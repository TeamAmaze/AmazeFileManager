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

import android.content.Context
import androidx.preference.PreferenceManager
import com.amaze.filemanager.application.AppConfig
import com.amaze.filemanager.database.SortHandler
import com.amaze.filemanager.database.UtilsHandler
import com.amaze.filemanager.ui.fragments.preferencefragments.PreferencesConstants.PREFERENCE_SORTBY_ONLY_THIS

/**
 * Keeps the settings Amaze remembers per folder path (grid/list view and the "Only this folder"
 * sort order) attached to a folder when it is renamed, instead of leaving them at the old path.
 */
object FolderSettings {
    /**
     * Moves the settings of the renamed folder at [oldPath], and of every folder below it, to the
     * matching path under [newPath]. Blocks on the database, so call it off the main thread.
     */
    @JvmStatic
    fun moveToRenamedPath(
        context: Context,
        oldPath: String,
        newPath: String,
    ) {
        val from = oldPath.removeSuffix("/")
        val to = newPath.removeSuffix("/")
        moveViewSettings(from, to)
        moveSortSettings(context, from, to)
    }

    private fun moveViewSettings(
        from: String,
        to: String,
    ) {
        val utilsHandler = AppConfig.getInstance().utilsHandler
        val dataUtils = DataUtils.getInstance()
        // the view the user picked this session is kept in memory first
        dataUtils.movePathInGridOrList(from, to)
        listOf(
            Triple(UtilsHandler.Operation.GRID, DataUtils.GRID, utilsHandler.gridViewList),
            Triple(UtilsHandler.Operation.LIST, DataUtils.LIST, utilsHandler.listViewList),
        ).forEach { (operation, layout, paths) ->
            paths.mapNotNull { path -> path.rebase(from, to)?.let { path to it } }
                .forEach { (path, moved) ->
                    utilsHandler.moveViewPath(operation, path, moved)
                    dataUtils.removePathFromGridOrList(path)
                    dataUtils.setPathAsGridOrList(moved, layout)
                }
        }
    }

    private fun moveSortSettings(
        context: Context,
        from: String,
        to: String,
    ) {
        val preferences = PreferenceManager.getDefaultSharedPreferences(context)
        val onlyThisFolder =
            preferences.getStringSet(PREFERENCE_SORTBY_ONLY_THIS, emptySet()).orEmpty()
        val moves = onlyThisFolder.mapNotNull { path -> path.rebase(from, to)?.let { path to it } }
        if (moves.isEmpty()) return

        val sortHandler = SortHandler.getInstance()
        moves.forEach { (path, moved) -> sortHandler.moveEntry(path, moved) }
        preferences.edit()
            .putStringSet(PREFERENCE_SORTBY_ONLY_THIS, onlyThisFolder - moves.map { it.first }.toSet() + moves.map { it.second })
            .apply()
    }

    /** Returns this path as it is after [from] was renamed to [to], or null if it is not below it. */
    private fun String.rebase(
        from: String,
        to: String,
    ): String? =
        when {
            this == from -> to
            startsWith("$from/") -> to + substring(from.length)
            else -> null
        }
}
