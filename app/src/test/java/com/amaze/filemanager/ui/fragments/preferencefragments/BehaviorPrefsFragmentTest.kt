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

package com.amaze.filemanager.ui.fragments.preferencefragments

import android.os.Build
import androidx.preference.Preference
import androidx.preference.PreferenceManager
import com.afollestad.materialdialogs.DialogAction
import com.afollestad.materialdialogs.MaterialDialog
import com.amaze.filemanager.shadows.ShadowMultiDex
import com.amaze.filemanager.shadows.jcifs.smb.ShadowSmbFile
import com.amaze.filemanager.test.ShadowPasswordUtil
import com.amaze.filemanager.ui.activities.PreferencesActivity
import com.amaze.filemanager.ui.activities.PreferencesActivityTestBase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLocaleManager
import org.robolectric.shadows.ShadowStorageManager

@Config(
    sdk = [
        Build.VERSION_CODES.M,
        Build.VERSION_CODES.N,
        Build.VERSION_CODES.P,
        Build.VERSION_CODES.R,
    ],
    shadows = [
        ShadowMultiDex::class,
        ShadowStorageManager::class,
        ShadowPasswordUtil::class,
        ShadowSmbFile::class,
        ShadowLocaleManager::class,
    ],
)
class BehaviorPrefsFragmentTest : PreferencesActivityTestBase() {
    /** Blank or overflowing numbers must not be accepted or crash the dialog. */
    @Test
    fun trashBinDialogsDisableOkForBlankInput() {
        doTestBehavior { activity, fragment ->
            val entries =
                listOf(
                    Triple(
                        PreferencesConstants.PREFERENCE_TRASH_BIN_RETENTION_NUM_OF_FILES,
                        PreferencesConstants.KEY_TRASH_BIN_RETENTION_NUM_OF_FILES,
                        false,
                    ),
                    Triple(
                        PreferencesConstants.PREFERENCE_TRASH_BIN_RETENTION_DAYS,
                        PreferencesConstants.KEY_TRASH_BIN_RETENTION_DAYS,
                        false,
                    ),
                    Triple(
                        PreferencesConstants.PREFERENCE_TRASH_BIN_RETENTION_BYTES,
                        PreferencesConstants.KEY_TRASH_BIN_RETENTION_BYTES,
                        true,
                    ),
                    Triple(
                        PreferencesConstants.PREFERENCE_TRASH_BIN_CLEANUP_INTERVAL,
                        PreferencesConstants.KEY_TRASH_BIN_CLEANUP_INTERVAL_HOURS,
                        false,
                    ),
                )
            val prefs = PreferenceManager.getDefaultSharedPreferences(activity)

            for ((preferenceKey, prefsKey, isLong) in entries) {
                fragment.findPreference<Preference>(preferenceKey)!!.performClick()
                val dialog = ShadowDialog.getLatestDialog() as MaterialDialog
                val input = dialog.inputEditText!!
                val ok = dialog.getActionButton(DialogAction.POSITIVE)

                input.setText("")
                assertFalse("$preferenceKey must disable OK on blank input", ok.isEnabled)

                input.setText("123456789012345678901234567890")
                assertFalse("$preferenceKey must disable OK on overflowing input", ok.isEnabled)

                input.setText("42")
                assertTrue("$preferenceKey must enable OK for a valid number", ok.isEnabled)
                ok.performClick()
                val saved = if (isLong) prefs.getLong(prefsKey, -1L) else prefs.getInt(prefsKey, -1).toLong()
                assertEquals("$preferenceKey must save a valid number", 42L, saved)

                // Submitting a blank value must neither crash nor overwrite the stored value.
                fragment.findPreference<Preference>(preferenceKey)!!.performClick()
                val secondDialog = ShadowDialog.getLatestDialog() as MaterialDialog
                secondDialog.inputEditText!!.setText("")
                secondDialog.getActionButton(DialogAction.POSITIVE).performClick()
                val afterBlank =
                    if (isLong) prefs.getLong(prefsKey, -1L) else prefs.getInt(prefsKey, -1).toLong()
                assertEquals("$preferenceKey must keep its value on blank submit", 42L, afterBlank)
                if (secondDialog.isShowing) {
                    secondDialog.dismiss()
                }
            }
        }
    }

    private fun doTestBehavior(test: (PreferencesActivity, BehaviorPrefsFragment) -> Unit) {
        doTestPreferenceFragment { activity, prefsFragment ->
            val behavior = prefsFragment.findPreference<Preference>("behavior")
            checkNotNull(behavior) { "behavior preference not found" }
            behavior.performClick()
            activity.supportFragmentManager.executePendingTransactions()
            val fragment =
                activity.supportFragmentManager.fragments
                    .filterIsInstance<BehaviorPrefsFragment>()
                    .first()
            test.invoke(activity, fragment)
        }
    }
}
