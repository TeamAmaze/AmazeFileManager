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

import static android.os.Build.VERSION.SDK_INT;
import static android.os.Build.VERSION_CODES.Q;

import java.io.File;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CancellationException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.amaze.filemanager.R;
import com.amaze.filemanager.adapters.data.LayoutElementParcelable;
import com.amaze.filemanager.application.AppConfig;
import com.amaze.filemanager.database.SortHandler;
import com.amaze.filemanager.database.UtilsHandler;
import com.amaze.filemanager.fileoperations.exceptions.CloudPluginException;
import com.amaze.filemanager.fileoperations.exceptions.ShellNotRunningException;
import com.amaze.filemanager.fileoperations.filesystem.OpenMode;
import com.amaze.filemanager.filesystem.FileProperties;
import com.amaze.filemanager.filesystem.HybridFile;
import com.amaze.filemanager.filesystem.HybridFileParcelable;
import com.amaze.filemanager.filesystem.RootHelper;
import com.amaze.filemanager.filesystem.SafRootHolder;
import com.amaze.filemanager.filesystem.cloud.CloudUtil;
import com.amaze.filemanager.filesystem.files.FileListSorter;
import com.amaze.filemanager.filesystem.files.sort.SortType;
import com.amaze.filemanager.filesystem.root.ListFilesCommand;
import com.amaze.filemanager.filesystem.root.RootCommandFailureException;
import com.amaze.filemanager.ui.activities.MainActivityViewModel;
import com.amaze.filemanager.ui.fragments.CloudSheetFragment;
import com.amaze.filemanager.ui.fragments.MainFragment;
import com.amaze.filemanager.ui.fragments.data.MainFragmentViewModel;
import com.amaze.filemanager.utils.DataUtils;
import com.amaze.filemanager.utils.GenericExtKt;
import com.amaze.filemanager.utils.OTGUtil;
import com.amaze.filemanager.utils.OnFileFound;
import com.amaze.filemanager.utils.Utils;
import com.amaze.trashbin.TrashBin;
import com.amaze.trashbin.TrashBinFile;
import com.cloudrail.si.interfaces.CloudStorage;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.format.Formatter;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.util.Pair;

import jcifs.smb.SmbAuthException;
import jcifs.smb.SmbException;
import jcifs.smb.SmbFile;
import kotlin.collections.CollectionsKt;

public class LoadFilesListTask {
  private static final String[] POST_PROCESS_EXCLUDED_PATHS = {"5", "6", "7"};
  private static final int RECENT_FILES_LIMIT = 20;
  private static final int RECENT_FILES_QUERY_LIMIT = 100;
  private static final int RECENT_FILES_DAYS = 2;

  private static final Logger LOG = LoggerFactory.getLogger(LoadFilesListTask.class);
  private String path;
  private WeakReference<MainFragment> mainFragmentReference;
  private WeakReference<Context> context;
  private OpenMode openmode;
  private boolean showHiddenFiles, showThumbs;
  private DataUtils dataUtils = DataUtils.getInstance();
  private boolean forceReload;

  public Pair<OpenMode, List<LayoutElementParcelable>> load() throws Exception {

    final MainFragment mainFragment = this.mainFragmentReference.get();
    final Context context = this.context.get();
    if (hasMissingLoadRequirements(mainFragment, context)) {
      throw new CancellationException();
    }
    MainFragmentViewModel mainFragmentViewModel = mainFragment.getMainFragmentViewModel();
    MainActivityViewModel mainActivityViewModel = mainFragment.getMainActivityViewModel();
    HybridFile hFile = resolveOpenMode(mainFragment, mainFragmentViewModel);

    mainFragmentViewModel.setFolderCount(0);
    mainFragmentViewModel.setFileCount(0);
    final List<LayoutElementParcelable> list =
        loadOpenModeElements(hFile, mainActivityViewModel, mainFragment);
    if (isPostProcessingRequired(list)) {
      postListCustomPathProcess(list, mainFragmentViewModel);
    }
    return new Pair<>(openmode, list);
  }

