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

package com.amaze.filemanager.ui.views.drawer

import android.os.Build.VERSION_CODES.M
import android.os.Build.VERSION_CODES.P
import android.os.Build.VERSION_CODES.R
import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.amaze.filemanager.ui.activities.AbstractMainActivityTestBase
import com.amaze.filemanager.ui.activities.MainActivity
import com.amaze.filemanager.utils.DataUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [M, P, R])
class DrawerStateSaveTest : AbstractMainActivityTestBase() {
    /** A deleted path must not select the bookmark that inherits its menu ID. */
    @Test
    fun removingSelectedBookmarkFallsBackToParentWhenItsIdIsReused() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val drawer = controller.get().drawer
        val data = DataUtils.getInstance()
        val originalBooks = data.books
        val parent = "/storage/emulated/0/Media"
        val music = arrayOf("Music", "$parent/Music")
        val pictures = arrayOf("Pictures", "$parent/Pictures")
        try {
            data.books = arrayListOf(arrayOf("Media", parent), music, pictures)
            drawer.refreshDrawer()
            val parentId = requireNotNull(data.findLongestContainingDrawerItem(parent))
            drawer.selectCorrectDrawerItemForPath(music[1])
            val musicId = drawer.drawerSelectedItem
            assertNotEquals(parentId, musicId)

            data.books.remove(music)
            drawer.refreshDrawer()
            assertEquals(parentId, drawer.drawerSelectedItem)
            drawer.selectCorrectDrawerItemForPath("${music[1]}/Album")
            assertEquals(parentId, drawer.drawerSelectedItem)
            drawer.selectCorrectDrawerItemForPath(pictures[1])
            assertEquals(musicId, drawer.drawerSelectedItem)
        } finally {
            data.books = originalBooks
            drawer.refreshDrawer()
            controller.pause().stop().destroy()
        }
    }

    /** A pending drawer transaction must be dropped once the activity state is saved. */
    @Test
    fun drawerClosedAfterStateSaveDoesNotCommitPendingTransaction() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        val drawer = activity.drawer
        val pendingTransaction =
            Drawer::class.java.getDeclaredField("pending_fragmentTransaction")
        pendingTransaction.isAccessible = true
        pendingTransaction.set(drawer, activity.supportFragmentManager.beginTransaction())

        controller.saveInstanceState(Bundle())
        drawer.onDrawerClosed()

        assertNull(pendingTransaction.get(drawer))
        controller.pause().stop().destroy()
    }
}
