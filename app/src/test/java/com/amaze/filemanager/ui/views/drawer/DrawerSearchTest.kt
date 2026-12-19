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

import android.content.Context
import android.view.View
import android.widget.EditText
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.amaze.filemanager.R
import com.amaze.filemanager.ui.activities.AbstractMainActivityTestBase
import com.amaze.filemanager.ui.activities.MainActivity
import com.amaze.filemanager.ui.fragments.preferencefragments.PreferencesConstants.PREFERENCE_RECENT_SEARCH_ITEMS
import com.google.android.material.chip.ChipGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Robolectric

/** Regression tests for search callbacks that outlive the file browser. */
class DrawerSearchTest : AbstractMainActivityTestBase() {
    /** FTP replaces the browser while the activity still owns the search widgets. */
    @Test
    fun switchingToFtpDismissesSearch() {
        checkDrawerDestination(R.string.ftp)
    }

    /** The apps list must also dismiss search before replacing the browser. */
    @Test
    fun switchingToAppsDismissesSearch() {
        checkDrawerDestination(R.string.apps)
    }

    private fun checkDrawerDestination(title: Int) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val previous = prefs.getString(PREFERENCE_RECENT_SEARCH_ITEMS, null)
        prefs.edit().putString(PREFERENCE_RECENT_SEARCH_ITEMS, """["time"]""").apply()
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        try {
            val drawer = activity.drawer
            drawer.refreshDrawer()
            val menu = requireNotNull(activity.findViewById<CustomNavigationView>(R.id.navigation)).menu
            val item = (0 until menu.size()).map { menu.getItem(it) }.first { it.title == activity.getString(title) }
            val overlay = requireNotNull(activity.findViewById<View>(R.id.search_view))
            val input = requireNotNull(activity.findViewById<EditText>(R.id.search_edit_text))
            val chips = requireNotNull(activity.findViewById<ChipGroup>(R.id.searchRecentItemsChipGroup))
            val recent = requireNotNull(chips.getChildAt(0))

            // Start in the visible state without waiting for the circular reveal animation.
            overlay.visibility = View.VISIBLE
            input.setText("ab")
            assertTrue(drawer.onNavigationItemSelected(item))
            drawer.onDrawerClosed()
            assertEquals(View.GONE, overlay.visibility)
            assertFalse(activity.appbar.searchView.isEnabled)
            assertEquals("", input.text.toString())

            activity.supportFragmentManager.executePendingTransactions()
            assertNull(activity.currentMainFragment)
            // Simulate a click delivered after the old file list has gone away.
            overlay.visibility = View.VISIBLE
            assertTrue(recent.performClick())
            assertEquals("", input.text.toString())
            overlay.visibility = View.GONE
        } finally {
            controller.pause().stop().destroy()
            prefs.edit().putString(PREFERENCE_RECENT_SEARCH_ITEMS, previous).apply()
        }
    }
}
