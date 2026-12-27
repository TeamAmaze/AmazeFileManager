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

package com.amaze.filemanager.adapters.glide;

import java.io.File;
import java.util.Collections;
import java.util.List;

import com.amaze.filemanager.adapters.data.IconDataParcelable;
import com.bumptech.glide.Glide;
import com.bumptech.glide.ListPreloader;
import com.bumptech.glide.RequestBuilder;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.signature.ObjectKey;

import android.graphics.drawable.Drawable;
import android.os.Build;
import android.system.ErrnoException;
import android.system.Os;
import android.system.StructStat;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

/**
 * @author Emmanuel Messulam <emmanuelbendavid@gmail.com> on 6/12/2017, at 15:15.
 */
public class RecyclerPreloadModelProvider
    implements ListPreloader.PreloadModelProvider<IconDataParcelable> {

  private final List<IconDataParcelable> urisToLoad;
  private final RequestBuilder<Drawable> request;

  public RecyclerPreloadModelProvider(
      @NonNull Fragment fragment, @NonNull List<IconDataParcelable> uris, boolean isCircled) {
    urisToLoad = uris;
    RequestBuilder<Drawable> incompleteRequest = Glide.with(fragment).asDrawable();

    if (isCircled) {
      request = incompleteRequest.circleCrop();
    } else {
      request = incompleteRequest.centerCrop();
    }
  }

  @Override
  @NonNull
  public List<IconDataParcelable> getPreloadItems(int position) {
    IconDataParcelable iconData = position < urisToLoad.size() ? urisToLoad.get(position) : null;
    if (iconData == null) return Collections.emptyList();
    return Collections.singletonList(iconData);
  }

  @Override
  @Nullable
  public RequestBuilder<Drawable> getPreloadRequestBuilder(IconDataParcelable iconData) {
    RequestBuilder<Drawable> requestBuilder;
    if (iconData.type == IconDataParcelable.IMAGE_FROMFILE) {
      requestBuilder = request.clone().load(iconData.path);
      if (iconData.path != null) {
        File file = new File(iconData.path);
        if (file.isAbsolute()) {
          try {
            StructStat stat = Os.stat(file.getPath());
            long modifiedMillis;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
              modifiedMillis = stat.st_mtim.tv_sec * 1_000L + stat.st_mtim.tv_nsec / 1_000_000L;
            } else {
              modifiedMillis = file.lastModified();
              if (modifiedMillis == 0) {
                modifiedMillis = stat.st_mtime * 1_000L;
              }
            }
            requestBuilder =
                requestBuilder.signature(
                    new ObjectKey(
                        stat.st_dev
                            + ":"
                            + stat.st_ino
                            + ":"
                            + stat.st_size
                            + ":"
                            + modifiedMillis));
          } catch (ErrnoException | SecurityException metadataUnavailable) {
            // Keep Glide's normal loading/error behavior when local metadata is unavailable.
          }
        }
      }
    } else if (iconData.type == IconDataParcelable.IMAGE_FROMCLOUD) {
      requestBuilder = request.load(iconData.path).diskCacheStrategy(DiskCacheStrategy.NONE);
    } else {
      requestBuilder = request.load(iconData.image);
    }
    return requestBuilder;
  }
}
