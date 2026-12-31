package com.thl.book.fanqie;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.TextView;

import com.thl.book.R;
import com.thl.reader.Config;

/** 墨水屏模式：白底、黑字、描边按钮。 */
final class Eink {

    private Eink() {}

    static boolean on(Context ctx) {
        return Config.createConfig(ctx).isEinkMode();
    }

    /** 整页或一个列表项；按钮另外用 {@link #button}。 */
    static void apply(View v) {
        if (!on(v.getContext())) return;
        if (v.getId() == R.id.root || v.getId() == R.id.title_bar || v.getId() == R.id.bottom_action)
            v.setBackgroundColor(Color.WHITE);
        if (v instanceof TextView) ((TextView) v).setTextColor(Color.BLACK);
        if (v instanceof CompoundButton) {
            androidx.core.widget.CompoundButtonCompat.setButtonTintList(
                    (CompoundButton) v, ColorStateList.valueOf(Color.BLACK));
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) apply(g.getChildAt(i));
        }
    }

    /** filled 是主要按钮或选中的标签。 */
    static void button(TextView v, boolean filled) {
        Context ctx = v.getContext();
        if (on(ctx)) {
            v.setBackgroundResource(R.drawable.bg_btn_eink);
            v.setTextColor(Color.BLACK);
            v.setTypeface(null, filled ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        } else {
            v.setBackgroundResource(filled ? R.drawable.bg_btn_solid : R.drawable.bg_card_rounded);
            v.setTextColor(filled ? Color.WHITE : ctx.getResources().getColor(R.color.text_primary));
        }
    }
}
