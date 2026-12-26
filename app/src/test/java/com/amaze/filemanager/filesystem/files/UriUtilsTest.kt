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

package com.amaze.filemanager.filesystem.files

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Build.VERSION_CODES.M
import android.os.Build.VERSION_CODES.P
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.amaze.filemanager.shadows.ShadowMultiDex
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.unmockkAll
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment
import java.io.File

/**
 * Robolectric tests for [fromUri].
 *
 * [fromUri] resolves a file-system path from the various `content://` and `file://` URIs that
 * Android apps can send to Amaze. These tests exercise each provider-specific branch:
 * `ExternalStorageProvider`, `DownloadsProvider`, `MediaProvider`, Google Photos, and the
 * `content://`/`file://` fallbacks.
 *
 * [ContentResolver] is mocked with MockK so the tests are independent of Robolectric's
 * in-process MediaStore/Downloads provider support, while [Environment] and [File] use
 * Robolectric's temporary external storage directory so existence checks are real.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [M, P, Build.VERSION_CODES.R], shadows = [ShadowMultiDex::class])
class UriUtilsTest {
    companion object {
        private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"
        private const val DOWNLOADS_AUTHORITY = "com.android.providers.downloads.documents"
        private const val MEDIA_AUTHORITY = "com.android.providers.media.documents"
        private const val GOOGLE_PHOTOS_AUTHORITY = "com.google.android.apps.photos.content"
    }

    /**
     * Setup before tests.
     */
    @Before
    fun setUp() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
    }

    /**
     * After test clean up.
     */
    @After
    fun tearDown() {
        unmockkAll()
    }

    // -------------------------------------------------------------------------
    // Plain file:// and content:// URIs
    // -------------------------------------------------------------------------

    /**
     * A `file://` URI needs no provider lookup: [fromUri] must return its path verbatim.
     */
    @Test
    fun testFromUriFileSchemeReturnsPath() {
        val path = "/storage/emulated/0/Download/report.pdf"

        val result = fromUri(Uri.parse("file://$path"), mockContext())

        assertEquals(path, result)
    }

    /**
     * Google Photos URIs expose the photo id as the last path segment, which is the path
     * [fromUri] must return.
     */
    @Test
    fun testFromUriGooglePhotosContentUriReturnsLastPathSegment() {
        val uri = Uri.parse("content://$GOOGLE_PHOTOS_AUTHORITY/0/123456")

        val result = fromUri(uri, mockContext())

        assertEquals("123456", result)
    }

    /**
     * A generic `content://` URI must resolve to the `_data` column returned by
     * [ContentResolver.query].
     */
    @Test
    fun testFromUriContentUriReturnsDataColumnPath() {
        val expected = "/storage/emulated/0/Pictures/cat.jpg"
        val resolver = resolverReturning(cursorWithColumn(MediaStore.Files.FileColumns.DATA, expected))
        val uri = Uri.parse("content://com.example.provider/image/1")

        val result = fromUri(uri, contextWithResolver(resolver))

        assertEquals(expected, result)
    }

    /**
     * When the provider cursor has no `_data` column, [fromUri] must fall through to the
     * URI-path checks and return `null` because the path does not exist.
     */
    @Test
    fun testFromUriContentUriReturnsNullWhenDataColumnMissingAndPathDoesNotExist() {
        val resolver = resolverReturning(cursorWithoutDataColumn())
        val uri = Uri.parse("content://com.example.provider/image/uriutils-missing.jpg")

        val result = fromUri(uri, contextWithResolver(resolver))

        assertNull(result)
    }

    /**
     * When the provider cannot supply a path but the URI path is itself an existing file,
     * [fromUri] must return that URI path.
     */
    @Test
    fun testFromUriContentUriFallsBackToExistingUriPath() {
        val file = File.createTempFile("uriutils-", ".txt")
        try {
            file.writeText("content")
            val uri = Uri.parse("content://com.example.provider${file.absolutePath}")
            val resolver = resolverReturning(null)

            val result = fromUri(uri, contextWithResolver(resolver))

            assertEquals(file.absolutePath, result)
        } finally {
            file.delete()
        }
    }

    /**
     * When the URI path contains a known storage prefix but the reconstructed path does not
     * exist, [fromUri] must return `null`.
     */
    @Test
    fun testFromUriContentUriReturnsNullWhenStoragePathInUriDoesNotExist() {
        val uri = Uri.parse("content://com.example.provider/external_files/uriutils-missing.txt")

        val result = fromUri(uri, contextWithResolver(resolverReturning(null)))

        assertNull(result)
    }

    /**
     * Schemes other than `content` and `file` are not resolvable.
     */
    @Test
    fun testFromUriUnknownSchemeReturnsNull() {
        val result = fromUri(Uri.parse("https://example.com/report.pdf"), mockContext())

        assertNull(result)
    }

    // -------------------------------------------------------------------------
    // ExternalStorageProvider
    // -------------------------------------------------------------------------

    /**
     * For a `primary:` external-storage document whose file exists, [fromUri] must return the
     * full path under [Environment.getExternalStorageDirectory].
     */
    @Test
    fun testFromUriExternalStoragePrimaryReturnsExistingPath() {
        val relativePath = "Download/uriutils-primary.txt"
        val expected = createExternalStorageFile(relativePath)
        val uri = DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE_AUTHORITY, "primary:$relativePath")

        val result = fromUri(uri, mockContext())

        assertEquals(expected.absolutePath, result)
    }

    /**
     * A document id without a colon is malformed for this provider. It must resolve to `null`
     * instead of throwing an [IndexOutOfBoundsException].
     */
    @Test
    fun testFromUriExternalStorageMalformedDocumentIdReturnsNull() {
        val uri = DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE_AUTHORITY, "primary")

        val result = fromUri(uri, mockContext())

        assertNull(result)
    }

    /**
     * A URI with the external-storage authority but without the document path is not a valid
     * document URI. [DocumentsContract.getDocumentId] rejects it, and [fromUri] must resolve it
     * to `null` instead of letting the exception escape.
     */
    @Test
    fun testFromUriExternalStorageNonDocumentUriReturnsNull() {
        val uri = Uri.parse("content://$EXTERNAL_STORAGE_AUTHORITY/primary")

        val result = fromUri(uri, mockContext())

        assertNull(result)
    }

    /**
     * Colons are valid in file names. Parsing the document id at the first colon must preserve
     * the rest of the path instead of truncating it.
     */
    @Test
    fun testFromUriExternalStoragePathWithColonReturnsFullPath() {
        val relativePath = "Download/uriutils:colon.txt"
        val expected = createExternalStorageFile(relativePath)
        val uri = DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE_AUTHORITY, "primary:$relativePath")

        val result = fromUri(uri, mockContext())

        assertEquals(expected.absolutePath, result)
    }

    /**
     * The root document id is `primary:` with an empty path component. It must resolve to the
     * external-storage root.
     */
    @Test
    fun testFromUriExternalStorageRootDocumentIdReturnsStorageRoot() {
        val uri = DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE_AUTHORITY, "primary:")
        val expected = Environment.getExternalStorageDirectory().toString() + File.separator

        val result = fromUri(uri, mockContext())

        assertEquals(expected, result)
    }

    /**
     * A `primary:` document that does not exist on disk must resolve to `null` rather than a
     * non-existent path.
     */
    @Test
    fun testFromUriExternalStoragePrimaryReturnsNullWhenFileDoesNotExist() {
        val uri =
            DocumentsContract.buildDocumentUri(
                EXTERNAL_STORAGE_AUTHORITY,
                "primary:Download/uriutils-missing.txt",
            )

        val result = fromUri(uri, mockContext())

        assertNull(result)
    }

    /**
     * The `home:` external-storage type also requires the resulting file to exist.
     */
    @Test
    fun testFromUriExternalStorageHomeReturnsNullWhenFileDoesNotExist() {
        val uri =
            DocumentsContract.buildDocumentUri(
                EXTERNAL_STORAGE_AUTHORITY,
                "home:Documents/uriutils-missing.txt",
            )

        val result = fromUri(uri, mockContext())

        assertNull(result)
    }

    /**
     * Removable volumes are addressed by their volume id. When the reconstructed
     * `/storage/<volume-id>/...` path does not exist, [fromUri] must return `null`.
     */
    @Test
    fun testFromUriExternalStorageRemovableVolumeReturnsNullWhenFileDoesNotExist() {
        val uri =
            DocumentsContract.buildDocumentUri(
                EXTERNAL_STORAGE_AUTHORITY,
                "1234-5678:Download/uriutils-missing.txt",
            )

        val result = fromUri(uri, mockContext())

        assertNull(result)
    }

    // -------------------------------------------------------------------------
    // DownloadsProvider
    // -------------------------------------------------------------------------

    /**
     * For a downloads document, the display name returned by the provider must be mapped to
     * `<external storage>/Download/<display name>`.
     */
    @Test
    fun testFromUriDownloadsDocumentReturnsDisplayNamePath() {
        val fileName = "uriutils-report.pdf"
        val resolver =
            resolverAnswering { projection ->
                if (projection?.contentEquals(arrayOf(MediaStore.MediaColumns.DISPLAY_NAME)) == true) {
                    cursorWithColumn(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                } else {
                    null
                }
            }
        val uri = DocumentsContract.buildDocumentUri(DOWNLOADS_AUTHORITY, "42")
        val expected = Environment.getExternalStorageDirectory().toString() + "/Download/$fileName"

        val result = fromUri(uri, contextWithResolver(resolver))

        assertEquals(expected, result)
    }

    /**
     * A `raw:` downloads id already contains the real path, so [fromUri] must strip the
     * `raw:` prefix and return it directly.
     */
    @Test
    fun testFromUriDownloadsDocumentRawIdReturnsPath() {
        val uri = DocumentsContract.buildDocumentUri(DOWNLOADS_AUTHORITY, "raw:/tmp/uriutils-report.pdf")

        val result = fromUri(uri, contextWithResolver(resolverReturning(null)))

        assertEquals("/tmp/uriutils-report.pdf", result)
    }

    /**
     * A numeric downloads id must be resolved through the
     * `content://downloads/public_downloads` provider.
     */
    @Test
    fun testFromUriDownloadsDocumentNumericIdReturnsDataColumnPath() {
        val expected = "/storage/emulated/0/Download/uriutils-report.pdf"
        val queriedUris = mutableListOf<Uri>()
        val resolver =
            mockk<ContentResolver>().also { resolver ->
                every {
                    resolver.query(
                        any<Uri>(),
                        any(),
                        any(),
                        any(),
                        any(),
                    )
                } answers {
                    val projection = secondArg<Array<String>>()
                    queriedUris.add(firstArg())
                    when {
                        projection?.contentEquals(
                            arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
                        ) == true -> null
                        projection?.contentEquals(
                            arrayOf(MediaStore.Files.FileColumns.DATA),
                        ) == true -> cursorWithColumn(MediaStore.Files.FileColumns.DATA, expected)
                        else -> null
                    }
                }
            }
        val uri = DocumentsContract.buildDocumentUri(DOWNLOADS_AUTHORITY, "42")

        val result = fromUri(uri, contextWithResolver(resolver))

        assertEquals(expected, result)
        assertEquals(
            ContentUris.withAppendedId(Uri.parse("content://downloads/public_downloads"), 42L),
            queriedUris.last(),
        )
    }

    /**
     * A numeric downloads id whose provider lookup yields no path must resolve to `null`.
     */
    @Test
    fun testFromUriDownloadsDocumentNumericIdReturnsNullWhenDataColumnMissing() {
        val resolver =
            resolverAnswering { projection ->
                if (projection?.contentEquals(arrayOf(MediaStore.Files.FileColumns.DATA)) == true) {
                    cursorWithoutDataColumn()
                } else {
                    null
                }
            }
        val uri = DocumentsContract.buildDocumentUri(DOWNLOADS_AUTHORITY, "42")

        val result = fromUri(uri, contextWithResolver(resolver))

        assertNull(result)
    }

    /**
     * Android 8 and 9 use non-numeric downloads ids. When the provider cannot resolve them,
     * [fromUri] falls back to the URI path.
     */
    @Test
    fun testFromUriDownloadsDocumentNonNumericIdFallsBackToUriPath() {
        val uri = DocumentsContract.buildDocumentUri(DOWNLOADS_AUTHORITY, "not-a-number")

        val result = fromUri(uri, contextWithResolver(resolverReturning(null)))

        assertEquals("/document/not-a-number", result)
    }

    /**
     * URIs carrying the downloads authority but not shaped as document URIs must resolve to
     * `null` instead of letting the [IllegalArgumentException] thrown by
     * [DocumentsContract.getDocumentId] escape.
     */
    @Test
    fun testFromUriDownloadsNonDocumentUriReturnsNull() {
        val nonDocumentUris =
            listOf(
                "content://$DOWNLOADS_AUTHORITY",
                "content://$DOWNLOADS_AUTHORITY/42",
                "content://$DOWNLOADS_AUTHORITY/document/42/extra",
            )

        nonDocumentUris.forEach { uriString ->
            val result =
                fromUri(Uri.parse(uriString), contextWithResolver(resolverReturning(null)))

            assertNull("Expected null for non-document URI $uriString", result)
        }
    }

    // -------------------------------------------------------------------------
    // MediaProvider
    // -------------------------------------------------------------------------

    /**
     * Each known media document type must be looked up in its own collection, using the
     * document id as the `_id` selection argument.
     */
    @Test
    fun testFromUriMediaDocumentKnownTypesQueryMatchingCollections() {
        val expected = "/storage/emulated/0/DCIM/cat.jpg"
        val collectionsByType =
            mapOf(
                "image" to MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                "video" to MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                "audio" to MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                "document" to MediaStore.Files.getContentUri("external"),
            )

        collectionsByType.forEach { (type, collection) ->
            var queriedUri: Uri? = null
            var selection: String? = null
            var selectionArgs: Array<String>? = null
            val resolver =
                mockk<ContentResolver>().also { resolver ->
                    every {
                        resolver.query(
                            any<Uri>(),
                            any(),
                            any(),
                            any(),
                            any(),
                        )
                    } answers {
                        queriedUri = firstArg()
                        selection = thirdArg()
                        selectionArgs = arg<Array<String>>(3)
                        cursorWithColumn(MediaStore.Files.FileColumns.DATA, expected)
                    }
                }
            val uri = DocumentsContract.buildDocumentUri(MEDIA_AUTHORITY, "$type:42")

            val result = fromUri(uri, contextWithResolver(resolver))

            assertEquals("$type should resolve to the provider path", expected, result)
            assertEquals("$type should query $collection", collection, queriedUri)
            assertEquals("$type should select by id", "_id=?", selection)
            assertArrayEquals(arrayOf("42"), selectionArgs)
        }
    }

    /**
     * A media document id without a colon is malformed. It must resolve to `null` instead of
     * throwing an [IndexOutOfBoundsException].
     */
    @Test
    fun testFromUriMediaDocumentMalformedDocumentIdReturnsNull() {
        val uri = DocumentsContract.buildDocumentUri(MEDIA_AUTHORITY, "image")

        val result = fromUri(uri, mockContext())

        assertNull(result)
    }

    /**
     * An unknown media document type has no dedicated collection, so [fromUri] must query the
     * original URI instead.
     */
    @Test
    fun testFromUriMediaDocumentUnknownTypeQueriesOriginalUri() {
        val expected = "/storage/emulated/0/Documents/report.pdf"
        var queriedUri: Uri? = null
        val resolver =
            mockk<ContentResolver>().also { resolver ->
                every {
                    resolver.query(
                        any<Uri>(),
                        any(),
                        any(),
                        any(),
                        any(),
                    )
                } answers {
                    queriedUri = firstArg()
                    cursorWithColumn(MediaStore.Files.FileColumns.DATA, expected)
                }
            }
        val uri = DocumentsContract.buildDocumentUri(MEDIA_AUTHORITY, "other:42")

        val result = fromUri(uri, contextWithResolver(resolver))

        assertEquals(expected, result)
        assertEquals(uri, queriedUri)
    }

    /**
     * A media document whose provider cursor has no `_data` column must resolve to `null`.
     */
    @Test
    fun testFromUriMediaDocumentReturnsNullWhenDataColumnMissing() {
        val resolver = resolverReturning(cursorWithoutDataColumn())
        val uri = DocumentsContract.buildDocumentUri(MEDIA_AUTHORITY, "audio:42")

        val result = fromUri(uri, contextWithResolver(resolver))

        assertNull(result)
    }

    // -------------------------------------------------------------------------
    // Test helpers
    // -------------------------------------------------------------------------

    private fun mockContext(): Context = mockk(relaxed = true)

    private fun contextWithResolver(resolver: ContentResolver): Context =
        mockk<Context>().also { context ->
            every { context.contentResolver } returns resolver
        }

    private fun resolverReturning(cursor: Cursor?): ContentResolver =
        mockk<ContentResolver>().also { resolver ->
            every {
                resolver.query(
                    any<Uri>(),
                    any(),
                    any(),
                    any(),
                    any(),
                )
            } returns cursor
        }

    private fun resolverAnswering(answer: (Array<String>?) -> Cursor?): ContentResolver =
        mockk<ContentResolver>().also { resolver ->
            every {
                resolver.query(
                    any<Uri>(),
                    any(),
                    any(),
                    any(),
                    any(),
                )
            } answers {
                answer(secondArg<Array<String>>())
            }
        }

    private fun cursorWithColumn(
        column: String,
        value: String,
    ): Cursor {
        val columnIndex = 0
        return mockk<Cursor>(relaxed = true).also { cursor ->
            every { cursor.moveToFirst() } returns true
            every { cursor.getColumnIndex(column) } returns columnIndex
            every { cursor.getColumnIndexOrThrow(column) } returns columnIndex
            every { cursor.getString(columnIndex) } returns value
            every { cursor.close() } just runs
        }
    }

    private fun cursorWithoutDataColumn(): Cursor =
        mockk<Cursor>(relaxed = true).also { cursor ->
            every { cursor.moveToFirst() } returns true
            every { cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA) } returns -1
            every { cursor.close() } just runs
        }

    private fun createExternalStorageFile(relativePath: String): File =
        File(Environment.getExternalStorageDirectory(), relativePath).also { file ->
            file.parentFile?.mkdirs()
            file.writeText("uriutils")
        }
}