  private boolean hasMissingLoadRequirements(
      @Nullable MainFragment mainFragment, @Nullable Context context) {
    return mainFragment == null
        || context == null
        || mainFragment.getMainFragmentViewModel() == null
        || mainFragment.getMainActivityViewModel() == null
        || path == null;
  }

  private @Nullable HybridFile resolveOpenMode(
      @NonNull MainFragment mainFragment, @NonNull MainFragmentViewModel mainFragmentViewModel) {
    if (!(OpenMode.UNKNOWN.equals(openmode)
        || OpenMode.CUSTOM.equals(openmode)
        || OpenMode.TRASH_BIN.equals(openmode))) {
      return null;
    }
    HybridFile hFile = new HybridFile(openmode, path);
    hFile.generateMode(mainFragment.getActivity());
    openmode = hFile.getMode();
    if (hFile.isSmb()) {
      mainFragmentViewModel.setSmbPath(path);
    }
    return hFile;
  }

  private boolean isPostProcessingRequired(@Nullable List<LayoutElementParcelable> list) {
    return list != null
        && !(openmode == OpenMode.CUSTOM
            && Arrays.asList(POST_PROCESS_EXCLUDED_PATHS).contains(path));
  }

  private @Nullable List<LayoutElementParcelable> loadOpenModeElements(
      @Nullable HybridFile hFile,
      @NonNull MainActivityViewModel mainActivityViewModel,
      @NonNull MainFragment mainFragment)
      throws CloudPluginException {
    final List<LayoutElementParcelable> list;
    switch (openmode) {
      case SMB:
        list = listSmb(hFile, mainActivityViewModel, mainFragment);
        break;
      case FTP:
      case SFTP:
        list = listSftp(mainActivityViewModel);
        break;
      case CUSTOM:
      case TRASH_BIN:
        list = getCachedMediaList(mainActivityViewModel);
        break;
      case OTG:
        list = listOtg();
        openmode = OpenMode.OTG;
        break;
      case DOCUMENT_FILE:
        list = listDocumentFiles(mainActivityViewModel);
        openmode = OpenMode.DOCUMENT_FILE;
        break;
      case DROPBOX:
      case BOX:
      case GDRIVE:
      case ONEDRIVE:
        list = listCloud(mainActivityViewModel);
        break;
      case ANDROID_DATA:
        list = listAppDataDirectories(path);
        break;
      default:
        // we're neither in OTG not in SMB, load the list based on root/general filesystem
        try {
          list = listDefault(mainActivityViewModel, mainFragment);
        } catch (RootCommandFailureException e) {
          onProgressUpdate(e);
          return null;
        }
        break;
    }
    return list;
  }

  public LoadFilesListTask(
      Context context,
      String path,
      MainFragment mainFragment,
      OpenMode openmode,
      boolean showThumbs,
      boolean showHiddenFiles,
      boolean forceReload) {
    this.path = path;
    this.mainFragmentReference = new WeakReference<>(mainFragment);
    this.openmode = openmode;
    this.context = new WeakReference<>(context);
    this.showThumbs = showThumbs;
    this.showHiddenFiles = showHiddenFiles;
    this.forceReload = forceReload;
  }

  public void onProgressUpdate(Throwable... values) {
    for (Throwable exception : values) {
      if (exception instanceof RootCommandFailureException) {
        Context context = this.context.get();
        if (context != null) {
          Throwable cause = exception.getCause();
          String message =
              cause instanceof ShellNotRunningException
                  ? cause.getMessage()
                  : context.getString(R.string.root_command_failed);
          Toast.makeText(context, message, Toast.LENGTH_LONG).show();
        }
      } else if (exception instanceof SmbException) {
        if ("/".equals(Uri.parse(path).getPath())) {
          new AlertDialog.Builder(context.get())
              .setTitle(R.string.error_listfile_smb_title)
              .setMessage(
                  context
                      .get()
                      .getString(
                          R.string.error_listfile_smb_noipcshare,
                          HybridFile.parseAndFormatUriForDisplay(path)))
              .setPositiveButton(
                  android.R.string.ok,
                  (dialog, which) -> {
                    dialog.dismiss();
                  })
              .show();
        } else {
          Toast.makeText(
                  context.get(),
                  context
                      .get()
                      .getString(
                          R.string.error_listfile_smb,
                          HybridFile.parseAndFormatUriForDisplay(path),
                          exception.getMessage()),
                  Toast.LENGTH_LONG)
              .show();
        }
      }
    }
  }

