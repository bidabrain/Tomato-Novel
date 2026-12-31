package com.thl.book.fanqie;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.thl.reader.util.BookText;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;

/** 目录和正文都是编的。 */
public class ChapterMapTest {

    @Rule public TemporaryFolder folder = new TemporaryFolder();

    private final StringBuilder text = new StringBuilder();

    private ChapterMap match(String txt, String... titles) throws IOException {
        ChapterMap.Builder b = new ChapterMap.Builder(catalog(titles));
        BookText.read(new StringReader(txt), chunk -> {
            text.append(chunk);
            b.feed(chunk);
        });
        return b.finish();
    }

    private static List<String[]> catalog(String... titles) {
        List<String[]> out = new ArrayList<>();
        for (int i = 0; i < titles.length; i++) out.add(new String[]{String.valueOf(100 + i), titles[i]});
        return out;
    }

    private int at(ChapterMap m, String what) {
        int p = text.indexOf(what);
        assertTrue(what, p >= 0);
        return m.at(p);
    }

    @Test
    public void repeatedTitlesAndTableOfContents() throws IOException {
        ChapterMap m = match("\ufeff书名\n第1章 开始\n第1章 重名\n第3章 “引号”\n第1章 重名\n完\n\n"
                        + "\u3000第1章\u3000开始\r\n正文甲\n完\n第1章 重名\n第1章重名\n正文乙\n第3章“引号”\n正文丙\n"
                        + "第1章 重名\n正文丁\n完\n正文戊",
                "第1章 开始", "第1章 重名", "第3章 “引号”", "第1章 重名", "没有的", "完", "新章");
        assertEquals(-1, m.at(0));
        assertEquals(0, at(m, "正文甲"));
        assertEquals(1, at(m, "正文乙"));
        assertEquals(2, at(m, "正文丙"));
        assertEquals(3, at(m, "正文丁"));
        assertEquals(5, at(m, "正文戊"));
        assertEquals(ChapterMap.NONE, m.offsets[4]);
        assertEquals(ChapterMap.NONE, m.offsets[6]);
        assertEquals(2, m.find("102"));
        assertEquals(-1, m.find("999"));
        assertEquals(-1, m.find(null));
        // 标题重复写一遍时从前一个算起，跳过去就在这一章
        assertTrue(text.substring(m.offsets[1]).startsWith("\u3000\u3000第1章 重名\r\n\u3000\u3000第1章重名\r\n"));
        for (int i = 0; i < 4; i++) assertEquals(i, m.at(m.offsets[i]));
    }

    @Test
    public void extraChaptersWithoutNumbers() throws IOException {
        ChapterMap m = match("第一章 甲\n正文一\n番外：某人\n正文二\n第二章 乙\n正文三",
                "第一章 甲", "番外：某人", "第二章 乙");
        assertEquals(1, at(m, "正文二"));
        assertEquals(2, at(m, "正文三"));
    }

    @Test
    public void longBookAcrossChunks() throws IOException {
        int n = 6000;
        String[] titles = new String[n];
        StringBuilder txt = new StringBuilder();
        StringBuilder filler = new StringBuilder();
        for (int i = 0; i < 200; i++) filler.append('文');
        for (int i = 0; i < n; i++) {
            titles[i] = "第" + (i + 1) + "章 标题" + i * 7;
            txt.append(titles[i]).append("\n正文").append(i).append('号').append(filler, 0, i % 200).append('\n');
            // 正文里偶然写到后面的标题
            if (i % 50 == 9) txt.append("第").append(i + 400).append("章 标题").append((i + 399) * 7).append('\n');
        }
        ChapterMap m = match(txt.toString(), titles);
        // 分块正好切断的标题行会对不上，由前一章代替；这样的行不能多
        int missing = 0;
        for (int i = 0; i < n; i++) {
            if (m.offsets[i] == ChapterMap.NONE) missing++;
            else assertEquals(i, m.at(text.indexOf("正文" + i + "号")));
        }
        assertEquals(0, missing);
    }

    @Test
    public void cachedUntilTxtChanges() throws IOException {
        File txt = folder.newFile("a.txt");
        write(txt, "第1章 甲\n正文\n第2章 乙\n正文");
        MapStore store = new MapStore(folder.newFolder("map"));
        assertNull(store.load("71", txt, "utf-8"));
        ChapterMap built = store.build("71", txt, "utf-8", catalog("第1章 甲", "第2章 乙"));
        ChapterMap loaded = store.load("71", txt, "utf-8");
        assertArrayEquals(built.items, loaded.items);
        assertArrayEquals(built.titles, loaded.titles);
        assertArrayEquals(built.offsets, loaded.offsets);
        assertNull(store.load("71", txt, "gbk"));
        write(txt, "第1章 甲\n正文\n第2章 乙\n正文多了");
        assertNull(store.load("71", txt, "utf-8"));
    }

    private static void write(File f, String s) throws IOException {
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(s.getBytes("UTF-8"));
        }
    }
}
