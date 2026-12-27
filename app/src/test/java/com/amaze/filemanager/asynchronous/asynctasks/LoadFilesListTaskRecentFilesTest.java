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

package com.amaze.filemanager.asynchronous.asynctasks;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.robolectric.fakes.RoboCursor;
import org.robolectric.shadows.ShadowContentResolver;
import org.robolectric.shadows.ShadowLooper;

import com.amaze.filemanager.adapters.data.LayoutElementParcelable;
import com.amaze.filemanager.fileoperations.filesystem.OpenMode;
import com.amaze.filemanager.ui.activities.AbstractMainActivityTestBase;
import com.amaze.filemanager.ui.activities.MainActivity;
import com.amaze.filemanager.ui.fragments.MainFragment;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.provider.MediaStore;

import androidx.core.util.Pair;
import androidx.test.core.app.ActivityScenario;

/**
 * Tests for [LoadFilesListTask] while listing recent files (path "6").
 *
 * <p>Recent files are queried from MediaStore, which may return recently modified directory rows
 * wrapping the actual files created inside them; the task is expected to list the files such
 * directories contain too, without duplicates, newest first, and skipping files older than two
 * days.
 *
 * <p>Robolectric runs an in-process MediaStore ContentProvider from Android Q on, so the fake
 * MediaStore responses are served via a ContentProvider registered for the media authority, not via
 * registered cursors.
 */
public class LoadFilesListTaskRecentFilesTest extends AbstractMainActivityTestBase {

  private static final String RECENT_FILES_PATH = "6";
  private static final String MEDIA_AUTHORITY = "media";
  private static final long ONE_HOUR_MILLIS = 60L * 60L * 1000L;
  private static final long THREE_DAYS_MILLIS = 3L * 24L * 60L * 60L * 1000L;

  @Rule public TemporaryFolder temporaryFolder = new TemporaryFolder();

  private ActivityScenario<MainActivity> scenario;

  @Before
  @Override
  public void setUp() {
    super.setUp();
    scenario = ActivityScenario.launch(MainActivity.class);
    ShadowLooper.idleMainLooper();
  }

  @After
  @Override
  public void tearDown() {
    scenario.close();
    super.tearDown();
  }

  /**
   * Recent files wrapped in a recently modified directory row must be listed via the directory
   * listing, each exactly once even when the file has its own row too, and the result must stay
   * sorted newest first.
   */
  @Test
  public void testRecentFilesIncludeFilesWrappedInDirectoryRowsExactlyOnce() throws IOException {
    File recentDirectory = temporaryFolder.newFolder("recent-directory");
    File wrappedRecentFile = createFileIn(recentDirectory, "wrapped-recent-file.txt");
    assertTrue(wrappedRecentFile.setLastModified(System.currentTimeMillis() - ONE_HOUR_MILLIS));
    File wrappedOldFile = createFileIn(recentDirectory, "wrapped-old-file.txt");
    assertTrue(wrappedOldFile.setLastModified(System.currentTimeMillis() - THREE_DAYS_MILLIS));
    File standaloneRecentFile = temporaryFolder.newFile("standalone-recent-file.txt");
    assertTrue(standaloneRecentFile.setLastModified(System.currentTimeMillis()));

    scenario.onActivity(
        activity -> {
          MainFragment mainFragment =
              (MainFragment) activity.getTabFragment().getFragmentAtIndex(0);
          assertNotNull(
              "MainFragment must be attached to MainActivity to run the task", mainFragment);

          FakeMediaProvider provider =
              registerMediaProvider(
                  recentFilesCursor(recentDirectory, wrappedRecentFile, standaloneRecentFile));

          Pair<OpenMode, List<LayoutElementParcelable>> result =
              runListRecentFilesTask(activity, mainFragment);

          // The MediaStore query really went through the fake provider.
          assertEquals(1, provider.queryCount.get());
          assertNotNull(result);
          assertNotNull(result.second);
          // The wrapped recent file is listed once via the directory row and once via its own
          // row; the standalone file via its row only; the old file is skipped.
          assertEquals(
              Arrays.asList(standaloneRecentFile.getPath(), wrappedRecentFile.getPath()),
              result.second.stream().map(element -> element.desc).collect(Collectors.toList()));
          assertEquals(2, mainFragment.getMainFragmentViewModel().getFileCount());
        });
  }

