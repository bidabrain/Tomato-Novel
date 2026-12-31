package com.thl.book.fanqie;

import android.content.Context;
import android.content.Intent;

import com.thl.book.NotifyHelper;
import com.thl.book.UpdateChecker;
import com.thl.book.WebDavConfig;
import com.thl.book.download.NovelDownloadManager;
import com.thl.reader.db.BookList;
import com.thl.reader.db.DB;

import java.io.File;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 从账号书架挑的书：排队一本一本下载，走原来的下载服务器流程。 */
final class AccountDownloads {

    private static final ExecutorService QUEUE = Executors.newSingleThreadExecutor();
    private static final Set<String> QUEUED = Collections.synchronizedSet(new HashSet<>());

    private AccountDownloads() {}

    static boolean isQueued(String bookId) {
        return QUEUED.contains(bookId);
    }

    static void enqueue(Context context, List<CloudBook> books) {
        Context ctx = context.getApplicationContext();
        for (CloudBook b : books) {
            if (!QUEUED.add(b.id)) continue;
            QUEUE.execute(() -> {
                try {
                    download(ctx, b);
                } finally {
                    QUEUED.remove(b.id);
                    changed(ctx);
                }
            });
        }
    }

    private static void download(Context ctx, CloudBook b) {
        List<BookList> existing = DB.bookList().findByTomatoBookId(b.id);
        if (existing.isEmpty()) {
            BookList placeholder = new BookList();
            placeholder.setBookname(b.title);
            placeholder.setBookpath("");
            placeholder.setIsTomato(1);
            placeholder.setTomatoBookId(b.id);
            placeholder.setMsg("下载中…");
            placeholder.setCoverUrl(b.cover);
            DB.save(placeholder);
            WebDavConfig.markBookshelfModified(ctx);
        } else {
            String path = existing.get(0).getBookpath();
            if (path != null && !path.isEmpty()) return;
            DB.bookList().updateDownloadResult(b.id, b.title, "", "下载中…", null, b.cover);
        }
        changed(ctx);
        try {
            run(ctx, b);
        } catch (RuntimeException e) {
            // 例如服务器地址填错：不能让它把 App 带崩
            failed(ctx, b, "，请检查服务器设置");
        }
    }

    private static void failed(Context ctx, CloudBook b, String message) {
        DB.bookList().updateDownloadResult(b.id, b.title, "", "下载失败，点击重试", null, b.cover);
        NotifyHelper.send(ctx, "下载失败", "《" + b.title + "》" + message);
    }

    private static void run(Context ctx, CloudBook b) {
        new NovelDownloadManager(ctx).downloadFull(b.id, b.title, b.author, b.cover, outputPath(ctx, b),
                new NovelDownloadManager.ProgressCallback() {
                    @Override public void onProgress(int downloaded, int total) {}

                    @Override public void onComplete() {
                        NotifyHelper.send(ctx, "下载完成", "《" + b.title + "》已添加到书架");
                    }

                    @Override public void onError(String message) {
                        failed(ctx, b, message);
                    }
                });
    }

    /** 另一本书已经占用这个文件名时加上书号，免得互相覆盖。 */
    private static String outputPath(Context ctx, CloudBook b) {
        File dir = NovelDownloadManager.getTomatoDir(ctx);
        String name = b.title.replaceAll("[\\\\/:*?\"<>|]", "_");
        File file = new File(dir, name + ".txt");
        BookList other = DB.bookList().findByBookpath(file.getAbsolutePath());
        if (other != null && !b.id.equals(other.getTomatoBookId())) file = new File(dir, name + "_" + b.id + ".txt");
        return file.getAbsolutePath();
    }

    private static void changed(Context ctx) {
        ctx.sendBroadcast(new Intent(UpdateChecker.ACTION_UPDATE_DONE)
                .setPackage(ctx.getPackageName())
                .putExtra("total_new", 0));
    }
}
