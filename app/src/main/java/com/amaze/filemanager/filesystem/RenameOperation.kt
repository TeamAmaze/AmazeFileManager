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

package com.amaze.filemanager.filesystem

import android.content.Context
import android.os.Build
import com.amaze.filemanager.fileoperations.exceptions.ShellNotRunningException
import com.amaze.filemanager.filesystem.MakeDirectoryOperation.mkdir
import com.amaze.filemanager.filesystem.root.RenameFileCommand.renameFile
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.security.MessageDigest

object RenameOperation {
    private val LOG: Logger = LoggerFactory.getLogger(RenameOperation::class.java)

    /**
     * Copy a file. The target file may even be on external SD card for Kitkat.
     *
     * @param source The source file
     * @param target The target file
     * @return true only if the target holds the same content as the source.
     */
    @JvmStatic
    private fun copyFile(
        source: File,
        target: File,
        context: Context,
    ): Boolean =
        try {
            FileInputStream(source).use { input ->
                openOutputStream(target, context).use { output -> input.copyTo(output) }
            }
            hasSameContent(source, target)
        } catch (e: IOException) {
            LOG.error("Error when copying file while renaming", e)
            false
        } catch (e: SecurityException) {
            LOG.error("No permission to copy file while renaming", e)
            false
        }

    @Throws(IOException::class)
    private fun openOutputStream(
        target: File,
        context: Context,
    ): OutputStream {
        // First try the normal way
        if (FileProperties.isWritable(target)) {
            return FileOutputStream(target)
        }
        val uri =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                // Storage Access Framework
                ExternalSdCardOperation.getDocumentFile(target, false, context)?.uri
            } else {
                // Workaround for Kitkat ext SD card
                MediaStoreHack.getUriFromFile(target.absolutePath, context)
            }
        return uri?.let { context.contentResolver.openOutputStream(it) }
            ?: throw IOException("Couldn't open the target file")
    }

    @Throws(IOException::class)
    private fun hasSameContent(
        source: File,
        target: File,
    ): Boolean = source.length() == target.length() && sha256(source).contentEquals(sha256(target))

    @Throws(IOException::class)
    private fun sha256(file: File): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        file.forEachBlock { buffer, bytesRead -> digest.update(buffer, 0, bytesRead) }
        return digest.digest()
    }

    @JvmStatic
    @Throws(ShellNotRunningException::class)
    private fun rename(
        f: File,
        name: String,
        root: Boolean,
    ): Boolean {
        val parentName = f.parent ?: return false
        val parentFile = f.parentFile ?: return false

        val newPath = "$parentName/$name"
        if (parentFile.canWrite()) {
            return f.renameTo(File(newPath))
        } else if (root) {
            renameFile(f.path, newPath)
            return true
        }
        return false
    }

    /**
     * Rename a file or a folder.
     *
     * The source is only deleted once all of its content is verified to be in the target. If
     * that fails, the source is left untouched and the incomplete target is removed.
     *
     * @param source The source file or folder.
     * @param target The target file or folder.
     * @return true if the renaming was successful.
     */
    @JvmStatic
    @Throws(ShellNotRunningException::class)
    fun renameFolder(
        source: File,
        target: File,
        context: Context,
    ): Boolean {
        // First try the normal rename.
        if (rename(source, target.name, false)) {
            return true
        }
        if (target.exists()) {
            return false
        }

        // Try the Storage Access Framework if it is just a rename within the same parent folder.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP &&
            source.parent == target.parent &&
            ExternalSdCardOperation.isOnExtSdCard(source, context)
        ) {
            val document = ExternalSdCardOperation.getDocumentFile(source, true, context)
            document ?: return false
            if (document.renameTo(target.name)) {
                return true
            }
            // renameTo() may return false even when the rename is successful.
            if (target.exists()) {
                return !source.exists()
            }
        }

        // Try the manual way, moving files individually.
        return if (source.isDirectory) {
            moveFolderContent(source, target, context)
        } else {
            moveFile(source, target, context)
        }
    }

    private fun moveFile(
        source: File,
        target: File,
        context: Context,
    ): Boolean {
        if (!copyFile(source, target, context)) {
            DeleteOperation.deleteFile(target, context)
            return false
        }
        DeleteOperation.deleteFile(source, context)
        if (source.exists()) {
            // Don't leave two copies behind
            DeleteOperation.deleteFile(target, context)
            return false
        }
        return true
    }

    private fun moveFolderContent(
        source: File,
        target: File,
        context: Context,
    ): Boolean {
        val sourceFiles = source.listFiles() ?: return false
        if (!mkdir(target, context)) {
            return false
        }
        if (!sourceFiles.all { copyFile(it, File(target, it.name), context) }) {
            DeleteOperation.deleteFile(target, context)
            return false
        }
        // Only after successfully copying all files, delete files on source folder.
        val areFilesMoved = sourceFiles.all { DeleteOperation.deleteFile(it, context) }
        // Unlike DeleteOperation, this only succeeds when the folder is really empty
        return source.delete() && areFilesMoved
    }
}
