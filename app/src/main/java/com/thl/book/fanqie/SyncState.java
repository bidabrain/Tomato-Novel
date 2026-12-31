package com.thl.book.fanqie;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 账号书架缓存和同步记录，属于某一个账号；换了账号就当没有。不含登录信息。 */
final class SyncState implements SyncEngine.Marks {

    /** 存成文件的内容 */
    static final class Data {
        String account = "";
        Map<String, String> marks = new HashMap<>();
        List<CloudBook> shelf;      // null 是还没取过
        long shelfAt;
    }

    private final File file;
    Data data = new Data();

    SyncState(File file, String account) {
        this.file = file;
        try {
            byte[] raw = Files.read(file);
            Data d = raw == null ? null : parse(new String(raw, StandardCharsets.UTF_8));
            if (d != null && account.equals(d.account)) data = d;
        } catch (IOException | RuntimeException ignored) {}
        data.account = account;
    }

    void save() throws IOException {
        Files.write(file, json(data).getBytes(StandardCharsets.UTF_8));
    }

    // 逐个字段读写，不用反射：正式版混淆后字段名每次都可能不同
    private static Data parse(String text) {
        JsonObject o = JsonParser.parseString(text).getAsJsonObject();
        Data d = new Data();
        d.account = FanqieJson.text(o, "account");
        for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("marks").entrySet())
            d.marks.put(e.getKey(), e.getValue().getAsString());
        if (o.has("shelf")) {
            d.shelf = new ArrayList<>();
            d.shelfAt = o.get("shelfAt").getAsLong();
            for (JsonElement e : o.getAsJsonArray("shelf")) {
                JsonObject b = e.getAsJsonObject();
                CloudBook c = new CloudBook();
                c.id = FanqieJson.text(b, "id");
                c.title = FanqieJson.text(b, "title");
                c.author = FanqieJson.text(b, "author");
                c.cover = FanqieJson.text(b, "cover");
                c.chapters = b.get("chapters").getAsInt();
                d.shelf.add(c);
            }
        }
        return d;
    }

    private static String json(Data d) {
        JsonObject o = new JsonObject();
        o.addProperty("account", d.account);
        JsonObject marks = new JsonObject();
        for (Map.Entry<String, String> e : d.marks.entrySet()) marks.addProperty(e.getKey(), e.getValue());
        o.add("marks", marks);
        if (d.shelf != null) {
            JsonArray shelf = new JsonArray();
            for (CloudBook c : d.shelf) {
                JsonObject b = new JsonObject();
                b.addProperty("id", c.id);
                b.addProperty("title", c.title);
                b.addProperty("author", c.author);
                b.addProperty("cover", c.cover);
                b.addProperty("chapters", c.chapters);
                shelf.add(b);
            }
            o.add("shelf", shelf);
            o.addProperty("shelfAt", d.shelfAt);
        }
        return o.toString();
    }

    @Override public String get(String bookId) {
        return data.marks.get(bookId);
    }

    @Override public void set(String bookId, String item) {
        data.marks.put(bookId, item);
    }

    void setShelf(List<CloudBook> shelf, long now) {
        data.shelf = new ArrayList<>(shelf);
        data.shelfAt = now;
        forgetMissing();
    }

    /** 移出账号书架的书忘掉同步记录，以后重新加入时按第一次同步处理。 */
    private void forgetMissing() {
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (CloudBook b : data.shelf) ids.add(b.id);
        data.marks.keySet().retainAll(ids);
    }
}
