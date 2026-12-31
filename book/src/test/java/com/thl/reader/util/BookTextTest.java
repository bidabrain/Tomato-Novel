package com.thl.reader.util;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.util.Random;

/** 正文位置就是已保存的阅读进度，处理结果必须和 v1.8.3 逐字相同。 */
public class BookTextTest {

    /** v1.8.3 里 BookUtil.cacheBook() 的处理，原样抄来作对照。 */
    private static String legacy(Reader reader) throws IOException {
        StringBuilder all = new StringBuilder();
        while (true) {
            char[] buf = new char[30000];
            int result = reader.read(buf);
            if (result == -1) break;
            String bufStr = new String(buf);
            bufStr = bufStr.replaceAll("\r\n|\r|\n", "\r\n");
            bufStr = bufStr.replaceAll("\r\n+\\s*", "\r\n\u3000\u3000");
            bufStr = bufStr.replaceAll("\u0000", "");
            all.append(bufStr.toCharArray());
        }
        return all.toString();
    }

    private static String now(Reader reader) throws IOException {
        StringBuilder all = new StringBuilder();
        BookText.read(reader, all::append);
        return all.toString();
    }

    @Test
    public void sameAsBefore() throws IOException {
        Random random = new Random(7);
        String[] pieces = {"\n", "\r\n", "\r", " ", "\u3000", "\t", "字", "第1章 标题", "\ufeff", "a", "\n\n\n", "\u00a0"};
        for (int round = 0; round < 60; round++) {
            StringBuilder text = new StringBuilder();
            int length = round < 3 ? round : 1000 + random.nextInt(90000);
            while (text.length() < length) text.append(pieces[random.nextInt(pieces.length)]);
            assertEquals(legacy(new StringReader(text.toString())), now(new StringReader(text.toString())));
        }
    }

    @Test
    public void indentsParagraphs() throws IOException {
        assertEquals("书名\r\n\u3000\u3000第1章\r\n\u3000\u3000\u3000\u3000正文", now(new StringReader("书名\n\n  第1章\r\n\u3000\u3000正文")));
    }
}
