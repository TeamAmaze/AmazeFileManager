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

package com.amaze.filemanager.filesystem.hybridfile

import android.content.Context
import android.os.Build.VERSION_CODES.M
import android.os.Build.VERSION_CODES.P
import android.os.Build.VERSION_CODES.R
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.amaze.filemanager.application.AppConfig
import com.amaze.filemanager.fileoperations.filesystem.OpenMode
import com.amaze.filemanager.filesystem.HybridFile
import com.amaze.filemanager.shadows.ShadowMultiDex
import io.reactivex.plugins.RxJavaPlugins
import io.reactivex.schedulers.Schedulers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Ignore
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.math.BigInteger
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes

@RunWith(AndroidJUnit4::class)
@Config(shadows = [ShadowMultiDex::class], sdk = [M, P, R])
class SimpleFileTest {
    @Before
    fun runIoSchedulerSynchronously() {
        // Force the scheduler to run, needed for async hash functions
        RxJavaPlugins.setIoSchedulerHandler { Schedulers.trampoline() }
        RxJavaPlugins.setErrorHandler { }
    }

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `test properties`() {
        val size = 57
        val fileNameNoExtension = "first"
        val fileName = "$fileNameNoExtension.bin"
        val content = ByteArray(size)

        val context = ApplicationProvider.getApplicationContext<Context>()

        val parentFolder = tempFolder.newFolder()
        val rawFile = File(parentFolder, fileName)
        rawFile.writeBytes(content)
        val creationTime = System.currentTimeMillis()

        val md = MessageDigest.getInstance("MD5")
        val contentMd5 = BigInteger(1, md.digest(content)).toString(16).padStart(32, '0')

        val sha = MessageDigest.getInstance("SHA-256")
        val contentSha256 = BigInteger(1, sha.digest(content)).toString(16).padStart(32, '0')

        val file = HybridFile(OpenMode.FILE, rawFile.absolutePath)
        assertEquals(OpenMode.FILE, file.mode)
        assertTrue(file.isSimpleFile)
        assertEquals(rawFile.path, file.path)
        assert(abs(creationTime - file.lastModified()) <= 1.minutes.inWholeMilliseconds)
        assertEquals(size.toLong(), file.length(context))
        assertEquals(fileName, file.simpleName)
        assertEquals(fileName, file.getName(context))
        assertFalse(file.isCustomPath)
        assertEquals(parentFolder.path, file.getParent(context))
        assertFalse(file.isDirectory)
        assertFalse(file.isDirectory(context))
        assertEquals(0, file.folderSize())
        assertEquals(0, file.folderSize(context))
        assertTrue(file.exists())
        assertTrue(file.exists(context))
        assertEquals(fileNameNoExtension, file.getNameNoExtension(context))
        assertNotNull(file.generateLayoutElement(context, false)) // TODO actually test the contents

        lateinit var md5: String
        file.getMd5Checksum(context, { hash ->
            md5 = hash
            return@getMd5Checksum null
        })
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(contentMd5, md5)

        lateinit var sha256: String
        file.getSha256Checksum(context, { hash ->
            sha256 = hash
            return@getSha256Checksum null
        })
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(contentSha256, sha256)
    }

    // TODO test input and output streams

    @Test
    fun `test edit last modified time`() {
        val SIZE = 57
        val FILE_NAME = "first.bin"

        val parentFolder = tempFolder.newFolder()
        val rawFile = File(parentFolder, FILE_NAME)
        rawFile.writeBytes(ByteArray(SIZE))
        val creationTime = System.currentTimeMillis()

        val file = HybridFile(OpenMode.FILE, rawFile.absolutePath)

        val editTime = creationTime + 1.days.inWholeMilliseconds
        val success = file.setLastModified(editTime)
        assertTrue(success)
        assertEquals(editTime, file.lastModified())
        assertEquals(editTime, rawFile.lastModified())
    }

    @Test
    fun `test traditional delete`() {
        val SIZE = 57
        val FILE_NAME = "first.bin"

        val context = ApplicationProvider.getApplicationContext<Context>()

        val parentFolder = tempFolder.newFolder()
        val rawFile = File(parentFolder, FILE_NAME)
        rawFile.writeBytes(ByteArray(SIZE))

        val file = HybridFile(OpenMode.FILE, rawFile.absolutePath)

        val success = file.delete(context, false)
        assertTrue(success)
        assertFalse(file.exists())
        assertFalse(file.exists(context))
        assertFalse(file.exists(context))
        assertFalse(rawFile.exists())
    }

