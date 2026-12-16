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

package com.amaze.filemanager.filesystem.root.shizuku

import android.content.ComponentName
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.RemoteException
import com.amaze.filemanager.fileoperations.exceptions.ShellNotRunningException
import com.topjohnwu.superuser.Shell
import rikka.shizuku.Shizuku
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Bridge immutable object connecting Amaze to Shizuku (https://shizuku.rikka.app/).
 */
object ShizukuRootRuntime {
    enum class Status {
        NOT_CONNECTED,
        NOT_RUNNING,
        REQUESTING_PERMISSION,
        PERMISSION_DENIED,
        CONNECTING,
        CONNECTED_ROOT,
        CONNECTED_SHELL,
        DISCONNECTED,
        UNSUPPORTED,
        CONNECTION_FAILED,
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val statusListeners = CopyOnWriteArraySet<(Status) -> Unit>()

    @Volatile private var currentStatus = Status.NOT_CONNECTED

    @Volatile private var commandService: IShizukuCommandService? = null

    @Volatile private var serviceUid: Int? = null
    private var listenersRegistered = false

    @Volatile private var serviceBinding = false

    private val binderReceivedListener =
        Shizuku.OnBinderReceivedListener {
            if (currentStatus == Status.NOT_RUNNING) setStatus(Status.NOT_CONNECTED)
        }
    private val binderDeadListener =
        Shizuku.OnBinderDeadListener {
            commandService = null
            serviceUid = null
            serviceBinding = false
            setStatus(Status.NOT_RUNNING)
        }
    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == REQUEST_PERMISSION_CODE) {
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    bindUserService()
                } else {
                    setStatus(Status.PERMISSION_DENIED)
                }
            }
        }

    private val userServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(
                com.amaze.filemanager.BuildConfig.APPLICATION_ID,
                ShizukuRootUserService::class.java.name,
            ),
        )
            .daemon(false)
            .processNameSuffix("root")
            .debuggable(com.amaze.filemanager.BuildConfig.DEBUG)
            .version(com.amaze.filemanager.BuildConfig.VERSION_CODE)
    }

    private val serviceConnection =
        object : ServiceConnection {
            override fun onServiceConnected(
                name: ComponentName,
                binder: IBinder,
            ) {
                if (!binder.isBinderAlive) {
                    commandService = null
                    serviceUid = null
                    serviceBinding = false
                    setStatus(Status.DISCONNECTED)
                    return
                }
                try {
                    val uid = Shizuku.getUid()
                    when (uid) {
                        ROOT_UID -> {
                            commandService = IShizukuCommandService.Stub.asInterface(binder)
                            serviceUid = uid
                            setStatus(Status.CONNECTED_ROOT)
                        }
                        SHELL_UID -> {
                            commandService = IShizukuCommandService.Stub.asInterface(binder)
                            serviceUid = uid
                            setStatus(Status.CONNECTED_SHELL)
                        }
                        else -> {
                            commandService = null
                            serviceUid = null
                            serviceBinding = false
                            setStatus(Status.CONNECTION_FAILED)
                        }
                    }
                } catch (_: IllegalStateException) {
                    commandService = null
                    serviceUid = null
                    serviceBinding = false
                    setStatus(Status.DISCONNECTED)
                }
            }

            override fun onServiceDisconnected(name: ComponentName) {
                commandService = null
                serviceUid = null
                serviceBinding = false
                setStatus(Status.DISCONNECTED)
            }
        }

    val status: Status
        get() = currentStatus

    /**
     * Register listener that listen to Shizuku status changes.
     *
     * Upon registering, also invokes the listener with current Shizuku status.
     */
    fun addStatusListener(listener: (Status) -> Unit) {
        statusListeners.add(listener)
        mainHandler.post { listener(currentStatus) }
    }

    /**
     * Remove registered specified listener.
     */
    fun removeStatusListener(listener: (Status) -> Unit) {
        statusListeners.remove(listener)
    }

    /**
     * Connect to Shizuku runtime.
     */
    fun connect() {
        registerListeners()
        if (Shizuku.isPreV11()) {
            setStatus(Status.UNSUPPORTED)
            return
        }
        if (!Shizuku.pingBinder()) {
            setStatus(Status.NOT_RUNNING)
            return
        }

        try {
            when {
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED -> bindUserService()
                Shizuku.shouldShowRequestPermissionRationale() -> setStatus(Status.PERMISSION_DENIED)
                else -> {
                    setStatus(Status.REQUESTING_PERMISSION)
                    Shizuku.requestPermission(REQUEST_PERMISSION_CODE)
                }
            }
        } catch (_: IllegalStateException) {
            setStatus(Status.NOT_RUNNING)
        } catch (_: SecurityException) {
            setStatus(Status.CONNECTION_FAILED)
        }
    }

    /**
     * Executes command via Shizuku.
     */
    @Throws(ShellNotRunningException::class)
    fun execute(
        command: String,
        requiresRoot: Boolean,
    ): Shell.Result {
        if (!Shizuku.pingBinder()) {
            commandService = null
            serviceUid = null
            serviceBinding = false
            setStatus(Status.NOT_RUNNING)
            throw ShellNotRunningException("Shizuku is not running. Connect Shizuku in Advanced settings.")
        }
        val service =
            commandService
                ?: throw ShellNotRunningException(
                    "Shizuku is not connected or authorized. Connect Shizuku in Advanced settings.",
                )
        val uid =
            serviceUid
                ?: throw ShellNotRunningException(
                    "Shizuku is not connected or authorized. Connect Shizuku in Advanced settings.",
                )
        ensureShizukuPrivilege(uid, requiresRoot)
        val output = ShizukuCommandOutput()
        val callback =
            object : IShizukuCommandCallback.Stub() {
                override fun onOutput(
                    stream: Int,
                    chunk: String,
                ) {
                    output.append(stream, chunk)
                }

                override fun onComplete(exitCode: Int) {
                    completedExitCode = exitCode
                }

                private var completedExitCode: Int = INCOMPLETE_EXIT_CODE

                fun getExitCode(): Int = completedExitCode
            }
        try {
            service.execute(command, callback)
        } catch (_: RemoteException) {
            commandService = null
            serviceUid = null
            serviceBinding = false
            setStatus(Status.DISCONNECTED)
            throw ShellNotRunningException("Shizuku command service disconnected.")
        }
        if (!service.asBinder().isBinderAlive) {
            commandService = null
            serviceUid = null
            serviceBinding = false
            setStatus(Status.DISCONNECTED)
            throw ShellNotRunningException("Shizuku command service disconnected.")
        }
        val exitCode = callback.getExitCode()
        if (exitCode == INCOMPLETE_EXIT_CODE) {
            throw ShellNotRunningException("Shizuku command did not return a result.")
        }
        return output.toShellResult(exitCode)
    }

    private fun registerListeners() {
        if (listenersRegistered) return
        synchronized(this) {
            if (listenersRegistered) return
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
            listenersRegistered = true
        }
    }

    private fun bindUserService() {
        if (serviceBinding) return
        serviceBinding = true
        setStatus(Status.CONNECTING)
        try {
            Shizuku.bindUserService(userServiceArgs, serviceConnection)
        } catch (exception: IllegalStateException) {
            serviceBinding = false
            setStatus(Status.CONNECTION_FAILED)
        } catch (exception: SecurityException) {
            serviceBinding = false
            setStatus(Status.CONNECTION_FAILED)
        }
    }

    private fun setStatus(status: Status) {
        currentStatus = status
        mainHandler.post { statusListeners.forEach { it(status) } }
    }

    private const val REQUEST_PERMISSION_CODE = 4107
    private const val ROOT_UID = 0
    private const val SHELL_UID = 2000
    private const val INCOMPLETE_EXIT_CODE = Int.MIN_VALUE
}
