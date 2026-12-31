package com.thl.book.fanqie;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 同步“读到第几章”。只管本机和账号书架上都有的书；不加书、不删书。
 * 自动运行时不改本机进度，只有用户在“选择进度”里选了云端才跳转。
 */
final class SyncEngine {

    /** 本机的一本书。 */
    static final class LocalBook {
        int id;
        String bookId, title, path, charset;
        long begin, lastReadAt;
    }

    /** 要用户选的一本书。 */
    static final class Diff {
        int localId;
        String bookId, title;
        String localItem, localTitle;   // null 是本机没读过
        int localIndex, total;
        long localBegin, localTime;
        String cloudItem, cloudTitle;   // null 是云端没有进度
        long cloudBegin, cloudTime;
        boolean useCloud;
    }

    static final class Result {
        int both, sent, behind, failed;
        final List<Diff> diffs = new ArrayList<>();

        String message() {
            if (both == 0) return "没有两边书架都有、并且已下载的书";
            List<String> parts = new ArrayList<>();
            if (sent > 0) parts.add("上传了 " + sent + " 本的进度");
            if (!diffs.isEmpty()) parts.add(diffs.size() + " 本的进度要你选");
            if (behind > 0) parts.add(behind + " 本在官方 App 读到的章节本机还没有，请先更新");
            if (failed > 0) parts.add(failed + " 本没同步成功");
            if (parts.isEmpty()) return "进度已经一致";
            StringBuilder sb = new StringBuilder(parts.get(0));
            for (int i = 1; i < parts.size(); i++) sb.append("；").append(parts.get(i));
            return sb.toString();
        }
    }

    interface Library {
        /** 下载好的番茄书 */
        List<LocalBook> books();
        /** 已有的章节对应；没有或 TXT 变了返回 null */
        ChapterMap cachedMap(LocalBook book);
        ChapterMap buildMap(LocalBook book, List<String[]> catalog) throws IOException;
        /** 只有进度还是 oldBegin 时才改，返回改了没有 */
        boolean jump(int localId, long oldBegin, long newBegin, long readAt);
    }

    /** 每本书上次两边一致时的章节。 */
    interface Marks {
        String get(String bookId);
        void set(String bookId, String item);
    }

    private final FanqieApiCalls api;
    private final Library library;
    private final Marks marks;

    SyncEngine(FanqieApiCalls api, Library library, Marks marks) {
        this.api = api;
        this.library = library;
        this.marks = marks;
    }

    /** 上次同步后本机换了章的书；不联网。 */
    private List<LocalBook> moved() {
        List<LocalBook> out = new ArrayList<>();
        for (LocalBook b : library.books()) {
            String mark = marks.get(b.bookId);
            if (mark == null || b.lastReadAt <= 0) continue;
            ChapterMap map = library.cachedMap(b);
            int here = map == null ? ChapterMap.NONE : map.at(b.begin);
            if (here >= 0 && !map.items[here].equals(mark)) out.add(b);
        }
        return out;
    }

    /** 退到后台时用：只传本机单方面换了章的书；没有这样的书就不联网。 */
    Result uploadOnly() throws FanqieException {
        List<LocalBook> books = moved();
        return books.isEmpty() ? new Result() : run(books, true);
    }

    Result sync() throws FanqieException {
        return run(library.books(), false);
    }

    private Result run(List<LocalBook> books, boolean uploadOnly) throws FanqieException {
        Result r = new Result();
        if (books.isEmpty()) return r;
        Set<String> cloud = new HashSet<>(api.shelfIds());
        Map<String, CloudProgress> progress = api.progress();
        for (LocalBook b : books) {
            if (!cloud.contains(b.bookId)) continue;
            r.both++;
            try {
                one(b, progress.get(b.bookId), uploadOnly, r);
            } catch (FanqieException e) {
                if (e.stopsAll()) throw e;
                r.failed++;
            } catch (IOException e) {
                r.failed++;
            }
        }
        return r;
    }

