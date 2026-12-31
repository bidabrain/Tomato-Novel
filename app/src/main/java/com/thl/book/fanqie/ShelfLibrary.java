package com.thl.book.fanqie;

import android.content.Context;

import com.thl.reader.db.BookList;
import com.thl.reader.db.DB;
import com.thl.reader.util.FileUtils;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** 本地书架里下载好的番茄书。 */
final class ShelfLibrary implements SyncEngine.Library {

    private final MapStore maps;

    ShelfLibrary(Context ctx) {
        maps = new MapStore(new File(Files.dir(ctx), "map"));
    }

    @Override public List<SyncEngine.LocalBook> books() {
        List<SyncEngine.LocalBook> out = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (BookList b : DB.bookList().findByIsTomato(1)) {
            String id = b.getTomatoBookId(), path = b.getBookpath();
            if (id == null || !FanqieJson.isId(id) || path == null || path.isEmpty()
                    || !new File(path).isFile() || !seen.add(id)) continue;
            SyncEngine.LocalBook l = new SyncEngine.LocalBook();
            l.id = b.getId();
            l.bookId = id;
            l.title = b.getBookname();
            l.path = path;
            l.charset = b.getCharset();
            l.begin = b.getBegin();
            l.lastReadAt = b.getLastReadAt();
            out.add(l);
        }
        return out;
    }

    /** 和 BookUtil 打开书时用的编码一致，否则位置对不上。 */
    private static String charset(SyncEngine.LocalBook b) throws IOException {
        if (b.charset == null || b.charset.isEmpty()) {
            String found = FileUtils.getCharset(b.path);
            b.charset = found == null ? "utf-8" : found;
        }
        return b.charset.toLowerCase(java.util.Locale.ROOT);
    }

    @Override public ChapterMap cachedMap(SyncEngine.LocalBook b) {
        try {
            return maps.load(b.bookId, new File(b.path), charset(b));
        } catch (IOException e) {
            return null;
        }
    }

    @Override public ChapterMap buildMap(SyncEngine.LocalBook b, List<String[]> catalog) throws IOException {
        return maps.build(b.bookId, new File(b.path), charset(b), catalog);
    }

    @Override public boolean jump(int localId, long oldBegin, long newBegin, long readAt) {
        return DB.bookList().moveBegin(localId, oldBegin, newBegin, readAt) > 0;
    }
}
