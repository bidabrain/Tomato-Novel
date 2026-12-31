package com.thl.book.fanqie;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.util.Collections;

public class SyncStateTest {

    @Rule public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void keepsPerAccountState() throws IOException {
        File file = new File(folder.getRoot(), "state.json");
        SyncState s = new SyncState(file, "55");
        assertNull(s.data.shelf);
        s.set("71", "11");
        s.set("72", "12");
        CloudBook b = new CloudBook();
        b.id = "71";
        b.title = "书“一”";
        b.author = "甲";
        b.cover = "https://a.test/1";
        b.chapters = 9;
        s.setShelf(Collections.singletonList(b), 123);
        s.save();

        SyncState again = new SyncState(file, "55");
        assertEquals("11", again.get("71"));
        assertNull("已移出账号书架", again.get("72"));
        assertEquals("书“一”", again.data.shelf.get(0).title);
        assertEquals(9, again.data.shelf.get(0).chapters);
        assertEquals(123, again.data.shelfAt);

        SyncState other = new SyncState(file, "66");
        assertNull(other.get("71"));
        assertNull(other.data.shelf);

        assertTrue(file.delete());     // Windows 上换名不能覆盖已有文件，安卓可以
        Files.write(file, "{坏".getBytes("UTF-8"));
        assertTrue(new SyncState(file, "55").data.marks.isEmpty());
    }
}
