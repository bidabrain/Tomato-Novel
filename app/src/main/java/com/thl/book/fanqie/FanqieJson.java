package com.thl.book.fanqie;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 解析番茄的回应。格式不对一律报错，不能当成“书架是空的”。 */
final class FanqieJson {

    private FanqieJson() {}

    /** 检查 code：登录过期、被限制请求、其他失败都抛出。 */
    static JsonObject check(String json) throws FanqieException {
        JsonObject root = object(json);
        String code = text(root, "code");
        if ("0".equals(code)) return root;
        if ("100".equals(code)) throw new FanqieException(FanqieException.Kind.LIMITED);
        if ("101108".equals(code) || "101119".equals(code) || text(root, "message").contains("登录"))
            throw new FanqieException(FanqieException.Kind.EXPIRED);
        throw new FanqieException(FanqieException.Kind.BAD);
    }

    /** 账号书架里小说的书号，按番茄给的顺序。漫画、听书不要。 */
    static List<String> shelfIds(String json) throws FanqieException {
        JsonElement data = check(json).get("data");
        if (data != null && data.isJsonObject()) data = data.getAsJsonObject().get("book_shelf_info");
        List<String> ids = new ArrayList<>();
        for (JsonObject o : objects(data)) {
            String id = text(o, "book_id");
            if ("0".equals(text(o, "book_type")) && isId(id) && !ids.contains(id)) ids.add(id);
        }
        return ids;
    }

    /** 书名、作者、章数。漫画和没有书名的（下架）不在结果里。 */
    static Map<String, CloudBook> details(String json) throws FanqieException {
        JsonElement data = check(json).get("data");
        if (data == null || !data.isJsonObject()) throw new FanqieException(FanqieException.Kind.BAD);
        Map<String, CloudBook> out = new HashMap<>();
        for (JsonObject o : objects(data.getAsJsonObject().get("detail_list"))) {
            CloudBook b = new CloudBook();
            b.id = text(o, "book_id");
            b.title = text(o, "book_name").trim();
            b.author = text(o, "author").trim();
            b.chapters = (int) Math.min(Integer.MAX_VALUE, number(o, "serial_count"));
            String cover = text(o, "thumb_url");
            b.cover = cover.startsWith("https://") || cover.startsWith("http://") ? cover : "";
            if (isId(b.id) && !b.title.isEmpty() && !"1".equals(text(o, "genre"))) out.put(b.id, b);
        }
        return out;
    }

    /** 云端进度，按书号。 */
    static Map<String, CloudProgress> progress(String json) throws FanqieException {
        Map<String, CloudProgress> out = new HashMap<>();
        for (JsonObject o : objects(check(json).get("data"))) {
            String book = text(o, "book_id"), item = text(o, "item_id");
            if (isId(book) && isId(item) && !out.containsKey(book))
                out.put(book, new CloudProgress(item, number(o, "read_timestamp") * 1000));
        }
        return out;
    }

    /** 目录：{章节 ID, 标题}，按顺序。 */
    static List<String[]> catalog(String json) throws FanqieException {
        JsonElement data = check(json).get("data");
        if (data == null || !data.isJsonObject()) throw new FanqieException(FanqieException.Kind.BAD);
        JsonElement volumes = data.getAsJsonObject().get("chapterListWithVolume");
        if (volumes == null || !volumes.isJsonArray()) throw new FanqieException(FanqieException.Kind.BAD);
        List<String[]> out = new ArrayList<>();
        for (JsonElement volume : volumes.getAsJsonArray()) {
            for (JsonObject o : objects(volume)) {
                String item = text(o, "itemId");
                if (isId(item)) out.add(new String[]{item, text(o, "title")});
            }
        }
        if (out.isEmpty()) throw new FanqieException(FanqieException.Kind.BAD);
        return out;
    }

    /** {账号 ID, 昵称} */
    static String[] user(String json) throws FanqieException {
        JsonElement data = check(json).get("data");
        if (data == null || !data.isJsonObject()) throw new FanqieException(FanqieException.Kind.BAD);
        String id = text(data.getAsJsonObject(), "id");
        if (!isId(id)) throw new FanqieException(FanqieException.Kind.BAD);
        return new String[]{id, text(data.getAsJsonObject(), "name").replaceAll("\\p{Cntrl}", " ").trim()};
    }

    /** 登录接口的 data；这些接口没有 code。 */
    static JsonObject passport(String json) throws FanqieException {
        JsonElement data = object(json).get("data");
        if (data == null || !data.isJsonObject()) throw new FanqieException(FanqieException.Kind.BAD);
        return data.getAsJsonObject();
    }

    static boolean isId(String s) {
        return s.matches("[1-9][0-9]{0,19}");
    }

    static String text(JsonObject o, String key) {
        JsonElement v = o.get(key);
        return v != null && v.isJsonPrimitive() ? v.getAsString() : "";
    }

    private static long number(JsonObject o, String key) {
        try {
            return Math.max(0, Long.parseLong(text(o, key)));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static JsonObject object(String json) throws FanqieException {
        try {
            JsonElement root = JsonParser.parseString(json);
            if (root.isJsonObject()) return root.getAsJsonObject();
        } catch (RuntimeException ignored) {}
        throw new FanqieException(FanqieException.Kind.BAD);
    }

    private static List<JsonObject> objects(JsonElement array) throws FanqieException {
        if (array == null || !array.isJsonArray()) throw new FanqieException(FanqieException.Kind.BAD);
        List<JsonObject> out = new ArrayList<>();
        for (JsonElement e : (JsonArray) array) if (e.isJsonObject()) out.add(e.getAsJsonObject());
        return out;
    }
}
