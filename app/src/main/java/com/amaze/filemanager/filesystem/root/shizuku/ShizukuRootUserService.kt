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

import android.os.Build
import android.os.RemoteException
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicReference

class ShizukuRootUserService : IShizukuCommandService.Stub() {
    override fun execute(
        command: String,
        callback: IShizukuCommandCallback,
    ) {
        val process =
            try {
                ProcessBuilder(SHELL_PATH, "-c", command).start()
            } catch (exception: IOException) {
                throw RemoteException("Unable to start the Shizuku command: ${exception.message}")
            }

        val callbackFailure = AtomicReference<RemoteException?>()
        val outputFailure = AtomicReference<IOException?>()
        val stdoutReader =
            createOutputReader(
                process.inputStream,
                SHIZUKU_COMMAND_STDOUT,
                callback,
                process,
                callbackFailure,
                outputFailure,
            )
        val stderrReader =
            createOutputReader(
                process.errorStream,
                SHIZUKU_COMMAND_STDERR,
                callback,
                process,
                callbackFailure,
                outputFailure,
            )
        stdoutReader.start()
        stderrReader.start()

        val exitCode =
            try {
                process.waitFor()
            } catch (exception: InterruptedException) {
                destroyProcessCompat(process)
                Thread.currentThread().interrupt()
                throw RemoteException("Shizuku command was interrupted: ${exception.message}")
            }
        joinOutputReader(stdoutReader, process)
        joinOutputReader(stderrReader, process)

        callbackFailure.get()?.let { throw it }
        outputFailure.get()?.let {
            throw RemoteException("Unable to read command output: ${it.message}")
        }
        callback.onComplete(exitCode)
    }

    override fun destroy() {
        System.exit(0)
    }

    @Suppress("LongParameterList")
    private fun createOutputReader(
        inputStream: InputStream,
        stream: Int,
        callback: IShizukuCommandCallback,
        process: Process,
        callbackFailure: AtomicReference<RemoteException?>,
        outputFailure: AtomicReference<IOException?>,
    ): Thread =
        Thread(
            {
                try {
                    InputStreamReader(inputStream, StandardCharsets.UTF_8).use { reader ->
                        val buffer = CharArray(OUTPUT_CHUNK_SIZE)
                        while (true) {
                            val count = reader.read(buffer)
                            if (count < 0) break
                            if (callbackFailure.get() == null) {
                                try {
                                    callback.onOutput(stream, String(buffer, 0, count))
                                } catch (exception: RemoteException) {
                                    callbackFailure.compareAndSet(null, exception)
                                    destroyProcessCompat(process)
                                }
                            }
                        }
                    }
                } catch (exception: IOException) {
                    outputFailure.compareAndSet(null, exception)
                    destroyProcessCompat(process)
                }
            },
            "shizuku-command-output-$stream",
        )

    private fun joinOutputReader(
        reader: Thread,
        process: Process,
    ) {
        try {
            reader.join()
        } catch (exception: InterruptedException) {
            destroyProcessCompat(process)
            Thread.currentThread().interrupt()
            throw RemoteException("Shizuku command output was interrupted: ${exception.message}")
        }
    }

    private fun destroyProcessCompat(process: Process) =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            process.destroyForcibly()
        } else {
            process.destroy()
        }

    companion object {
        private const val SHELL_PATH = "/system/bin/sh"
        private const val OUTPUT_CHUNK_SIZE = 8 * 1024
    }
}
