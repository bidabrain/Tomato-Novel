package com.thl.book.fanqie;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 番茄目录里每一章在正文（{@link com.thl.reader.util.BookText}）里的位置。
 * 下载的 TXT 没有章节 ID，只能按目录标题去找：整行一致才算；重名、开头的目录、正文里偶然出现的标题，
 * 靠“章节顺序和正文顺序都递增”的最长一串排除。对不上的章节不猜。
 */
final class ChapterMap {

    static final int NONE = -1;
    private static final int TITLE_MAX = 100;       // 更长的行不会是标题
    private static final int SAME_TITLE_MAX = 8;    // 重名更多的标题不用来定位
    private static final int REPEAT_GAP = 200;      // 标题在正文开头又写一遍的距离

    final String[] items;
    final String[] titles;
    final int[] offsets;

    ChapterMap(String[] items, String[] titles, int[] offsets) {
        this.items = items;
        this.titles = titles;
        this.offsets = offsets;
    }

    /** 正文这个位置在第几章；第一章之前是 -1。 */
    int at(long position) {
        int best = NONE;
        for (int i = 0; i < offsets.length; i++)
            if (offsets[i] != NONE && offsets[i] <= position) best = i;
        return best;
    }

    /** 章节 ID 是目录里第几章，没有是 -1。 */
    int find(String item) {
        for (int i = 0; item != null && i < items.length; i++) if (items[i].equals(item)) return i;
        return NONE;
    }

    private static boolean blank(char c) {
        return c <= ' ' || c == '\u3000' || c == '\u00a0' || c == '\ufeff';
    }

    /** 依次喂入正文分块，最后 finish()。 */
    static final class Builder {
        private final String[] items, titles;
        private final Map<String, List<Integer>> index = new HashMap<>();
        // 候选：位置、章节、前一个候选
        private int[] foundAt = new int[1024], foundChapter = new int[1024], foundPrev = new int[1024];
        private int found;
        private final int[] tail;
        private int tails;
        private int lastTitleAt = NONE;
        private int position, lineStart;
        private final StringBuilder line = new StringBuilder();

        /** catalog 是 {章节 ID, 标题}。 */
        Builder(List<String[]> catalog) {
            int n = catalog.size();
            items = new String[n];
            titles = new String[n];
            tail = new int[n];
            for (int i = n - 1; i >= 0; i--) {
                items[i] = catalog.get(i)[0];
                titles[i] = catalog.get(i)[1];
                String key = squeeze(titles[i]);
                if (key.isEmpty() || key.length() > TITLE_MAX) continue;
                List<Integer> same = index.get(key);
                if (same == null) index.put(key, same = new ArrayList<>());
                same.add(i);    // 从后往前：同一行只能算其中一章
            }
        }

        void feed(char[] text) {
            for (char c : text) {
                position++;
                if (c == '\n') endLine();
                else if (!blank(c) && line.length() <= TITLE_MAX) line.append(c);
            }
        }

        ChapterMap finish() {
            endLine();
            int[] offsets = new int[items.length];
            Arrays.fill(offsets, NONE);
            for (int i = tails > 0 ? tail[tails - 1] : NONE; i != NONE; i = foundPrev[i])
                offsets[foundChapter[i]] = foundAt[i];
            return new ChapterMap(items, titles, offsets);
        }

        private void endLine() {
            if (line.length() > 0 && line.length() <= TITLE_MAX) match(line.toString(), lineStart);
            line.setLength(0);
            lineStart = position;
        }

        private void match(String title, int at) {
            List<Integer> same = index.get(title);
            if (same == null || same.size() > SAME_TITLE_MAX) return;
            boolean taken = false;
            for (int chapter : same) {
                int a = 0, b = tails;
                while (a < b) {
                    int mid = (a + b) / 2;
                    if (foundChapter[tail[mid]] < chapter) a = mid + 1; else b = mid;
                }
                if (a < tails) {
                    // 正文开头又写一遍标题（中间没有别的标题）：章从前一个算起
                    int old = tail[a];
                    if (foundChapter[old] == chapter && foundAt[old] == lastTitleAt && at - foundAt[old] < REPEAT_GAP) continue;
                }
                if (found == foundAt.length) {
                    foundAt = Arrays.copyOf(foundAt, found * 2);
                    foundChapter = Arrays.copyOf(foundChapter, found * 2);
                    foundPrev = Arrays.copyOf(foundPrev, found * 2);
                }
                foundAt[found] = at;
                foundChapter[found] = chapter;
                foundPrev[found] = a > 0 ? tail[a - 1] : NONE;
                tail[a] = found++;
                if (a == tails) tails++;
                taken = true;
            }
            if (taken) lastTitleAt = at;
        }

        private static String squeeze(String s) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < s.length(); i++) if (!blank(s.charAt(i))) sb.append(s.charAt(i));
            return sb.toString();
        }
    }
}
