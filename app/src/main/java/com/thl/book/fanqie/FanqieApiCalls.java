package com.thl.book.fanqie;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 番茄网页版自己使用的账号接口（没有公开文档，番茄改了就可能失效）。
 * 接口的行为参考了 MoYiC6/fanqie-desktop 和 margbug01/MyDouyin 的公开说明。
 */
class FanqieApiCalls {

    private static final String APP = "aid=1967&iid=0&version_code=57700&update_version_code=57700";
    private static final int DETAIL_BATCH = 50;
    private static final long GAP_MS = 300;     // 两个请求之间歇一下

    interface Sleeper {
        void sleep(long ms) throws InterruptedException;
    }

    final FanqieWeb web;
    private final Sleeper sleeper;
    private boolean first = true;

    FanqieApiCalls(FanqieWeb web, Sleeper sleeper) {
        this.web = web;
        this.sleeper = sleeper;
    }

    void pause(long ms) throws FanqieException {
        try {
            sleeper.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new FanqieException(FanqieException.Kind.CANCELLED);
        }
    }

    private String call(String path, JsonObject body) throws FanqieException {
        if (!first) pause(GAP_MS);
        first = false;
        return web.request(FanqieWeb.SITE + path, body == null ? null : body.toString());
    }

    String[] user() throws FanqieException {
        return FanqieJson.user(call("/api/user/info/v2", null));
    }

    List<String> shelfIds() throws FanqieException {
        return FanqieJson.shelfIds(call("/reading/bookapi/bookshelf/info/v:version/?" + APP, null));
    }

    /** 整个账号书架；中途失败就整个失败，不返回一半。 */
    List<CloudBook> shelf() throws FanqieException {
        List<String> ids = shelfIds();
        List<CloudBook> out = new ArrayList<>();
        for (int from = 0; from < ids.size(); from += DETAIL_BATCH) {
            List<String> part = ids.subList(from, Math.min(ids.size(), from + DETAIL_BATCH));
            JsonArray books = new JsonArray();
            for (String id : part) {
                JsonObject b = new JsonObject();
                b.addProperty("book_id", id);
                b.addProperty("item_id", "0");
                books.add(b);
            }
            JsonObject body = new JsonObject();
            body.add("books", books);
            Map<String, CloudBook> details = FanqieJson.details(call("/api/bookshelf/multidetail", body));
            for (String id : part) if (details.containsKey(id)) out.add(details.get(id));
        }
        return out;
    }

    void addToShelf(String bookId, long nowMs) throws FanqieException {
        JsonObject book = new JsonObject();
        book.addProperty("asterisked", false);
        book.addProperty("modify_time", nowMs);
        book.addProperty("book_type", 0);
        book.addProperty("book_id", bookId);
        JsonArray list = new JsonArray();
        list.add(book);
        JsonObject body = new JsonObject();
        body.add("identify_data", list);
        body.addProperty("add_book_source", 0);
        FanqieJson.check(call("/reading/bookapi/bookshelf/add/v:version?" + APP, body));
    }

    Map<String, CloudProgress> progress() throws FanqieException {
        return FanqieJson.progress(call("/api/reader/book/progress", null));
    }

    List<String[]> catalog(String bookId) throws FanqieException {
        return FanqieJson.catalog(call("/api/reader/directory/detail?bookId=" + bookId, null));
    }

    /** 两个接口都要：网页和手机 App 各看各的，都成功才算完成。index 从 0 数。 */
    void upload(String bookId, String item, int index, int total, long readAtMs) throws FanqieException {
        JsonObject web = new JsonObject();
        web.addProperty("book_id", bookId);
        web.addProperty("item_id", item);
        web.addProperty("read_progress", total > 0 ? (int) ((index + 1) * 10000L / total) : 0);
        web.addProperty("index", index);
        web.addProperty("read_timestamp", String.valueOf(readAtMs / 1000));
        web.addProperty("genre_type", 0);
        FanqieJson.check(call("/api/reader/book/update_progress", web));

        JsonObject book = new JsonObject();
        book.addProperty("book_id", bookId);
        book.addProperty("book_id_str", bookId);
        book.addProperty("book_type", 0);
        book.addProperty("item_id", item);
        book.addProperty("chapter_index", index);
        book.addProperty("progress_rate", "0.0000");
        book.addProperty("para_index", 0);
        book.addProperty("read_timestamp_ms", readAtMs / 1000 * 1000);
        JsonArray books = new JsonArray();
        books.add(book);
        JsonObject phone = new JsonObject();
        phone.add("books", books);
        phone.addProperty("write_mode", 1);
        FanqieJson.check(call("/reading/bookapi/read_progress/upload/v1/?" + APP, phone));
    }
}
