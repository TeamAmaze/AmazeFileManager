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

import android.os.Bundle
import android.os.Environment
import android.text.InputType
import androidx.preference.Preference
import androidx.preference.PreferenceManager
import androidx.preference.SwitchPreference
import com.afollestad.materialdialogs.MaterialDialog
import com.afollestad.materialdialogs.folderselector.FolderChooserDialog
import com.amaze.filemanager.R
import com.amaze.filemanager.application.AppConfig
import com.amaze.filemanager.filesystem.root.RootCommandBackend
import com.amaze.filemanager.filesystem.root.shizuku.ShizukuRootRuntime
import com.amaze.filemanager.ui.dialogs.OpenFileDialogFragment
import com.amaze.filemanager.ui.dialogs.OpenFolderInTerminalFragment
import com.amaze.trashbin.TrashBinConfig
import java.io.File

class BehaviorPrefsFragment : BasePrefsFragment(), FolderChooserDialog.FolderCallback {
    override val title = R.string.behavior

    private val shizukuStatusListener: (ShizukuRootRuntime.Status) -> Unit = ::updateShizukuStatus

    private val currentRootBackend: RootCommandBackend
        get() {
            val value =
                PreferenceManager.getDefaultSharedPreferences(AppConfig.getInstance())
                    .getString(
                        PreferencesConstants.PREFERENCE_ROOT_COMMAND_BACKEND,
                        PreferencesConstants.PREFERENCE_ROOT_COMMAND_BACKEND_DEFAULT,
                    )
            return RootCommandBackend.fromPreference(value)
        }

    private val rootExplorerPref: SwitchPreference?
        get() = findPreference(PreferencesConstants.PREFERENCE_ROOTMODE)

    private val connectShizukuPref: Preference?
        get() = findPreference(PreferencesConstants.PREFERENCE_SHIZUKU_CONNECT)

    override fun onCreatePreferences(
        savedInstanceState: Bundle?,
        rootKey: String?,
    ) {
        setPreferencesFromResource(R.xml.behavior_prefs, rootKey)

        findPreference<Preference>(PreferencesConstants.PREFERENCE_ROOT_COMMAND_BACKEND)
            ?.apply {
                isEnabled = rootExplorerPref?.isChecked == true
                summary =
                    if (currentRootBackend == RootCommandBackend.LIBSU) {
                        getString(R.string.root_command_backend_libsu)
                    } else {
                        getString(R.string.root_command_backend_shizuku)
                    }
                onPreferenceChangeListener =
                    Preference.OnPreferenceChangeListener { _, newValue ->
                        val newBackend = RootCommandBackend.fromPreference(newValue as String?)
                        summary =
                            if (newBackend == RootCommandBackend.LIBSU) {
                                getString(R.string.root_command_backend_libsu)
                            } else {
                                getString(R.string.root_command_backend_shizuku)
                            }
                        connectShizukuPref?.isEnabled = newBackend == RootCommandBackend.SHIZUKU
                        true
                    }
            }

        rootExplorerPref?.apply {
            onPreferenceChangeListener =
                Preference.OnPreferenceChangeListener { _, newValue ->
                    val isRootEnabled = newValue as Boolean
                    findPreference<Preference>(PreferencesConstants.PREFERENCE_ROOT_COMMAND_BACKEND)
                        ?.isEnabled = isRootEnabled
                    connectShizukuPref?.isEnabled =
                        isRootEnabled && currentRootBackend == RootCommandBackend.SHIZUKU
                    true
                }
        }

        connectShizukuPref?.apply {
            isEnabled = currentRootBackend == RootCommandBackend.SHIZUKU && rootExplorerPref?.isChecked == true
            onPreferenceClickListener =
                Preference.OnPreferenceClickListener {
                    ShizukuRootRuntime.connect()
                    true
                }
        }
        ShizukuRootRuntime.addStatusListener(shizukuStatusListener)

        findPreference<Preference>("clear_open_file")?.onPreferenceClickListener =
            Preference.OnPreferenceClickListener {
                OpenFileDialogFragment.clearPreferences(activity.prefs)
                OpenFolderInTerminalFragment.clearPreferences(activity.prefs)
                AppConfig.toast(getActivity(), activity.getString(R.string.done))
                true
            }

        findPreference<Preference>(PreferencesConstants.PREFERENCE_ZIP_EXTRACT_PATH)
            ?.onPreferenceClickListener =
            Preference.OnPreferenceClickListener {
                FolderChooserDialog.Builder(activity)
                    .tag(PreferencesConstants.PREFERENCE_ZIP_EXTRACT_PATH)
                    .goUpLabel(getString(R.string.folder_go_up_one_level))
                    .chooseButton(R.string.choose_folder)
                    .cancelButton(R.string.cancel)
                    .initialPath(
                        activity.prefs.getString(
                            PreferencesConstants.PREFERENCE_ZIP_EXTRACT_PATH,
                            Environment.getExternalStorageDirectory().path,
                        ),
                    )
                    .build()
                    .show(activity)
                true
            }
        findPreference<Preference>(PreferencesConstants.PREFERENCE_TRASH_BIN_RETENTION_NUM_OF_FILES)
            ?.onPreferenceClickListener =
            Preference.OnPreferenceClickListener {
                trashBinRetentionNumOfFiles()
                true
            }
        findPreference<Preference>(PreferencesConstants.PREFERENCE_TRASH_BIN_RETENTION_DAYS)
            ?.onPreferenceClickListener =
            Preference.OnPreferenceClickListener {
                trashBinRetentionDays()
                true
            }
        findPreference<Preference>(PreferencesConstants.PREFERENCE_TRASH_BIN_RETENTION_BYTES)
            ?.onPreferenceClickListener =
            Preference.OnPreferenceClickListener {
                trashBinRetentionBytes()
                true
            }
        findPreference<Preference>(PreferencesConstants.PREFERENCE_TRASH_BIN_CLEANUP_INTERVAL)
            ?.onPreferenceClickListener =
            Preference.OnPreferenceClickListener {
                trashBinCleanupInterval()
                true
            }
    }

