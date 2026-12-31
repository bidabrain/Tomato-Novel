package com.thl.book.fanqie;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.thl.book.R;
import com.thl.book.ServerConfig;
import com.thl.book.UpdateChecker;
import com.thl.book.base.BaseActivity;
import com.thl.reader.db.BookList;
import com.thl.reader.db.DB;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 番茄账号书架，和本地书架是两个列表，互不合并。
 * “账号书架”里挑书下载到本地；“仅本地”里把本机的番茄书加入账号书架。
 */
public class AccountShelfActivity extends BaseActivity {

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private TextView tabCloud, tabLocal, status, refresh, sync, download;
    private final Adapter adapter = new Adapter();

    private List<CloudBook> cloud;                              // null 是还没取到
    private final Map<String, BookList> local = new HashMap<>(); // 书号 → 本地书架上的书
    private final List<CloudBook> onlyLocal = new ArrayList<>();
    private final Set<String> selected = new LinkedHashSet<>();
    private final Set<String> adding = new HashSet<>();
    private boolean showLocal, loading, asked;
    private String error;

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            reload();
        }
    };

    @Override
    protected int initLayout() {
        return R.layout.activity_account_shelf;
    }

    @Override
    protected void initView() {
        findViewById(R.id.iv_back).setOnClickListener(v -> finish());
        tabCloud = findViewById(R.id.tab_cloud);
        tabLocal = findViewById(R.id.tab_local);
        status = findViewById(R.id.tv_status);
        refresh = findViewById(R.id.btn_refresh);
        sync = findViewById(R.id.btn_sync);
        download = findViewById(R.id.btn_download);
        Eink.apply(findViewById(R.id.root));
        if (!Eink.on(this)) {
            sync.setBackgroundResource(R.drawable.bg_btn_outline);
            sync.setTextColor(getResources().getColor(R.color.colorPrimary));
        } else {
            Eink.button(sync, false);
        }
        Eink.button(download, true);
        RecyclerView list = findViewById(R.id.recyclerview);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setItemAnimator(null);
        list.setAdapter(adapter);
        tabCloud.setOnClickListener(v -> show(false));
        tabLocal.setOnClickListener(v -> show(true));
        refresh.setOnClickListener(v -> fetch());
        sync.setOnClickListener(v -> ChooseProgressActivity.syncNow(this));
        download.setOnClickListener(v -> downloadSelected());
        update();
    }

    @Override
    protected void initData(Bundle savedInstanceState) {}

    @Override
    protected void onResume() {
        super.onResume();
        if (!FanqieAccount.isLoggedIn(this)) {
            finish();
            return;
        }
        ContextCompat.registerReceiver(this, receiver,
                new IntentFilter(UpdateChecker.ACTION_UPDATE_DONE), ContextCompat.RECEIVER_NOT_EXPORTED);
        reload();
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            unregisterReceiver(receiver);
        } catch (IllegalArgumentException ignored) {
            // 没登录时没有注册
        }
    }

    @Override
    protected void onDestroy() {
        executor.shutdown();
        super.onDestroy();
    }

    private boolean gone() {
        return isDestroyed() || isFinishing();
    }

    /** 读本机的两份列表；第一次进来再联网取一次账号书架。 */
    private void reload() {
        executor.execute(() -> {
            List<BookList> books = DB.bookList().findByIsTomato(1);
            List<CloudBook> cached = FanqieAccount.cachedShelf(getApplicationContext());
            runOnUiThread(() -> {
                if (gone()) return;
                local.clear();
                for (BookList b : books) if (b.getTomatoBookId() != null) local.put(b.getTomatoBookId(), b);
                if (cached != null) cloud = cached;
                update();
                if (!asked) {
                    asked = true;
                    if (!FanqieAccount.isExpired(this)) fetch();
                }
            });
        });
    }

    private void fetch() {
        if (loading) return;
        if (FanqieAccount.isExpired(this)) {
            startActivity(new Intent(this, FanqieLoginActivity.class));
            return;
        }
        loading = true;
        error = null;
        update();
        FanqieAccount.refreshShelf(this, (books, err) -> {
            if (gone()) return;
            loading = false;
            error = err;
            if (books != null) cloud = books;
            update();
        });
    }

    private void show(boolean localTab) {
        showLocal = localTab;
        update();
    }

    private boolean downloaded(String id) {
        BookList b = local.get(id);
        return b != null && b.getBookpath() != null && !b.getBookpath().isEmpty();
    }

    /** 已经在本地书架上、还在下载的不能再选；下载失败的可以。 */
    private boolean selectable(String id) {
        BookList b = local.get(id);
        return b == null || (!downloaded(id) && !AccountDownloads.isQueued(id));
    }

    private void update() {
        onlyLocal.clear();
        if (cloud != null) {
            Set<String> ids = new HashSet<>();
            for (CloudBook b : cloud) ids.add(b.id);
            for (BookList b : local.values()) {
                if (ids.contains(b.getTomatoBookId()) || !FanqieJson.isId(b.getTomatoBookId())) continue;
                CloudBook c = new CloudBook();
                c.id = b.getTomatoBookId();
                c.title = b.getBookname() == null ? "" : b.getBookname();
                c.cover = b.getCoverUrl() == null ? "" : b.getCoverUrl();
                onlyLocal.add(c);
            }
            java.util.Collections.sort(onlyLocal, (a, b) -> a.title.compareTo(b.title));
            java.util.Iterator<String> it = selected.iterator();
            while (it.hasNext()) {
                String id = it.next();
                if (!ids.contains(id) || !selectable(id)) it.remove();
            }
        }
        tabCloud.setText(cloud == null ? "账号书架" : "账号书架 " + cloud.size());
        tabLocal.setText(cloud == null ? "仅本地" : "仅本地 " + onlyLocal.size());
        Eink.button(tabCloud, !showLocal);
        Eink.button(tabLocal, showLocal);
        tabCloud.setSelected(!showLocal);
        tabLocal.setSelected(showLocal);

        boolean expired = FanqieAccount.isExpired(this);
        refresh.setText(expired ? "重新登录" : "刷新");
        String text = null;
        if (expired) text = "番茄登录过期了，请点右上角重新登录" + (cloud == null ? "" : "。下面是上次的列表");
        else if (loading) text = "正在获取账号书架…";
        else if (error != null) text = error + (cloud == null ? "" : "。下面是上次的列表");
        else if (cloud != null && rows().isEmpty())
            text = showLocal ? "本机的番茄书都已经在账号书架里" : "账号书架里没有小说";
        status.setText(text);
        status.setVisibility(text == null ? View.GONE : View.VISIBLE);
        updateDownloadButton();
        adapter.notifyDataSetChanged();
    }

    private void updateDownloadButton() {
        download.setText("下载选中（" + selected.size() + "）");
        download.setVisibility(!showLocal && !selected.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private List<CloudBook> rows() {
        return showLocal ? onlyLocal : cloud == null ? new ArrayList<>() : cloud;
    }

    private void downloadSelected() {
        if (ServerConfig.getDownloaderUrl(this).trim().isEmpty()) {
            Toast.makeText(this, "还没有设置下载服务器，请先到「服务器设置」里填写", Toast.LENGTH_LONG).show();
            return;
        }
        List<CloudBook> books = new ArrayList<>();
        for (CloudBook b : cloud) if (selected.contains(b.id)) books.add(b);
        selected.clear();
        AccountDownloads.enqueue(this, books);
        Toast.makeText(this, books.size() + " 本已排队下载，会依次出现在本地书架", Toast.LENGTH_LONG).show();
        update();
    }

    private void add(CloudBook book) {
        if (!adding.add(book.id)) return;
        adapter.notifyDataSetChanged();
        FanqieAccount.addToShelf(this, book, (v, err) -> {
            Toast.makeText(getApplicationContext(),
                    err != null ? err : "已把《" + book.title + "》加入账号书架", Toast.LENGTH_SHORT).show();
            if (gone()) return;
            adding.remove(book.id);
            reload();
        });
    }

    private class Adapter extends RecyclerView.Adapter<Holder> {
        @NonNull @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_account_book, parent, false);
            Eink.apply(v);
            Holder h = new Holder(v);
            Eink.button(h.add, true);
            return h;
        }

        @Override
        public void onBindViewHolder(@NonNull Holder h, int position) {
            CloudBook b = rows().get(position);
            h.name.setText(b.title);
            Glide.with(h.cover).load(b.cover.isEmpty() ? null : b.cover)
                    .placeholder(R.mipmap.cover_default_new)
                    .error(R.mipmap.cover_default_new)
                    .dontAnimate()
                    .into(h.cover);
            String info = b.author + (b.chapters > 0 ? (b.author.isEmpty() ? "" : " · ") + b.chapters + "章" : "");
            h.info.setText(info);
            h.info.setVisibility(info.isEmpty() ? View.GONE : View.VISIBLE);
            h.add.setVisibility(showLocal ? View.VISIBLE : View.GONE);
            if (showLocal) {
                h.state.setVisibility(View.GONE);
                h.checkbox.setVisibility(View.GONE);
                h.itemView.setOnClickListener(null);
                h.itemView.setClickable(false);
                boolean busy = adding.contains(b.id);
                h.add.setText(busy ? "正在加入" : "加入\n账号书架");
                h.add.setEnabled(!busy);
                h.add.setOnClickListener(v -> add(b));
                return;
            }
            boolean can = selectable(b.id);
            h.state.setVisibility(View.VISIBLE);
            h.state.setText(downloaded(b.id) ? "已在本地" : AccountDownloads.isQueued(b.id) ? "正在下载或排队"
                    : local.containsKey(b.id) ? "没下载完" : "未下载");
            h.checkbox.setVisibility(can ? View.VISIBLE : View.INVISIBLE);
            h.checkbox.setChecked(selected.contains(b.id));
            h.itemView.setClickable(can);
            h.itemView.setOnClickListener(!can ? null : v -> {
                if (!selected.remove(b.id)) selected.add(b.id);
                h.checkbox.setChecked(selected.contains(b.id));
                updateDownloadButton();
            });
        }

        @Override
        public int getItemCount() {
            return rows().size();
        }
    }

    private static class Holder extends RecyclerView.ViewHolder {
        final ImageView cover;
        final TextView name, info, state, add;
        final CheckBox checkbox;

        Holder(View v) {
            super(v);
            cover = v.findViewById(R.id.iv_cover);
            name = v.findViewById(R.id.tv_name);
            info = v.findViewById(R.id.tv_info);
            state = v.findViewById(R.id.tv_state);
            add = v.findViewById(R.id.btn_add);
            checkbox = v.findViewById(R.id.checkbox);
        }
    }
}