  private List<LayoutElementParcelable> getCachedMediaList(
      MainActivityViewModel mainActivityViewModel) throws IllegalStateException {
    List<LayoutElementParcelable> list;
    int mediaType = Integer.parseInt(path);
    if (5 == mediaType
        || 6 == mediaType
        || 7 == mediaType
        || mainActivityViewModel.getMediaCacheHash().get(mediaType) == null
        || forceReload) {
      switch (Integer.parseInt(path)) {
        case 0:
          list = listImages();
          break;
        case 1:
          list = listVideos();
          break;
        case 2:
          list = listaudio();
          break;
        case 3:
          list = listDocs();
          break;
        case 4:
          list = listApks();
          break;
        case 5:
          list = listRecent();
          break;
        case 6:
          list = listRecentFiles();
          break;
        case 7:
          list = listTrashBinFiles();
          break;
        default:
          throw new IllegalStateException();
      }
      if (5 != mediaType && 6 != mediaType && 7 != mediaType) {
        // not saving recent files in cache
        mainActivityViewModel.getMediaCacheHash().set(mediaType, list);
      }
    } else {
      list = mainActivityViewModel.getFromMediaFilesCache(mediaType);
    }
    return list;
  }

  private void postListCustomPathProcess(
      @NonNull List<LayoutElementParcelable> list,
      @NonNull MainFragmentViewModel mainFragmentViewModel) {

    SortType sortType = SortHandler.getSortType(context.get(), path);

    if (mainFragmentViewModel == null) {
      LOG.error("MainFragmentViewModel is null, this is a bug");
      return;
    }

    for (int i = 0; i < list.size(); i++) {
      LayoutElementParcelable layoutElementParcelable = list.get(i);

      if (layoutElementParcelable == null) {
        //noinspection SuspiciousListRemoveInLoop
        list.remove(i);
        continue;
      }

      if (layoutElementParcelable.isDirectory) {
        mainFragmentViewModel.incrementFolderCount();
      } else {
        mainFragmentViewModel.incrementFileCount();
      }
    }

    Collections.sort(list, new FileListSorter(mainFragmentViewModel.getDsort(), sortType));
  }

  private @Nullable LayoutElementParcelable createListParcelables(HybridFileParcelable baseFile) {
    if (dataUtils.isFileHidden(baseFile.getPath())) {
      return null;
    }

    final MainFragment mainFragment = this.mainFragmentReference.get();
    final Context context = this.context.get();

    if (mainFragment == null || context == null) {
      throw new CancellationException();
    }

    String size = "";
    long longSize = 0;

    if (!baseFile.isDirectory()) {
      if (baseFile.getSize() != -1) {
        try {
          longSize = baseFile.getSize();
          size = Formatter.formatFileSize(context, longSize);
        } catch (NumberFormatException e) {
          LOG.warn("failed to create list parcelables", e);
        }
      }
    }

    LayoutElementParcelable layoutElement =
        new LayoutElementParcelable(
            context,
            baseFile.getName(context),
            baseFile.getPath(),
            baseFile.getPermission(),
            baseFile.getLink(),
            size,
            longSize,
            false,
            baseFile.getDate() + "",
            baseFile.isDirectory(),
            showThumbs,
            baseFile.getMode());
    return layoutElement;
  }

  private List<LayoutElementParcelable> listImages() {
    final String[] projection = {MediaStore.Images.Media.DATA};
    final String selection = MediaStore.Files.FileColumns.DATA + " NOT LIKE ?";
    final String[] selectionArgs = new String[] {AppConfig.getTrashBinBasePath() + "%"};
    return listMediaCommon(
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI, projection, selection, selectionArgs);
  }

  private List<LayoutElementParcelable> listVideos() {
    final String[] projection = {MediaStore.Video.Media.DATA};
    final String selection = MediaStore.Files.FileColumns.DATA + " NOT LIKE ?";
    final String[] selectionArgs = new String[] {AppConfig.getTrashBinBasePath() + "%"};
    return listMediaCommon(
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI, projection, selection, selectionArgs);
  }

