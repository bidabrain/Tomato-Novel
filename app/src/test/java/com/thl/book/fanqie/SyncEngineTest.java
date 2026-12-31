package com.thl.book.fanqie;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.thl.book.fanqie.FanqieException.Kind;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 一本书四章，章节 ID 11～14，正文位置 0、100、200、300；第 5 章（15）本机还没有。 */
public class SyncEngineTest {

    private static final String WEB = "/api/reader/book/update_progress", PHONE = "read_progress/upload";

    private final FakeSite site = new FakeSite();
    private final Map<String, String> marks = new HashMap<>();
    private final List<SyncEngine.LocalBook> books = new ArrayList<>();
    private ChapterMap map = new ChapterMap(new String[]{"11", "12", "13", "14", "15"},
            new String[]{"一", "二", "三", "四", "五"}, new int[]{0, 100, 200, 300, ChapterMap.NONE});
    private int built;

    private final SyncEngine engine = new SyncEngine(
            new FanqieApiCalls(new FanqieWeb(site, new FanqieCookies("sessionid=s")), ms -> {}),
            new SyncEngine.Library() {
                @Override public List<SyncEngine.LocalBook> books() { return books; }
                @Override public ChapterMap cachedMap(SyncEngine.LocalBook b) { return map; }
                @Override public ChapterMap buildMap(SyncEngine.LocalBook b, List<String[]> catalog) {
                    built++;
                    return map;
                }
                @Override public boolean jump(int id, long oldBegin, long begin, long readAt) {
                    for (SyncEngine.LocalBook b : books) {
                        if (b.id != id || b.begin != oldBegin) continue;
                        b.begin = begin;
                        b.lastReadAt = readAt;
                        return true;
                    }
                    return false;
                }
            },
            new SyncEngine.Marks() {
                @Override public String get(String id) { return marks.get(id); }
                @Override public void set(String id, String item) { marks.put(id, item); }
            });

    @Before
    public void setUp() {
        site.on("bookshelf/info", "{\"code\":0,\"data\":{\"book_shelf_info\":[{\"book_id\":\"71\",\"book_type\":0}]}}");
        site.on(WEB, "{\"code\":0}");
        site.on(PHONE, "{\"code\":0}");
        site.on("directory/detail", "{\"code\":0,\"data\":{\"chapterListWithVolume\":[[{\"itemId\":\"11\",\"title\":\"一\"}]]}}");
    }

    private SyncEngine.LocalBook local(String id, long begin, long readAt) {
        SyncEngine.LocalBook b = new SyncEngine.LocalBook();
        b.id = books.size() + 1;
        b.bookId = id;
        b.title = "书" + id;
        b.begin = begin;
        b.lastReadAt = readAt;
        books.add(b);
        return b;
    }

    private void cloud(String item, long seconds) {
        site.clear("/api/reader/book/progress");
        site.on("/api/reader/book/progress", "{\"code\":0,\"data\":[" + (item == null ? "" : "{\"book_id\":\"71\",\"item_id\":\""
                + item + "\",\"read_timestamp\":\"" + seconds + "\"}") + "]}");
    }

    @Test
    public void uploadsWhenOnlyLocalMoved() throws FanqieException {
        local("71", 250, 5_000_999);
        cloud("11", 9_999);
        marks.put("71", "11");
        assertEquals(1, engine.sync().sent);
        assertEquals("13", marks.get("71"));
        String web = site.lastBody(WEB), phone = site.lastBody(PHONE);
        assertTrue(web, web.contains("\"item_id\":\"13\"") && web.contains("\"read_progress\":6000")
                && web.contains("\"index\":2") && web.contains("\"read_timestamp\":\"5000\""));
        assertTrue(phone, phone.contains("\"chapter_index\":2") && phone.contains("\"read_timestamp_ms\":5000000"));
    }

    @Test
    public void halfUploadIsNotRecorded() throws FanqieException {
        local("71", 250, 5000);
        cloud("11", 1);
        marks.put("71", "11");
        site.clear(PHONE);
        site.on(PHONE, "{\"code\":7}");
        SyncEngine.Result r = engine.sync();
        assertEquals(1, r.failed);
        assertEquals("11", marks.get("71"));
    }

    @Test
    public void onlyBooksOnBothShelves() throws FanqieException {
        local("99", 250, 5000);
        cloud("11", 1);
        SyncEngine.Result r = engine.sync();
        assertEquals(0, r.both);
        assertEquals(0, site.count(WEB));
        assertEquals("没有两边书架都有、并且已下载的书", r.message());
    }

    @Test
    public void firstSyncAsksAndJumps() throws FanqieException {
        SyncEngine.LocalBook b = local("71", 150, 5000);
        cloud("14", 9);
        SyncEngine.Result r = engine.sync();
        SyncEngine.Diff d = r.diffs.get(0);
        assertTrue(d.useCloud);
        assertEquals("二", d.localTitle);
        assertEquals("四", d.cloudTitle);
        assertEquals(150, b.begin);
        assertNull(marks.get("71"));
        assertTrue(engine.resolve(r.diffs, 77_000).isEmpty());
        assertEquals(300, b.begin);
        assertEquals(77_000, b.lastReadAt);
        assertEquals("14", marks.get("71"));
        assertEquals(0, site.count(WEB));
        // 再同步一次：两边一样，不动
        r = engine.sync();
        assertTrue(r.diffs.isEmpty());
        assertEquals("进度已经一致", r.message());
    }