  /** Files older than two days, be them standalone or wrapped in directory rows, are skipped. */
  @Test
  public void testRecentFilesExcludeFilesOlderThanTwoDays() throws IOException {
    File oldDirectory = temporaryFolder.newFolder("old-directory");
    File oldWrappedFile = createFileIn(oldDirectory, "old-wrapped-file.txt");
    assertTrue(oldWrappedFile.setLastModified(System.currentTimeMillis() - THREE_DAYS_MILLIS));
    File oldStandaloneFile = temporaryFolder.newFile("old-standalone-file.txt");
    assertTrue(oldStandaloneFile.setLastModified(System.currentTimeMillis() - THREE_DAYS_MILLIS));

    scenario.onActivity(
        activity -> {
          MainFragment mainFragment =
              (MainFragment) activity.getTabFragment().getFragmentAtIndex(0);
          assertNotNull(
              "MainFragment must be attached to MainActivity to run the task", mainFragment);

          FakeMediaProvider provider =
              registerMediaProvider(recentFilesCursor(oldDirectory, oldStandaloneFile));

          Pair<OpenMode, List<LayoutElementParcelable>> result =
              runListRecentFilesTask(activity, mainFragment);

          assertEquals(1, provider.queryCount.get());
          assertNotNull(result);
          assertNotNull(result.second);
          assertTrue(result.second.isEmpty());
          assertEquals(0, mainFragment.getMainFragmentViewModel().getFileCount());
        });
  }

  /** With storage permission denied the query throws, and an empty list is returned, no crash. */
  @Test
  public void testRecentFilesWithStoragePermissionDeniedReturnsEmptyList() {
    scenario.onActivity(
        activity -> {
          MainFragment mainFragment =
              (MainFragment) activity.getTabFragment().getFragmentAtIndex(0);
          assertNotNull(
              "MainFragment must be attached to MainActivity to run the task", mainFragment);

          FakeMediaProvider provider = registerMediaProvider(new FakeMediaProvider(true));

          Pair<OpenMode, List<LayoutElementParcelable>> result =
              runListRecentFilesTask(activity, mainFragment);

          // The provider really denied the query, and the task still returns an empty list.
          assertEquals(1, provider.queryCount.get());
          assertNotNull(result);
          assertNotNull(result.second);
          assertTrue(result.second.isEmpty());
          assertEquals(0, mainFragment.getMainFragmentViewModel().getFileCount());
        });
  }

  private Pair<OpenMode, List<LayoutElementParcelable>> runListRecentFilesTask(
      MainActivity activity, MainFragment mainFragment) {
    LoadFilesListTask task =
        new LoadFilesListTask(
            activity, RECENT_FILES_PATH, mainFragment, OpenMode.CUSTOM, false, false, false);
    try {
      return task.load();
    } catch (Exception e) {
      throw new AssertionError("Listing recent files failed", e);
    }
  }

  private FakeMediaProvider registerMediaProvider(RoboCursor cursor) {
    return registerMediaProvider(new FakeMediaProvider(cursor));
  }

  private FakeMediaProvider registerMediaProvider(FakeMediaProvider provider) {
    ShadowContentResolver.registerProviderInternal(MEDIA_AUTHORITY, provider);
    return provider;
  }

  /** Simulates a MediaStore cursor with one row per given path, sorted as the query would. */
  private RoboCursor recentFilesCursor(File... paths) {
    RoboCursor cursor = new RoboCursor();
    cursor.setColumnNames(Collections.singletonList(MediaStore.MediaColumns.DATA));
    Object[][] results = new Object[paths.length][];
    for (int i = 0; i < paths.length; i++) {
      results[i] = new Object[] {paths[i].getPath()};
    }
    cursor.setResults(results);
    return cursor;
  }

  private File createFileIn(File directory, String name) throws IOException {
    File file = new File(directory, name);
    assertTrue(file.createNewFile());
    return file;
  }

  /**
   * Fakes the MediaStore ContentProvider: either serves the given cursor, or denies every query
   * with a SecurityException as the real one does when storage permission is missing.
   */
  private static class FakeMediaProvider extends ContentProvider {

    private final RoboCursor cursor;
    private final boolean denyAccess;

    final AtomicInteger queryCount = new AtomicInteger();

    FakeMediaProvider(RoboCursor cursor) {
      this.cursor = cursor;
      this.denyAccess = false;
    }

    FakeMediaProvider(boolean denyAccess) {
      this.cursor = null;
      this.denyAccess = denyAccess;
    }

    @Override
    public boolean onCreate() {
      return true;
    }

    @Override
    public Cursor query(
        Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
      return queryInternal();
    }

    @Override
    public Cursor query(
        Uri uri, String[] projection, Bundle queryArgs, CancellationSignal cancellationSignal) {
      return queryInternal();
    }

    private Cursor queryInternal() {
      queryCount.incrementAndGet();
      if (denyAccess) {
        throw new SecurityException("Storage permission denied");
      }
      return cursor;
    }

    @Override
    public String getType(Uri uri) {
      return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
      return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
      return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
      return 0;
    }
  }
}