    override fun onDestroy() {
        ShizukuRootRuntime.removeStatusListener(shizukuStatusListener)
        super.onDestroy()
    }

    private fun updateRootBackendSummary(currentRootBackend: RootCommandBackend) {
        findPreference<Preference>(PreferencesConstants.PREFERENCE_ROOT_COMMAND_BACKEND)
            ?.summary =
            if (currentRootBackend == RootCommandBackend.LIBSU) {
                getString(R.string.root_command_backend_libsu)
            } else {
                getString(R.string.root_command_backend_shizuku)
            }
    }

    private fun updateShizukuStatus(status: ShizukuRootRuntime.Status) {
        val statusMessage =
            when (status) {
                ShizukuRootRuntime.Status.NOT_CONNECTED -> R.string.shizuku_status_not_connected
                ShizukuRootRuntime.Status.NOT_RUNNING -> R.string.shizuku_status_not_running
                ShizukuRootRuntime.Status.REQUESTING_PERMISSION -> R.string.shizuku_status_requesting_permission
                ShizukuRootRuntime.Status.PERMISSION_DENIED -> R.string.shizuku_status_permission_denied
                ShizukuRootRuntime.Status.CONNECTING -> R.string.shizuku_status_connecting
                ShizukuRootRuntime.Status.CONNECTED_ROOT -> R.string.shizuku_status_connected_root
                ShizukuRootRuntime.Status.CONNECTED_SHELL -> R.string.shizuku_status_connected_shell
                ShizukuRootRuntime.Status.DISCONNECTED -> R.string.shizuku_status_disconnected
                ShizukuRootRuntime.Status.UNSUPPORTED -> R.string.shizuku_status_unsupported
                ShizukuRootRuntime.Status.CONNECTION_FAILED -> R.string.shizuku_status_connection_failed
            }
        findPreference<Preference>(PreferencesConstants.PREFERENCE_SHIZUKU_STATUS)
            ?.summary = getString(statusMessage)
        connectShizukuPref
            ?.isEnabled = currentRootBackend == RootCommandBackend.SHIZUKU
    }

