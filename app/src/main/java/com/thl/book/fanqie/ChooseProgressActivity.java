package com.thl.book.fanqie;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.thl.book.R;
import com.thl.book.base.BaseActivity;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 选择进度：本机和官方 App 读到的章节不一样时，每本书选用哪一边。 */
public class ChooseProgressActivity extends BaseActivity {

    private static final int LOCAL = 0, CLOUD = 1, SKIP = 2;

    private List<SyncEngine.Diff> diffs;
    private int[] choice;
    private TextView ok;

    /** 用户点的同步；有要选的就打开这一页。 */
    public static void syncNow(Activity from) {
        Toast.makeText(from, "正在同步番茄进度…", Toast.LENGTH_SHORT).show();
        FanqieAccount.sync(from, (message, error) -> {
            Toast.makeText(from.getApplicationContext(), error != null ? error : message, Toast.LENGTH_LONG).show();
            // 用户已经离开这一页就不打断，书架顶部会提示
            if (error == null && FanqieAccount.pendingCount() > 0 && !from.isFinishing()
                    && !from.isDestroyed() && from.hasWindowFocus())
                from.startActivity(new Intent(from, ChooseProgressActivity.class));
        });
    }

    @Override
    protected int initLayout() {
        return R.layout.activity_choose_progress;
    }

    @Override
    protected void initView() {
        setPageTitle("选择进度");
        ok = findViewById(R.id.btn_ok);
        ok.setEnabled(false);
        // 提示出来以后可能又读了几页，先换成现在的位置
        FanqieAccount.refreshPending(this, () -> {
            if (!isDestroyed() && !isFinishing()) show();
        });
    }

    private void show() {
        diffs = FanqieAccount.pending();
        if (diffs.isEmpty()) {
            Toast.makeText(this, "没有要选的进度了", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        choice = new int[diffs.size()];
        for (int i = 0; i < choice.length; i++) choice[i] = diffs.get(i).useCloud ? CLOUD : LOCAL;
        ok.setEnabled(true);
        ok.setOnClickListener(v -> confirm());
        RecyclerView list = findViewById(R.id.recyclerview);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setItemAnimator(null);
        list.setAdapter(new Adapter());
    }

    @Override
    protected void initData(Bundle savedInstanceState) {}

    private void confirm() {
        List<SyncEngine.Diff> chosen = new ArrayList<>();
        for (int i = 0; i < choice.length; i++) {
            if (choice[i] == SKIP) continue;
            SyncEngine.Diff d = diffs.get(i);
            d.useCloud = choice[i] == CLOUD;
            chosen.add(d);
        }
        if (chosen.isEmpty()) {
            FanqieAccount.dismissPending();
            finish();
            return;
        }
        ok.setEnabled(false);
        ok.setText("正在处理…");
        FanqieAccount.resolve(this, chosen, (left, error) -> {
            String message = error != null ? error : left == 0 ? "进度已同步"
                    : left + " 本没处理成功，请重新同步";
            Toast.makeText(getApplicationContext(), message, Toast.LENGTH_LONG).show();
            finish();
        });
    }

    /** 章节名后面另起一行，用小字写时间。 */
    private CharSequence option(String text, long time) {
        if (time <= 0) return text;
        SpannableStringBuilder s = new SpannableStringBuilder(text).append('\n')
                .append(new SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(new Date(time)));
        int from = text.length() + 1;
        s.setSpan(new RelativeSizeSpan(0.86f), from, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        s.setSpan(new ForegroundColorSpan(getResources().getColor(R.color.text_secondary)),
                from, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return s;
    }

    private class Adapter extends RecyclerView.Adapter<Holder> {
        @NonNull @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_choose_progress, parent, false);
            return new Holder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder h, int position) {
            SyncEngine.Diff d = diffs.get(position);
            h.name.setText(d.title);
            h.local.setText(d.localItem == null ? "本机：还没读过" : option("用本机：" + d.localTitle, d.localTime));
            h.local.setEnabled(d.localItem != null);
            h.cloud.setText(d.cloudItem == null ? "番茄：没有这本的进度"
                    : option("用番茄：" + d.cloudTitle, d.cloudTime));
            h.cloud.setEnabled(d.cloudItem != null);
            h.group.setOnCheckedChangeListener(null);
            int c = choice[position];
            h.group.check(c == LOCAL ? R.id.rb_local : c == CLOUD ? R.id.rb_cloud : R.id.rb_skip);
            h.group.setOnCheckedChangeListener((g, id) -> {
                int at = h.getBindingAdapterPosition();
                if (at != RecyclerView.NO_POSITION)
                    choice[at] = id == R.id.rb_local ? LOCAL : id == R.id.rb_cloud ? CLOUD : SKIP;
            });
        }

        @Override
        public int getItemCount() {
            return diffs.size();
        }
    }

    private static class Holder extends RecyclerView.ViewHolder {
        final TextView name;
        final RadioGroup group;
        final RadioButton local, cloud;

        Holder(View v) {
            super(v);
            name = v.findViewById(R.id.tv_name);
            group = v.findViewById(R.id.group);
            local = v.findViewById(R.id.rb_local);
            cloud = v.findViewById(R.id.rb_cloud);
        }
    }
}
