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

package com.amaze.filemanager.adapters

import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import com.amaze.filemanager.R
import com.amaze.filemanager.fileoperations.filesystem.OpenMode
import com.amaze.filemanager.filesystem.HybridFile
import com.amaze.filemanager.ui.activities.AbstractMainActivityTestBase
import com.amaze.filemanager.ui.activities.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.robolectric.shadows.ShadowLooper

/**
 * Tests that [RecyclerAdapter.setItems] keeps the selection state of [MainActivity] in sync with
 * the freshly built list, which has every item unchecked.
 */
class RecyclerAdapterSelectionReloadTest : AbstractMainActivityTestBase() {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    /**
     * A folder reload (for example when another app creates a file in the folder) unchecks every
     * item. The selection action mode must not stay open with nothing selected, otherwise tapping
     * delete passes an empty list to the delete dialog.
     */
    @Test
    fun reloadingTheListClosesTheActionModeWhenItClearsTheSelection() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            ShadowLooper.idleMainLooper()
            scenario.onActivity { activity: MainActivity ->
                val fragment = requireNotNull(activity.currentMainFragment)
                val adapter = requireNotNull(fragment.adapter)
                val listView = fragment.requireView().findViewById<RecyclerView>(R.id.listView)

                val elements =
                    listOf("a.txt", "b.txt").map { name ->
                        val file = temporaryFolder.newFile(name).apply { writeText(name) }
                        HybridFile(OpenMode.FILE, file.path).generateLayoutElement(activity, false)
                    }
                adapter.setItems(listView, elements)

                val selectable =
                    requireNotNull(adapter.itemsDigested).indexOfFirst {
                        it.checked == RecyclerAdapter.ListItem.NOT_CHECKED
                    }
                adapter.toggleChecked(selectable, null)
                adapter.invalidateActionMode()
                assertTrue(activity.listItemSelected)
                assertNotNull(activity.actionModeHelper.actionMode)
                assertEquals(1, adapter.checkedItems.size)

                adapter.setItems(listView, elements)

                assertEquals(0, adapter.checkedItems.size)
                assertFalse(
                    "action mode must close when a reload clears the selection",
                    activity.listItemSelected,
                )
                assertNull(activity.actionModeHelper.actionMode)
            }
        }
    }
}