    override fun onFolderSelection(
        dialog: FolderChooserDialog,
        folder: File,
    ) {
        // Just to be safe
        if (folder.exists() && folder.isDirectory) {
            // Write settings to preferences
            val e = activity.prefs.edit()
            e.putString(dialog.tag, folder.absolutePath)
            e.apply()
        }
        dialog.dismiss()
    }

    private fun trashBinRetentionNumOfFiles() {
        val dialogBuilder = MaterialDialog.Builder(activity)
        dialogBuilder.title(
            resources.getString(R.string.trash_bin_retention_num_of_files_title),
        )
        val sharedPrefs = PreferenceManager.getDefaultSharedPreferences(requireContext())
        val numOfFiles =
            sharedPrefs.getInt(
                PreferencesConstants.KEY_TRASH_BIN_RETENTION_NUM_OF_FILES,
                TrashBinConfig.RETENTION_NUM_OF_FILES,
            )
        dialogBuilder.inputType(InputType.TYPE_CLASS_NUMBER)
        dialogBuilder.input(
            "",
            "$numOfFiles",
            true,
        ) { _, _ -> }
        dialogBuilder.theme(
            activity.utilsProvider.appTheme.materialDialogTheme,
        )
        dialogBuilder.positiveText(resources.getString(R.string.ok))
        dialogBuilder.negativeText(resources.getString(R.string.cancel))
        dialogBuilder.neutralText(resources.getString(R.string.default_string))
        dialogBuilder.positiveColor(activity.accent)
        dialogBuilder.negativeColor(activity.accent)
        dialogBuilder.neutralColor(activity.accent)
        dialogBuilder.onPositive { dialog, _ ->
            val inputText = dialog.inputEditText?.text.toString()
            sharedPrefs.edit().putInt(
                PreferencesConstants.KEY_TRASH_BIN_RETENTION_NUM_OF_FILES,
                inputText.toInt(),
            ).apply()
        }
        dialogBuilder.onNeutral { _, _ ->
            sharedPrefs.edit().putInt(
                PreferencesConstants.KEY_TRASH_BIN_RETENTION_NUM_OF_FILES,
                TrashBinConfig.RETENTION_NUM_OF_FILES,
            ).apply()
        }
        dialogBuilder.onNegative { dialog, _ -> dialog.cancel() }
        dialogBuilder.build().show()
    }

    private fun trashBinRetentionDays() {
        val dialogBuilder = MaterialDialog.Builder(activity)
        dialogBuilder.title(
            resources.getString(R.string.trash_bin_retention_days_title),
        )
        val sharedPrefs = PreferenceManager.getDefaultSharedPreferences(requireContext())
        val days =
            sharedPrefs.getInt(
                PreferencesConstants.KEY_TRASH_BIN_RETENTION_DAYS,
                TrashBinConfig.RETENTION_DAYS_INFINITE,
            )
        dialogBuilder.inputType(InputType.TYPE_CLASS_NUMBER)
        dialogBuilder.input(
            "",
            "$days",
            true,
        ) { _, _ -> }
        dialogBuilder.theme(
            activity.utilsProvider.appTheme.materialDialogTheme,
        )
        dialogBuilder.positiveText(resources.getString(R.string.ok))
        dialogBuilder.negativeText(resources.getString(R.string.cancel))
        dialogBuilder.neutralText(resources.getString(R.string.default_string))
        dialogBuilder.positiveColor(activity.accent)
        dialogBuilder.negativeColor(activity.accent)
        dialogBuilder.neutralColor(activity.accent)
        dialogBuilder.onPositive { dialog, _ ->
            val inputText = dialog.inputEditText?.text.toString()
            sharedPrefs.edit().putInt(
                PreferencesConstants.KEY_TRASH_BIN_RETENTION_DAYS,
                inputText.toInt(),
            ).apply()
        }
        dialogBuilder.onNeutral { _, _ ->
            sharedPrefs.edit().putInt(
                PreferencesConstants.KEY_TRASH_BIN_RETENTION_DAYS,
                TrashBinConfig.RETENTION_DAYS_INFINITE,
            ).apply()
        }
        dialogBuilder.onNegative { dialog, _ -> dialog.cancel() }
        dialogBuilder.build().show()
    }

