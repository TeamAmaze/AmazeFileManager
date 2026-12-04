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

package com.amaze.filemanager.utils;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import com.googlecode.concurrenttrees.radix.ConcurrentRadixTree;
import com.googlecode.concurrenttrees.radix.node.concrete.DefaultCharArrayNodeFactory;
import com.googlecode.concurrenttrees.radix.node.concrete.voidvalue.VoidValue;

public class DataUtilsTest {

  @Test
  public void renameHiddenFilesRenamesExactAndDescendantPathsOnly() {
    String oldPath = "/storage/emulated/0/Reports";
    String newPath = "/storage/emulated/0/Reports2025";
    DataUtils dataUtils = DataUtils.getInstance();
    ConcurrentRadixTree<VoidValue> originalHiddenFiles = dataUtils.getHiddenFiles();
    ConcurrentRadixTree<VoidValue> hiddenFiles =
        new ConcurrentRadixTree<>(new DefaultCharArrayNodeFactory());
    hiddenFiles.put(oldPath, VoidValue.SINGLETON);
    hiddenFiles.put(oldPath + "/accounts.txt", VoidValue.SINGLETON);
    hiddenFiles.put(oldPath + "/2025/summary.txt", VoidValue.SINGLETON);
    hiddenFiles.put("/storage/emulated/0/Reports-old/accounts.txt", VoidValue.SINGLETON);

    try {
      dataUtils.setHiddenFiles(hiddenFiles);
      dataUtils.renameHiddenFiles(oldPath, newPath);

      assertNotNull(hiddenFiles.getValueForExactKey(newPath));
      assertNotNull(hiddenFiles.getValueForExactKey(newPath + "/accounts.txt"));
      assertNotNull(hiddenFiles.getValueForExactKey(newPath + "/2025/summary.txt"));
      assertNotNull(
          hiddenFiles.getValueForExactKey("/storage/emulated/0/Reports-old/accounts.txt"));
      assertNull(hiddenFiles.getValueForExactKey(oldPath));
      assertNull(hiddenFiles.getValueForExactKey(oldPath + "/accounts.txt"));
      assertNull(hiddenFiles.getValueForExactKey(oldPath + "/2025/summary.txt"));
    } finally {
      dataUtils.setHiddenFiles(originalHiddenFiles);
    }
  }
}