    @Test
    @Ignore("Test doesn't pass") // TODO
    fun `test bin delete restore`() {
        val SIZE = 57
        val FILE_NAME = "first.bin"

        val context = ApplicationProvider.getApplicationContext<Context>()

        val parentFolder = tempFolder.newFolder()
        val rawFile = File(parentFolder, FILE_NAME)
        rawFile.writeBytes(ByteArray(SIZE))

        val file = HybridFile(OpenMode.FILE, rawFile.absolutePath)

        val success = file.moveToBin(context)
        assertTrue(success)
        assertFalse(file.exists())
        assertFalse(file.exists(context))
        assertFalse(file.exists(context))
        assertFalse(rawFile.exists())

        file.restoreFromBin(context)
        assertTrue(file.exists())
        assertTrue(file.exists(context))
        assertTrue(file.exists(context))
        assertTrue(rawFile.exists())
    }

    @Test
    @Ignore("Test doesn't pass") // TODO
    fun `test permanent bin delete`() {
        val SIZE = 57
        val FILE_NAME = "first.bin"

        val context = ApplicationProvider.getApplicationContext<Context>()

        val parentFolder = tempFolder.newFolder()
        val rawFile = File(parentFolder, FILE_NAME)
        rawFile.writeBytes(ByteArray(SIZE))

        val file = HybridFile(OpenMode.FILE, rawFile.absolutePath)

        val success1 = file.moveToBin(context)
        assertTrue(success1)
        assertFalse(file.exists())
        assertFalse(file.exists(context))
        assertFalse(file.exists(context))
        assertFalse(rawFile.exists())

        val success2 = file.deletePermanentlyFromBin(context)
        assertTrue(success2)
        assertFalse(file.exists())
        assertFalse(file.exists(context))
        assertFalse(file.exists(context))
        assertFalse(rawFile.exists())
    }

    /**
     * Test [HybridFile.toTrashBinFile] includes nested file bytes in directory metadata.
     */
    @Test
    fun `test toTrashBinFile includes nested directory contents size`() {
        val directory = tempFolder.newFolder("folder with spaces あいうえお")
        File(directory, "first.bin").writeBytes(ByteArray(57))
        val nestedDirectory = File(directory, "nested").apply { mkdir() }
        File(nestedDirectory, "second.bin").writeBytes(ByteArray(4099))
        File(nestedDirectory, "empty").mkdir()

        val trashBinFile =
            HybridFile(OpenMode.FILE, directory.absolutePath)
                .toTrashBinFile(AppConfig.getInstance())

        assertEquals(4156L, trashBinFile.sizeBytes)
        assertTrue(trashBinFile.isDirectory)
        assertEquals(directory.name, trashBinFile.fileName)
        assertEquals(directory.absolutePath, trashBinFile.path)
    }

    /**
     * Test [HybridFile.toTrashBinFile] records zero bytes for an empty directory.
     */
    @Test
    fun `test toTrashBinFile of empty directory has zero size`() {
        val directory = tempFolder.newFolder("empty")

        val trashBinFile =
            HybridFile(OpenMode.FILE, directory.absolutePath)
                .toTrashBinFile(AppConfig.getInstance())

        assertEquals(0L, trashBinFile.sizeBytes)
        assertTrue(trashBinFile.isDirectory)
    }

    /**
     * Test [HybridFile.toTrashBinFile] preserves regular file size, name, path and type.
     */
    @Test
    fun `test toTrashBinFile preserves regular file metadata`() {
        val file = tempFolder.newFile("file with spaces あいうえお.bin")
        file.writeBytes(ByteArray(57))

        val trashBinFile =
            HybridFile(OpenMode.FILE, file.absolutePath)
                .toTrashBinFile(AppConfig.getInstance())

        assertEquals(57L, trashBinFile.sizeBytes)
        assertFalse(trashBinFile.isDirectory)
        assertEquals(file.name, trashBinFile.fileName)
        assertEquals(file.absolutePath, trashBinFile.path)
    }
}
