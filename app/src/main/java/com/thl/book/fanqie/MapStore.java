package com.thl.book.fanqie;

import com.thl.reader.util.BookText;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.List;

/** 章节对应的缓存，一本书一个文件。TXT 的大小、修改时间或编码变了就作废。 */
final class MapStore {

    private static final int VERSION = 1;
    private final File dir;

    MapStore(File dir) {
        this.dir = dir;
    }

    ChapterMap load(String bookId, File txt, String charset) {
        try {
            byte[] raw = Files.read(new File(dir, bookId));
            if (raw == null) return null;
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(raw));
            if (in.readInt() != VERSION || in.readLong() != txt.length()
                    || in.readLong() != txt.lastModified() || !in.readUTF().equals(charset)) return null;
            int n = in.readInt();
            if (n <= 0 || n > raw.length) return null;
            String[] items = new String[n], titles = new String[n];
            int[] offsets = new int[n];
            for (int i = 0; i < n; i++) {
                items[i] = in.readUTF();
                titles[i] = in.readUTF();
                offsets[i] = in.readInt();
            }
            return new ChapterMap(items, titles, offsets);
        } catch (IOException e) {
            return null;
        }
    }

    ChapterMap build(String bookId, File txt, String charset, List<String[]> catalog) throws IOException {
        long size = txt.length(), time = txt.lastModified();
        ChapterMap.Builder builder = new ChapterMap.Builder(catalog);
        try (InputStreamReader reader = new InputStreamReader(new FileInputStream(txt), charset)) {
            BookText.read(reader, builder::feed);
        }
        ChapterMap map = builder.finish();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt(VERSION);
        out.writeLong(size);
        out.writeLong(time);
        out.writeUTF(charset);
        out.writeInt(map.items.length);
        for (int i = 0; i < map.items.length; i++) {
            out.writeUTF(map.items[i]);
            out.writeUTF(map.titles[i]);
            out.writeInt(map.offsets[i]);
        }
        Files.write(new File(dir, bookId), bytes.toByteArray());
        return map;
    }
}
