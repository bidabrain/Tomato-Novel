package com.thl.reader.util;

import java.io.IOException;
import java.io.Reader;

/**
 * 把 TXT 读成阅读器使用的正文：分块、统一换行和缩进。
 * book_list.begin、书签和目录位置都是这份正文里的字符位置，所以分块大小和替换规则不能改，
 * 否则已保存的阅读进度会错位。番茄章节对应也用它，保证两边位置一致。
 */
public final class BookText {

    /** 每次读取的字符数 */
    public static final int CHUNK = 30000;

    public interface Sink {
        void chunk(char[] text) throws IOException;
    }

    private BookText() {}

    public static void read(Reader reader, Sink sink) throws IOException {
        while (true) {
            char[] buf = new char[CHUNK];
            if (reader.read(buf) == -1) return;
            sink.chunk(normalize(buf));
        }
    }

    static char[] normalize(char[] buf) {
        String text = new String(buf);
        // 统一换行符为 \r\n，兼容 Unix(\n) 和旧 Mac(\r) 格式
        text = text.replaceAll("\r\n|\r|\n", "\r\n");
        text = text.replaceAll("\r\n+\\s*", "\r\n\u3000\u3000");
        text = text.replaceAll("\u0000", "");
        return text.toCharArray();
    }
}