    @Test
    public void choosingLocalUploadsWithCurrentTime() throws FanqieException {
        local("71", 150, 5000);
        cloud("14", 9);
        SyncEngine.Result r = engine.sync();
        r.diffs.get(0).useCloud = false;
        assertTrue(engine.resolve(r.diffs, 77_000).isEmpty());
        assertTrue(site.lastBody(PHONE).contains("\"read_timestamp_ms\":77000"));
        assertEquals("12", marks.get("71"));
    }

    @Test
    public void jumpSkippedWhenReadMeanwhile() throws FanqieException {
        SyncEngine.LocalBook b = local("71", 150, 5000);
        cloud("14", 9);
        SyncEngine.Result r = engine.sync();
        b.begin = 160;
        assertEquals(1, engine.resolve(r.diffs, 77_000).size());
        assertEquals(160, b.begin);
        assertNull(marks.get("71"));
        // 换成现在的位置后就能处理，不会一直留着
        assertTrue(engine.resolve(engine.refresh(r.diffs), 77_000).isEmpty());
        assertEquals(300, b.begin);
        assertEquals("14", marks.get("71"));
    }

    @Test
    public void refreshFollowsReading() throws FanqieException {
        SyncEngine.LocalBook b = local("71", 150, 5000);
        cloud("14", 9);
        List<SyncEngine.Diff> diffs = engine.sync().diffs;
        int asked = site.requests.size();
        b.begin = 250;
        b.lastReadAt = 20_000;
        SyncEngine.Diff d = engine.refresh(diffs).get(0);
        assertEquals("三", d.localTitle);
        assertFalse("本机刚读过，默认选本机", d.useCloud);
        // 自己读到了同一章，不用再选
        b.begin = 320;
        assertTrue(engine.refresh(diffs).isEmpty());
        // 书已经删了
        books.clear();
        assertTrue(engine.refresh(diffs).isEmpty());
        assertEquals("不联网", asked, site.requests.size());
    }

    @Test
    public void neverReadBookIsNotUploaded() throws FanqieException {
        local("71", 0, 0);
        cloud(null, 0);
        SyncEngine.Result r = engine.sync();
        assertTrue(r.diffs.isEmpty());
        assertEquals(0, site.count(WEB));
        cloud("12", 9);
        SyncEngine.Diff d = engine.sync().diffs.get(0);
        assertNull(d.localItem);
        assertTrue(d.useCloud);
    }

    @Test
    public void newerChapterThanLocalCopy() throws FanqieException {
        local("71", 150, 5000);
        cloud("15", 9);
        SyncEngine.Result r = engine.sync();
        assertEquals(1, r.behind);
        assertTrue(r.diffs.isEmpty());
        // 目录里也没有的章节：重取目录再对一次
        cloud("16", 9);
        assertEquals(1, engine.sync().behind);
        assertEquals(1, built);
    }

    @Test
    public void limitAndExpiryStopEverything() {
        local("71", 250, 5000);
        cloud("11", 1);
        marks.put("71", "11");
        site.clear(WEB);
        site.on(WEB, "{\"code\":100}");
        FanqieJsonTest.fails(Kind.LIMITED, engine::sync);
        assertEquals(0, site.count(PHONE));
        site.clear("bookshelf/info");
        site.on("bookshelf/info", "{\"code\":101119}");
        FanqieJsonTest.fails(Kind.EXPIRED, engine::sync);
        assertEquals("11", marks.get("71"));
    }

    @Test
    public void backgroundStaysOfflineWithoutChanges() throws FanqieException {
        SyncEngine.LocalBook b = local("71", 50, 5000);
        cloud("11", 1);
        engine.uploadOnly();        // 没同步过
        marks.put("71", "11");
        engine.uploadOnly();        // 没换章
        assertTrue(site.requests.isEmpty());
        b.begin = 120;
        assertEquals(1, engine.uploadOnly().sent);
        assertEquals("12", marks.get("71"));
        // 官方 App 也换了章：留给下次让用户选
        b.begin = 220;
        cloud("14", 9);
        SyncEngine.Result r = engine.uploadOnly();
        assertEquals(0, r.sent);
        assertTrue(r.diffs.isEmpty());
        assertFalse("13".equals(marks.get("71")));
    }

    @Test
    public void wholeShelfOrNothing() throws FanqieException {
        StringBuilder ids = new StringBuilder();
        for (int i = 1; i <= 60; i++) ids.append(i > 1 ? "," : "").append("{\"book_id\":\"").append(i).append("\",\"book_type\":0}");
        site.clear("bookshelf/info");
        site.on("bookshelf/info", "{\"code\":0,\"data\":[" + ids + "]}");
        site.on("multidetail", "{\"code\":0,\"data\":{\"detail_list\":[{\"book_id\":\"1\",\"book_name\":\"甲\"}]}}");
        site.on("multidetail", "{\"code\":9}");
        FanqieApiCalls api = new FanqieApiCalls(new FanqieWeb(site, new FanqieCookies("")), ms -> {});
        FanqieJsonTest.fails(Kind.BAD, api::shelf);
        assertEquals(2, site.count("multidetail"));
    }
}
