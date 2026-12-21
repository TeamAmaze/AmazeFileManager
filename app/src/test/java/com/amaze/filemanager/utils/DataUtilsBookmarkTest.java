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

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import java.util.ArrayList;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class DataUtilsBookmarkTest {
  private final DataUtils data = DataUtils.getInstance();
  private ArrayList<String[]> originalBooks;

  @Before
  public void setUp() {
    originalBooks = data.getBooks();
    data.setBooks(new ArrayList<>());
    data.addBook(new String[] {"DCIM", "/DCIM"});
    data.addBook(new String[] {"Download", "/Download"});
    data.addBook(new String[] {"Movies", "/Movies"});
  }

  @After
  public void tearDown() {
    data.setBooks(originalBooks);
  }

  @Test
  public void consecutiveDeletesKeepTheUnselectedBookmark() {
    data.removeBook("DCIM", "/DCIM");
    data.removeBook("Download", "/Download");

    assertEquals(1, data.getBooks().size());
    assertArrayEquals(new String[] {"Movies", "/Movies"}, data.getBooks().get(0));
  }

  @Test
  public void editingAfterADeletionReplacesOnlyTheSelectedBookmark() {
    data.removeBook("DCIM", "/DCIM");
    data.removeBook("Download", "/Download");
    data.addBook(new String[] {"Downloads", "/Download"});

    assertEquals(2, data.getBooks().size());
    assertArrayEquals(new String[] {"Movies", "/Movies"}, data.getBooks().get(0));
    assertArrayEquals(new String[] {"Downloads", "/Download"}, data.getBooks().get(1));
  }

  @Test
  public void staleNameOrPathDoesNotRemoveAnotherBookmark() {
    data.removeBook("DCIM", "/Movies");
    data.removeBook("Old name", "/Download");

    assertEquals(3, data.getBooks().size());
  }
}
