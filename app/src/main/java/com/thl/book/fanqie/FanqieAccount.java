package com.thl.book.fanqie;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;

import com.thl.book.SharedPreferencesUtils;
import com.thl.book.UpdateChecker;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 番茄账号的总入口。没登录时不发任何请求。
 * 联网的事都排在 {@link #QUEUE} 里，和 WebDAV 同步共用，不会同时改进度。
 */
public final class FanqieAccount {

    /** WebDAV 和番茄同步共用的单线程队列。 */
    public static final ExecutorService QUEUE = Executors.newSingleThreadExecutor();

    private static final String KEY_LIMITED_AT = "fanqie_limited_at";
    private static final long LIMIT_MS = 10 * 60_000;       // 被限制请求后停多久
    private static final long AUTO_GAP_MS = 10 * 60_000;    // 自动同步的间隔
    private static final long UPLOAD_GAP_MS = 60_000;       // 退到后台时上传的间隔

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Object LOCK = new Object();

    private static boolean loaded;
    private static AccountStore.Account account;
    private static int generation;      // 登录、退出时加一，旧任务不能再写回登录信息
    private static volatile List<SyncEngine.Diff> pending = Collections.emptyList();
    private static volatile long lastAuto, lastUpload;

    public interface Callback<T> {
        /** 在主线程调用；error 为 null 是成功。 */
        void done(T value, String error);
    }

    private interface Work<T> {
        T run(FanqieApiCalls api, SyncState state) throws IOException;
    }

    private FanqieAccount() {}

    // ── 状态 ────────────────────────────────────────────────────────────

    public static boolean isSupported() {
        return AccountStore.supported();
    }

    private static AccountStore.Account current(Context ctx) {
        synchronized (LOCK) {
            if (!loaded) {
                account = AccountStore.load(ctx);
                loaded = true;
            }
            return account;
        }
    }

    public static boolean isLoggedIn(Context ctx) {
        return current(ctx) != null;
    }

    public static boolean isExpired(Context ctx) {
        AccountStore.Account a = current(ctx);
        return a != null && a.expired;
    }

    public static String getName(Context ctx) {
        AccountStore.Account a = current(ctx);
        return a == null ? "" : a.name.isEmpty() ? "番茄用户" : a.name;
    }

    /** 等用户选的书。 */
    static List<SyncEngine.Diff> pending() {
        return pending;
    }

    public static int pendingCount() {
        return pending.size();
    }

    // ── 登录和退出 ──────────────────────────────────────────────────────

    /** 扫码成功后保存。换了账号时清掉上一个账号的书架缓存和同步记录。 */
    static void saveLogin(Context ctx, FanqieCookies cookies, String[] user) throws IOException {
        AccountStore.Account a = new AccountStore.Account();
        a.id = user[0];
        a.name = user[1];
        a.cookie = cookies.header();
        synchronized (LOCK) {
            AccountStore.Account old = current(ctx);
            AccountStore.save(ctx, a);
            if (old != null && !old.id.equals(a.id)) pending = Collections.emptyList();
            account = a;
            generation++;
        }
        lastAuto = lastUpload = 0;
    }

    /** 本机立即退出，再通知番茄；通知失败不影响。本地的书和进度不动。 */
    public static void logout(Context context) {
        Context ctx = context.getApplicationContext();
        AccountStore.Account old;
        synchronized (LOCK) {
            old = current(ctx);
            account = null;
            generation++;
            pending = Collections.emptyList();
            AccountStore.clear(ctx);
        }
        if (old == null) return;
        QUEUE.execute(() -> {
            // 排在正在跑的同步之后删，免得它又写出来；期间重新登录了就不删
            synchronized (LOCK) {
                if (account == null) Files.deleteTree(Files.dir(ctx));
            }
            try {
                QrLogin.logout(new FanqieWeb(new OkTransport(), new FanqieCookies(old.cookie)));
            } catch (FanqieException ignored) {}
        });
        notifyShelf(ctx);
    }

    /** 旧版“导入番茄账户书架”在 WebView 里留下的 Cookie，现在没有功能用 WebView 了，删掉。 */
    public static void removeOldWebViewData(Context context) {
        Context ctx = context.getApplicationContext();
        QUEUE.execute(() -> {
            Files.deleteTree(new File(ctx.getApplicationInfo().dataDir, "app_webview"));
            Files.deleteTree(new File(ctx.getCacheDir(), "WebView"));
        });
    }

    // ── 任务 ────────────────────────────────────────────────────────────

    private static boolean limited(Context ctx) {
        long at = SharedPreferencesUtils.getLong(ctx, KEY_LIMITED_AT, 0);
        long now = System.currentTimeMillis();
        return at > 0 && now >= at && now - at < LIMIT_MS;
    }

    private static <T> T work(Context ctx, Work<T> job) throws IOException {
        AccountStore.Account a;
        int gen;
        synchronized (LOCK) {
            a = current(ctx);
            gen = generation;
        }
        if (a == null || a.expired) throw new FanqieException(FanqieException.Kind.EXPIRED);
        if (limited(ctx)) throw new FanqieException(FanqieException.Kind.LIMITED);
        FanqieCookies cookies = new FanqieCookies(a.cookie);
        FanqieApiCalls api = new FanqieApiCalls(new FanqieWeb(new OkTransport(), cookies), Thread::sleep);
        SyncState state = new SyncState(new File(Files.dir(ctx), "state.json"), a.id);
        boolean expired = false;
        try {
            return job.run(api, state);
        } catch (FanqieException e) {
            expired = e.kind == FanqieException.Kind.EXPIRED;
            if (e.kind == FanqieException.Kind.LIMITED)
                SharedPreferencesUtils.saveLong(ctx, KEY_LIMITED_AT, System.currentTimeMillis());
            throw e;
        } finally {
            synchronized (LOCK) {
                // 期间退出或换了账号：什么都不写回
                if (gen == generation) {
                    String cookie = cookies.header();
                    if (expired || !cookie.equals(a.cookie)) {
                        AccountStore.Account next = new AccountStore.Account();
                        next.id = a.id;
                        next.name = a.name;
                        next.cookie = cookie.isEmpty() ? a.cookie : cookie;
                        next.expired = expired;
                        account = next;
                        AccountStore.save(ctx, next);
                    }
                    // 已经传上去的要记住，哪怕后面失败了
                    state.save();
                }
            }
        }
    }

    private static <T> void post(Context context, Work<T> job, Callback<T> callback) {
        Context ctx = context.getApplicationContext();
        QUEUE.execute(() -> {
            T value = null;
            String error = null;
            try {
                value = work(ctx, job);
            } catch (FanqieException e) {
                error = e.getMessage();
            } catch (IOException | RuntimeException e) {
                error = "读写本机文件失败";
            }
            final T v = value;
            final String err = error;
            MAIN.post(() -> callback.done(v, err));
        });
    }

    /** 上次取到的账号书架；没取过是 null。读文件，别在主线程调用。 */
    static List<CloudBook> cachedShelf(Context ctx) {
        AccountStore.Account a = current(ctx);
        return a == null ? null : new SyncState(new File(Files.dir(ctx), "state.json"), a.id).data.shelf;
    }

    static void refreshShelf(Context ctx, Callback<List<CloudBook>> callback) {
        post(ctx, (api, state) -> {
            List<CloudBook> shelf = api.shelf();
            state.setShelf(shelf, System.currentTimeMillis());
            return shelf;
        }, callback);
    }

    /** 加入后不马上传进度，下次同步按第一次处理。 */
    static void addToShelf(Context ctx, CloudBook book, Callback<Void> callback) {
        post(ctx, (api, state) -> {
            api.addToShelf(book.id, System.currentTimeMillis());
            if (state.data.shelf != null) {
                List<CloudBook> shelf = new ArrayList<>(state.data.shelf);
                boolean known = false;
                for (CloudBook b : shelf) known |= b.id.equals(book.id);
                if (!known) shelf.add(0, book);
                state.data.marks.remove(book.id);
                state.setShelf(shelf, state.data.shelfAt);
            }
            return null;
        }, callback);
    }

    // ── 同步 ────────────────────────────────────────────────────────────

    /** 用户点的同步。 */
    public static void sync(Context context, Callback<String> callback) {
        Context ctx = context.getApplicationContext();
        post(ctx, (api, state) -> {
            SyncEngine.Result r = new SyncEngine(api, new ShelfLibrary(ctx), state).sync();
            pending = r.diffs;
            lastAuto = System.currentTimeMillis();
            return r.message();
        }, (message, error) -> {
            notifyShelf(ctx);
            callback.done(message, error);
        });
    }

    /** 检查更新之后顺带同步；要选的只在书架上提示，不弹窗。 */
    public static void autoSync(Context context) {
        Context ctx = context.getApplicationContext();
        QUEUE.execute(() -> {
            long now = System.currentTimeMillis();
            if (!ready(ctx) || (now >= lastAuto && now - lastAuto < AUTO_GAP_MS)) return;
            lastAuto = now;
            try {
                pending = work(ctx, (api, state) ->
                        new SyncEngine(api, new ShelfLibrary(ctx), state).sync()).diffs;
            } catch (IOException | RuntimeException ignored) {
                // 下次再试；登录过期会在书架上提示
            }
            notifyShelf(ctx);
        });
    }

    /** App 退到后台：只传本机单方面换了章的书，没有就不联网。 */
    public static void uploadInBackground(Context context) {
        Context ctx = context.getApplicationContext();
        QUEUE.execute(() -> {
            long now = System.currentTimeMillis();
            if (!ready(ctx) || (now >= lastUpload && now - lastUpload < UPLOAD_GAP_MS)) return;
            try {
                int sent = work(ctx, (api, state) ->
                        new SyncEngine(api, new ShelfLibrary(ctx), state).uploadOnly()).sent;
                if (sent > 0) lastUpload = now;
            } catch (IOException | RuntimeException ignored) {
                lastUpload = now;
            }
        });
    }

    private static boolean ready(Context ctx) {
        return isLoggedIn(ctx) && !isExpired(ctx) && !limited(ctx);
    }

    /** 按现在的阅读位置更新要选的书，不联网。callback 在主线程调用。 */
    public static void refreshPending(Context context, Runnable callback) {
        Context ctx = context.getApplicationContext();
        QUEUE.execute(() -> {
            try {
                // 只读本机，用不到网络和同步记录
                pending = new SyncEngine(null, new ShelfLibrary(ctx), null).refresh(pending);
            } catch (RuntimeException ignored) {}
            MAIN.post(callback);
        });
    }

    /** 用户全部选了“先不动”：收起提示，下次同步再问。 */
    static void dismissPending() {
        pending = Collections.emptyList();
    }

    /** 按用户的选择处理；返回没处理成功的本数。 */
    static void resolve(Context context, List<SyncEngine.Diff> choices, Callback<Integer> callback) {
        Context ctx = context.getApplicationContext();
        post(ctx, (api, state) -> {
            List<SyncEngine.Diff> left = new SyncEngine(api, new ShelfLibrary(ctx), state)
                    .resolve(choices, System.currentTimeMillis());
            // 只留没处理成的；选了“先不动”的收起来，下次同步再问
            pending = left;
            return left.size();
        }, (left, error) -> {
            notifyShelf(ctx);
            callback.done(left, error);
        });
    }

    private static void notifyShelf(Context ctx) {
        ctx.sendBroadcast(new Intent(UpdateChecker.ACTION_UPDATE_DONE)
                .setPackage(ctx.getPackageName())
                .putExtra("total_new", 0)
                .putExtra(UpdateChecker.EXTRA_IS_FINISHED, true));
    }
}