  private List<LayoutElementParcelable> listaudio() {
    String selection =
        MediaStore.Audio.Media.IS_MUSIC
            + " != 0 AND "
            + MediaStore.Files.FileColumns.DATA
            + " NOT LIKE ?";
    String[] projection = {MediaStore.Audio.Media.DATA};
    String[] selectionArgs = new String[] {AppConfig.getTrashBinBasePath() + "%"};
    return listMediaCommon(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, projection, selection, selectionArgs);
  }

  private @Nullable List<LayoutElementParcelable> listMediaCommon(
      Uri contentUri,
      @NonNull String[] projection,
      @Nullable String selection,
      @Nullable String[] selectionArgs) {
    final Context context = this.context.get();

    if (context == null) {
      throw new CancellationException();
    }

    Cursor cursor =
        context.getContentResolver().query(contentUri, projection, selection, selectionArgs, null);

    ArrayList<LayoutElementParcelable> retval = new ArrayList<>();
    if (cursor == null) return retval;
    else if (cursor.getCount() > 0 && cursor.moveToFirst()) {
      do {
        String path = cursor.getString(cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA));
        HybridFileParcelable strings = RootHelper.generateBaseFile(new File(path), showHiddenFiles);
        if (strings != null) {
          LayoutElementParcelable parcelable = createListParcelables(strings);
          if (parcelable != null) retval.add(parcelable);
        }
      } while (cursor.moveToNext());
    }
    cursor.close();
    return retval;
  }

  private @Nullable List<LayoutElementParcelable> listDocs() {
    final Context context = this.context.get();

    if (context == null) {
      throw new CancellationException();
    }

    ArrayList<LayoutElementParcelable> docs = new ArrayList<>();
    final String[] projection = {MediaStore.Files.FileColumns.DATA};
    final String selection = MediaStore.Files.FileColumns.DATA + " NOT LIKE ?";
    final String[] selectionArgs = new String[] {AppConfig.getTrashBinBasePath() + "%"};
    Cursor cursor =
        context
            .getContentResolver()
            .query(
                MediaStore.Files.getContentUri("external"),
                projection,
                selection,
                selectionArgs,
                null);

    if (cursor == null) return docs;
    else if (cursor.getCount() > 0 && cursor.moveToFirst()) {
      do {
        String path = cursor.getString(cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA));
        if (path != null
            && (path.endsWith(".pdf")
                || path.endsWith(".doc")
                || path.endsWith(".docx")
                || path.endsWith("txt")
                || path.endsWith(".rtf")
                || path.endsWith(".odt")
                || path.endsWith(".html")
                || path.endsWith(".xml")
                || path.endsWith(".text/x-asm")
                || path.endsWith(".def")
                || path.endsWith(".in")
                || path.endsWith(".rc")
                || path.endsWith(".list")
                || path.endsWith(".log")
                || path.endsWith(".pl")
                || path.endsWith(".prop")
                || path.endsWith(".properties")
                || path.endsWith(".msg")
                || path.endsWith(".pages")
                || path.endsWith(".wpd")
                || path.endsWith(".wps"))) {
          HybridFileParcelable strings =
              RootHelper.generateBaseFile(new File(path), showHiddenFiles);
          if (strings != null) {
            LayoutElementParcelable parcelable = createListParcelables(strings);
            if (parcelable != null) docs.add(parcelable);
          }
        }
      } while (cursor.moveToNext());
    }
    cursor.close();
    Collections.sort(docs, (lhs, rhs) -> -1 * Long.valueOf(lhs.date).compareTo(rhs.date));
    return docs;
  }

  private @Nullable List<LayoutElementParcelable> listApks() {
    final Context context = this.context.get();

    if (context == null) {
      throw new CancellationException();
    }

    ArrayList<LayoutElementParcelable> apks = new ArrayList<>();
    final String[] projection = {MediaStore.Files.FileColumns.DATA};
    final String selection = MediaStore.Files.FileColumns.DATA + " NOT LIKE ?";
    final String[] selectionArgs = new String[] {AppConfig.getTrashBinBasePath() + "%"};
    Cursor cursor =
        context
            .getContentResolver()
            .query(
                MediaStore.Files.getContentUri("external"),
                projection,
                selection,
                selectionArgs,
                null);
    if (cursor == null) return apks;
    else if (cursor.getCount() > 0 && cursor.moveToFirst()) {
      do {
        String path = cursor.getString(cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA));
        if (path != null && path.endsWith(".apk")) {
          HybridFileParcelable strings =
              RootHelper.generateBaseFile(new File(path), showHiddenFiles);
          if (strings != null) {
            LayoutElementParcelable parcelable = createListParcelables(strings);
            if (parcelable != null) apks.add(parcelable);
          }
        }
      } while (cursor.moveToNext());
    }
    cursor.close();
    return apks;
  }

  private @Nullable List<LayoutElementParcelable> listRecent() {
    final MainFragment mainFragment = this.mainFragmentReference.get();
    if (mainFragment == null) {
      throw new CancellationException();
    }

    UtilsHandler utilsHandler = AppConfig.getInstance().getUtilsHandler();
    final LinkedList<String> paths = utilsHandler.getHistoryLinkedList();
    ArrayList<LayoutElementParcelable> songs = new ArrayList<>();
    for (String f : paths) {
      if (!f.equals("/")) {
        HybridFileParcelable hybridFileParcelable =
            RootHelper.generateBaseFile(new File(f), showHiddenFiles);
        if (hybridFileParcelable != null) {
          hybridFileParcelable.generateMode(mainFragment.getActivity());
          if (hybridFileParcelable.isSimpleFile()
              && !hybridFileParcelable.isDirectory()
              && hybridFileParcelable.exists()) {
            LayoutElementParcelable parcelable = createListParcelables(hybridFileParcelable);
            if (parcelable != null) songs.add(parcelable);
          }
        }
      }
    }
    return songs;
  }

  private @Nullable List<LayoutElementParcelable> listRecentFiles() {
    final Context context = this.context.get();

    if (context == null) {
      throw new CancellationException();
    }

    final MainFragment mainFragment = mainFragmentReference.get();

    if (mainFragment == null) {
      throw new CancellationException();
    }

    final MainFragmentViewModel viewModel = mainFragment.getMainFragmentViewModel();

    if (viewModel == null) {
      throw new CancellationException();
    }

    List<LayoutElementParcelable> recentFiles = new ArrayList<>(RECENT_FILES_LIMIT);
    // MediaStore may return both a recently modified directory and the files it wraps; keep
    // track of the paths already listed so that the same file doesn't show up twice.
    Set<String> listedPaths = new HashSet<>();
    Calendar calendar = Calendar.getInstance();
    calendar.set(Calendar.DAY_OF_YEAR, calendar.get(Calendar.DAY_OF_YEAR) - RECENT_FILES_DAYS);
    Date cutoffDate = calendar.getTime();

    Cursor cursor = getRecentFilesCursor(context);
    if (cursor == null) return recentFiles;
    if (cursor.getCount() > 0 && cursor.moveToFirst()) {
      do {
        String filePath = cursor.getString(cursor.getColumnIndex(MediaStore.MediaColumns.DATA));
        if (filePath == null) continue;
        File f = new File(filePath);
        if (f.isDirectory()) {
          List<File> files = getFilesFromDirectory(mainFragment, filePath);
          for (File file : files) {
            compareFileAndAddToList(viewModel, recentFiles, listedPaths, cutoffDate, file);
          }
        } else {
          compareFileAndAddToList(viewModel, recentFiles, listedPaths, cutoffDate, f);
        }
      } while (cursor.moveToNext());
    }
    cursor.close();
    // Files listed via directory rows are appended in listing order; sort the result
    // newest first as the MediaStore query alone used to guarantee.
    Collections.sort(recentFiles, (lhs, rhs) -> -1 * Long.valueOf(lhs.date).compareTo(rhs.date));
    return recentFiles;
  }

  @Nullable
  private Cursor getRecentFilesCursor(Context c) {
    final String[] projection = {
      MediaStore.Files.FileColumns.DATA, MediaStore.Files.FileColumns.DATE_MODIFIED
    };
    final String selection = MediaStore.Files.FileColumns.DATA + " NOT LIKE ?";
    final String[] selectionArgs = new String[] {AppConfig.getTrashBinBasePath() + "%"};
    Cursor cursor;
    try {
      if (SDK_INT >= Q) {
        Bundle queryArgs = new Bundle();
        queryArgs.putInt(ContentResolver.QUERY_ARG_LIMIT, RECENT_FILES_QUERY_LIMIT);
        queryArgs.putStringArray(
            ContentResolver.QUERY_ARG_SORT_COLUMNS,
            new String[] {MediaStore.Files.FileColumns.DATE_MODIFIED});
        queryArgs.putInt(
            ContentResolver.QUERY_ARG_SORT_DIRECTION,
            ContentResolver.QUERY_SORT_DIRECTION_DESCENDING);
        queryArgs.putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection);
        queryArgs.putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, selectionArgs);
        cursor =
            c.getContentResolver()
                .query(MediaStore.Files.getContentUri("external"), projection, queryArgs, null);
      } else {
        cursor =
            c.getContentResolver()
                .query(
                    MediaStore.Files.getContentUri("external"),
                    projection,
                    selection,
                    selectionArgs,
                    MediaStore.Files.FileColumns.DATE_MODIFIED
                        + " DESC LIMIT "
                        + RECENT_FILES_QUERY_LIMIT);
      }
    } catch (SecurityException e) {
      // Storage permission denied; treat as no recent files instead of crashing.
      return null;
    }
    return cursor;
  }

  private void compareFileAndAddToList(
      @NonNull MainFragmentViewModel viewModel,
      List<LayoutElementParcelable> recentFiles,
      Set<String> listedPaths,
      Date cutoffDate,
      File file) {
    // list only the files modified within the last two days, and each of them exactly once
    if (cutoffDate.compareTo(new Date(file.lastModified())) != 1
        && !file.isDirectory()
        && !listedPaths.contains(file.getPath())) {
      HybridFileParcelable strings = RootHelper.generateBaseFile(file, showHiddenFiles);
      if (strings != null) {
        LayoutElementParcelable parcelable = createListParcelables(strings);
        if (parcelable != null) {
          listedPaths.add(file.getPath());
          recentFiles.add(parcelable);
          viewModel.incrementFileCount();
        }
      }
    }
  }

  /**
   * Fetches the files in the given directory via the common list files mechanism.
   *
   * @param mainFragment the main fragment, to resolve the root explorer preference
   * @param filePath the path of the directory to list; the listing is not recursive
   * @return List of files in the directory.
   */
  private List<File> getFilesFromDirectory(@NonNull MainFragment mainFragment, String filePath) {

    List<File> files = new ArrayList<>();

    ListFilesCommand.INSTANCE.listFiles(
        filePath,
        mainFragment.requireMainActivity().isRootExplorer(),
        showHiddenFiles,
        mode -> {
          return null;
        },
        hybridFileParcelable -> {
          files.add(hybridFileParcelable.getFile());
          return null;
        });

    return files;
  }

  private @Nullable List<LayoutElementParcelable> listTrashBinFiles() {
    final Context context = this.context.get();

    if (context == null) {
      throw new CancellationException();
    }

    TrashBin trashBin = AppConfig.getInstance().getTrashBinInstance();
    List<LayoutElementParcelable> deletedFiles = new ArrayList<>();

    if (trashBin == null) return deletedFiles;

    List<TrashBinFile> filesInBin = trashBin.listFilesInBin();

    if (filesInBin == null) return deletedFiles;

    for (TrashBinFile trashBinFile : filesInBin) {
      HybridFile hybridFile =
          new HybridFile(
              OpenMode.TRASH_BIN,
              trashBinFile.getDeletedPath(
                  AppConfig.getInstance().getTrashBinInstance().getConfig()),
              trashBinFile.getFileName(),
              trashBinFile.isDirectory());
      if (trashBinFile.getDeleteTime() != null) {
        hybridFile.setLastModified(trashBinFile.getDeleteTime() * 1000);
      }
      LayoutElementParcelable element = hybridFile.generateLayoutElement(context, true);
      element.date = trashBinFile.getDeleteTime();
      element.longSize = trashBinFile.getSizeBytes();
      element.size = Formatter.formatFileSize(context, trashBinFile.getSizeBytes());
      element.dateModification = Utils.getDate(context, trashBinFile.getDeleteTime() * 1000);
      element.isDirectory = trashBinFile.isDirectory();
      deletedFiles.add(element);
    }
    return deletedFiles;
  }

  private @NonNull List<LayoutElementParcelable> listAppDataDirectories(@NonNull String basePath) {
    if (!GenericExtKt.containsPath(FileProperties.ANDROID_DEVICE_DATA_DIRS, basePath)) {
      throw new IllegalArgumentException("Invalid base path: [" + basePath + "]");
    }
    Context ctx = context.get();
    @Nullable PackageManager pm = ctx != null ? ctx.getPackageManager() : null;
    List<LayoutElementParcelable> retval = new ArrayList<>();
    if (pm != null) {
      Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
      for (ResolveInfo app :
          CollectionsKt.distinctBy(
              pm.queryIntentActivities(intent, 0),
              resolveInfo -> resolveInfo.activityInfo.packageName)) {
        File dir = new File(new File(basePath), app.activityInfo.packageName);
        if (dir.exists()) {
          LayoutElementParcelable element =
              new LayoutElementParcelable(
                  ctx,
                  dir.getAbsolutePath(),
                  "",
                  "",
                  Long.toString(dir.length()),
                  dir.length(),
                  false,
                  Long.toString(dir.lastModified()),
                  true,
                  false,
                  OpenMode.ANDROID_DATA);
          retval.add(element);
        }
      }
    }
    return retval;
  }

  private List<LayoutElementParcelable> listSmb(
      @Nullable final HybridFile hFile,
      @NonNull MainActivityViewModel mainActivityViewModel,
      @NonNull MainFragment mainFragment) {
    HybridFile _file = hFile;
    if (_file == null) {
      _file = new HybridFile(OpenMode.SMB, path);
    }
    if (!_file.getPath().endsWith("/")) {
      _file.setPath(_file.getPath() + "/");
    }
    @NonNull List<LayoutElementParcelable> list;
    List<LayoutElementParcelable> smbCache = mainActivityViewModel.getFromListCache(path);
    openmode = OpenMode.SMB;
    if (smbCache != null && !forceReload) {
      list = smbCache;
    } else {
      try {
        SmbFile[] smbFile = _file.getSmbFile(5000).listFiles();
        list = mainFragment.addToSmb(smbFile, path, showHiddenFiles);
      } catch (SmbAuthException e) {
        if (!e.getMessage().toLowerCase().contains("denied")) {
          mainFragment.reauthenticateSmb();
        }
        LOG.warn("failed to load smb list, authentication issue: ", e);
        return null;
      } catch (SmbException | NullPointerException e) {
        LOG.warn("Failed to load smb files for path: " + path, e);
        mainFragment.reauthenticateSmb();
        return null;
      }
      mainActivityViewModel.putInCache(path, list);
    }
    return list;
  }

  private List<LayoutElementParcelable> listSftp(
      @NonNull MainActivityViewModel mainActivityViewModel) {
    HybridFile ftpHFile = new HybridFile(openmode, path);
    List<LayoutElementParcelable> list;
    List<LayoutElementParcelable> sftpCache = mainActivityViewModel.getFromListCache(path);
    if (sftpCache != null && !forceReload) {
      list = sftpCache;
    } else {
      list = new ArrayList<>();
      ftpHFile.forEachChildrenFile(
          context.get(),
          false,
          file -> {
            if (!(dataUtils.isFileHidden(file.getPath()) || file.isHidden() && !showHiddenFiles)) {
              LayoutElementParcelable elem = createListParcelables(file);
              if (elem != null) {
                list.add(elem);
              }
            }
          });
      mainActivityViewModel.putInCache(path, list);
    }
    return list;
  }

  private List<LayoutElementParcelable> listOtg() {
    List<LayoutElementParcelable> list = new ArrayList<>();
    listOtgInternal(
        path,
        file -> {
          LayoutElementParcelable elem = createListParcelables(file);
          if (elem != null) list.add(elem);
        });
    return list;
  }

  private List<LayoutElementParcelable> listDocumentFiles(
      @NonNull MainActivityViewModel mainActivityViewModel) {
    List<LayoutElementParcelable> list;
    List<LayoutElementParcelable> cache = mainActivityViewModel.getFromListCache(path);
    if (cache != null && !forceReload) {
      list = cache;
    } else {
      list = new ArrayList<>();
      listDocumentFilesInternal(
          file -> {
            LayoutElementParcelable elem = createListParcelables(file);
            if (elem != null) list.add(elem);
          });
      mainActivityViewModel.putInCache(path, list);
    }
    return list;
  }

  private List<LayoutElementParcelable> listCloud(
      @NonNull MainActivityViewModel mainActivityViewModel) throws CloudPluginException {
    List<LayoutElementParcelable> list;
    List<LayoutElementParcelable> cloudCache = mainActivityViewModel.getFromListCache(path);
    if (cloudCache != null && !forceReload) {
      list = cloudCache;
    } else {
      CloudStorage cloudStorage = dataUtils.getAccount(openmode);
      list = new ArrayList<>();
      listCloudInternal(
          path,
          cloudStorage,
          openmode,
          file -> {
            LayoutElementParcelable elem = createListParcelables(file);
            if (elem != null) list.add(elem);
          });
      mainActivityViewModel.putInCache(path, list);
    }
    return list;
  }

  private List<LayoutElementParcelable> listDefault(
      @NonNull MainActivityViewModel mainActivityViewModel, @NonNull MainFragment mainFragment) {
    List<LayoutElementParcelable> list;
    openmode =
        ListFilesCommand.INSTANCE.getOpenMode(
            path, mainFragment.requireMainActivity().isRootExplorer());
    boolean cacheListing =
        openmode != OpenMode.ROOT || !FileProperties.isAndroidDeviceDataPath(path);
    List<LayoutElementParcelable> localCache =
        cacheListing ? mainActivityViewModel.getFromListCache(path) : null;
    if (localCache != null && !forceReload) {
      list = localCache;
    } else {
      list = new ArrayList<>();
      final OpenMode[] currentOpenMode = new OpenMode[1];
      ListFilesCommand.INSTANCE.listFiles(
          path,
          mainFragment.requireMainActivity().isRootExplorer(),
          showHiddenFiles,
          mode -> {
            currentOpenMode[0] = mode;
            return null;
          },
          hybridFileParcelable -> {
            LayoutElementParcelable elem = createListParcelables(hybridFileParcelable);
            if (elem != null) list.add(elem);
            return null;
          });
      if (cacheListing
          && list.size() > MainActivityViewModel.Companion.getCACHE_LOCAL_LIST_THRESHOLD()) {
        mainActivityViewModel.putInCache(path, list);
      }
      if (null != currentOpenMode[0]) {
        openmode = currentOpenMode[0];
      }
    }
    return list;
  }

  /**
   * Lists files from an OTG device
   *
   * @param path the path to the directory tree, starts with prefix {@link
   *     com.amaze.filemanager.utils.OTGUtil#PREFIX_OTG} Independent of URI (or mount point) for the
   *     OTG
   */
  private void listOtgInternal(String path, OnFileFound fileFound) {
    final Context context = this.context.get();

    if (context == null) {
      throw new CancellationException();
    }

    OTGUtil.getDocumentFiles(path, context, fileFound);
  }

  private void listDocumentFilesInternal(OnFileFound fileFound) {
    final Context context = this.context.get();

    if (context == null) {
      throw new CancellationException();
    }

    OTGUtil.getDocumentFiles(
        SafRootHolder.getUriRoot(), path, context, OpenMode.DOCUMENT_FILE, fileFound);
  }

  private void listCloudInternal(
      String path, CloudStorage cloudStorage, OpenMode openMode, OnFileFound fileFoundCallback)
      throws CloudPluginException {
    final Context context = this.context.get();

    if (context == null) {
      throw new CancellationException();
    }

    if (!CloudSheetFragment.isCloudProviderAvailable(context)) {
      throw new CloudPluginException();
    }

    CloudUtil.getCloudFiles(path, cloudStorage, openMode, fileFoundCallback);
  }
}
