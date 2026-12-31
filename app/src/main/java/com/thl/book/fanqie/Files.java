package com.thl.book.fanqie;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;

/**
 * 番茄账号的文件，都在不参与系统备份的 no_backup/fanqie 里。
 * 不放进 book.db：那个数据库版本对不上会清空，升版本后装回旧版会丢书架。
 */
final class Files {

    private Files() {}

    static File dir(Context ctx) {
        File d = new File(ctx.getNoBackupFilesDir(), "fanqie");
        d.mkdirs();
        return d;
    }

    /** 没有文件返回 null。 */
    static byte[] read(File f) throws IOException {
        if (!f.exists()) return null;
        try (FileInputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            return out.toByteArray();
        }
    }

    /** 先写临时文件再换名，中途断电不会留下半个文件。 */
    static void write(File f, byte[] data) throws IOException {
        f.getParentFile().mkdirs();
        File tmp = new File(f.getPath() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(data);
            out.getFD().sync();
        }
        if (!tmp.renameTo(f)) {
            tmp.delete();
            throw new IOException("rename");
        }
    }

    static void deleteTree(File f) {
        File[] children = f.listFiles();
        if (children != null) for (File c : children) deleteTree(c);
        f.delete();
    }
}