    private void one(LocalBook b, CloudProgress row, boolean uploadOnly, Result r) throws IOException {
        boolean read = b.lastReadAt > 0;
        if (!read && row == null) return;
        ChapterMap map = library.cachedMap(b);
        if (map == null || (row != null && map.find(row.item) < 0))
            map = library.buildMap(b, api.catalog(b.bookId));
        int here = read ? map.at(b.begin) : ChapterMap.NONE;
        int there = row == null ? ChapterMap.NONE : map.find(row.item);

        SyncRules s = new SyncRules();
        s.local = here >= 0 ? map.items[here] : null;
        s.localTime = here >= 0 ? b.lastReadAt : 0;
        s.cloud = row == null ? null : row.item;
        s.cloudTime = row == null ? 0 : row.timeMs;
        s.cloudHere = there >= 0 && map.offsets[there] != ChapterMap.NONE;
        s.mark = marks.get(b.bookId);
        switch (s.decide()) {
            case RECORD:
                marks.set(b.bookId, s.local);
                break;
            case UPLOAD:
                api.upload(b.bookId, s.local, here, map.items.length, b.lastReadAt);
                marks.set(b.bookId, s.local);
                r.sent++;
                break;
            case MISSING:
                r.behind++;
                break;
            case ASK:
                if (uploadOnly) break;
                Diff d = new Diff();
                d.localId = b.id;
                d.bookId = b.bookId;
                d.title = b.title;
                d.total = map.items.length;
                d.localBegin = b.begin;
                d.localIndex = here;
                d.localItem = s.local;
                d.localTitle = here >= 0 ? map.titles[here] : null;
                d.localTime = s.localTime;
                if (s.cloudHere) {
                    d.cloudItem = s.cloud;
                    d.cloudTitle = map.titles[there];
                    d.cloudBegin = map.offsets[there];
                }
                d.cloudTime = s.cloudTime;
                d.useCloud = s.preferCloud;
                r.diffs.add(d);
                break;
            default:
        }
    }

    /**
     * 提示出来以后用户可能又读了几页：换成现在的位置，已经不用选的去掉。不联网。
     * 返回还要选的书。
     */
    List<Diff> refresh(List<Diff> diffs) {
        List<Diff> out = new ArrayList<>();
        if (diffs.isEmpty()) return out;
        List<LocalBook> books = library.books();
        for (Diff d : diffs) {
            for (LocalBook b : books) {
                if (b.id != d.localId || !b.bookId.equals(d.bookId)) continue;
                Diff n = current(d, b);
                if (n.localItem == null || !n.localItem.equals(n.cloudItem)) out.add(n);
                break;
            }
        }
        return out;
    }

    private Diff current(Diff d, LocalBook b) {
        if (b.begin == d.localBegin) return d;
        ChapterMap map = library.cachedMap(b);
        if (map == null) return d;
        int here = b.lastReadAt > 0 ? map.at(b.begin) : ChapterMap.NONE;
        Diff n = new Diff();
        n.localId = d.localId;
        n.bookId = d.bookId;
        n.title = d.title;
        n.total = map.items.length;
        n.localBegin = b.begin;
        n.localIndex = here;
        n.localItem = here >= 0 ? map.items[here] : null;
        n.localTitle = here >= 0 ? map.titles[here] : null;
        n.localTime = here >= 0 ? b.lastReadAt : 0;
        n.cloudItem = d.cloudItem;
        n.cloudTitle = d.cloudTitle;
        n.cloudBegin = d.cloudBegin;
        n.cloudTime = d.cloudTime;
        n.useCloud = n.cloudItem != null && (n.localItem == null || n.cloudTime >= n.localTime);
        return n;
    }

    /** 按用户的选择处理。返回没处理成功的书。 */
    List<Diff> resolve(List<Diff> diffs, long now) throws FanqieException {
        List<Diff> left = new ArrayList<>(diffs);
        for (Diff d : diffs) {
            if (d.useCloud) {
                if (d.cloudItem == null) continue;
                // 时间写现在：这是用户刚做的选择，免得又被 WebDAV 里较早的记录改回去
                if (!library.jump(d.localId, d.localBegin, d.cloudBegin, now)) continue;
                marks.set(d.bookId, d.cloudItem);
            } else {
                if (d.localItem == null) continue;
                try {
                    // 也写现在的时间，不然官方 App 会认为自己的更新
                    api.upload(d.bookId, d.localItem, d.localIndex, d.total, now);
                } catch (FanqieException e) {
                    if (e.stopsAll()) throw e;
                    continue;
                }
                marks.set(d.bookId, d.localItem);
            }
            left.remove(d);
        }
        return left;
    }
}