    private fun trashBinRetentionBytes() {
        val dialogBuilder = MaterialDialog.Builder(activity)
        dialogBuilder.title(
            resources.getString(R.string.trash_bin_retention_bytes_title),
        )
        val sharedPrefs = PreferenceManager.getDefaultSharedPreferences(requireContext())
        val bytes =
            sharedPrefs.getLong(
                PreferencesConstants.KEY_TRASH_BIN_RETENTION_BYTES,
                TrashBinConfig.RETENTION_BYTES_INFINITE,
            )
        dialogBuilder.inputType(InputType.TYPE_CLASS_NUMBER)
        dialogBuilder.input(
            "",
            "$bytes",
            true,
        ) { _, _ -> }
        dialogBuilder.theme(
            activity.utilsProvider.appTheme.materialDialogTheme,
        )
        dialogBuilder.positiveText(resources.getString(R.string.ok))
        dialogBuilder.negativeText(resources.getString(R.string.cancel))
        dialogBuilder.neutralText(resources.getString(R.string.default_string))
        dialogBuilder.positiveColor(activity.accent)
        dialogBuilder.negativeColor(activity.accent)
        dialogBuilder.neutralColor(activity.accent)
        dialogBuilder.onPositive { dialog, _ ->
            val inputText = dialog.inputEditText?.text.toString()
            sharedPrefs.edit().putLong(
                PreferencesConstants.KEY_TRASH_BIN_RETENTION_BYTES,
                inputText.toLong(),
            ).apply()
        }
        dialogBuilder.onNeutral { _, _ ->
            sharedPrefs.edit().putLong(
                PreferencesConstants.KEY_TRASH_BIN_RETENTION_BYTES,
                TrashBinConfig.RETENTION_BYTES_INFINITE,
            ).apply()
        }
        dialogBuilder.onNegative { dialog, _ -> dialog.cancel() }
        dialogBuilder.build().show()
    }

    private fun trashBinCleanupInterval() {
        val dialogBuilder = MaterialDialog.Builder(activity)
        dialogBuilder.title(
            resources.getString(R.string.trash_bin_cleanup_interval_title),
        )
        val sharedPrefs = PreferenceManager.getDefaultSharedPreferences(requireContext())
        val intervalHours =
            sharedPrefs.getInt(
                PreferencesConstants.KEY_TRASH_BIN_CLEANUP_INTERVAL_HOURS,
                TrashBinConfig.INTERVAL_CLEANUP_HOURS,
            )
        dialogBuilder.inputType(InputType.TYPE_CLASS_NUMBER)
        dialogBuilder.input(
            "",
            "$intervalHours",
            true,
        ) { _, _ -> }
        dialogBuilder.theme(
            activity.utilsProvider.appTheme.materialDialogTheme,
        )
        dialogBuilder.positiveText(resources.getString(R.string.ok))
        dialogBuilder.negativeText(resources.getString(R.string.cancel))
        dialogBuilder.neutralText(resources.getString(R.string.default_string))
        dialogBuilder.positiveColor(activity.accent)
        dialogBuilder.negativeColor(activity.accent)
        dialogBuilder.neutralColor(activity.accent)
        dialogBuilder.onPositive { dialog, _ ->
            val inputText = dialog.inputEditText?.text.toString()
            sharedPrefs.edit().putInt(
                PreferencesConstants.KEY_TRASH_BIN_CLEANUP_INTERVAL_HOURS,
                inputText.toInt(),
            ).apply()
        }
        dialogBuilder.onNeutral { _, _ ->
            sharedPrefs.edit().putInt(
                PreferencesConstants.KEY_TRASH_BIN_CLEANUP_INTERVAL_HOURS,
                TrashBinConfig.INTERVAL_CLEANUP_HOURS,
            ).apply()
        }
        dialogBuilder.onNegative { dialog, _ -> dialog.cancel() }
        dialogBuilder.build().show()
    }
}
