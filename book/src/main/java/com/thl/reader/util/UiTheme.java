package com.thl.reader.util;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.view.ContextThemeWrapper;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import com.thl.reader.Config;
import com.thl.reader.R;

/**
 * 浅色、深色、墨水屏三套外观的统一入口。颜色全部写在资源里：
 * values 是浅色，values-night 是深色，values-appliance 是墨水屏。
 */
public final class UiTheme {

    private UiTheme() {}

    public static boolean isEink(Context ctx) {
        return Config.createConfig(ctx).isEinkMode();
    }

    /**
     * 每个 Activity 在 super.attachBaseContext 之后调用。墨水屏模式借用系统不会自己用到的
     * appliance 资源限定符，界面和代码就不用再逐个判断颜色。
     */
    public static void attach(Activity activity) {
        if (!isEink(activity)) return;
        Configuration c = new Configuration();
        c.fontScale = 0; // 0 是“不改”，默认的 1 会盖掉系统字号
        c.uiMode = Configuration.UI_MODE_TYPE_APPLIANCE | Configuration.UI_MODE_NIGHT_NO;
        activity.applyOverrideConfiguration(c);
    }

    public static boolean isDark(Context ctx) {
        return (ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    /** 阅读菜单和面板用的 Context：阅读器开了夜间模式时取深色资源，否则跟随界面。 */
    public static Context sheet(Activity activity, boolean night) {
        ContextThemeWrapper ctx = new ContextThemeWrapper(activity, R.style.AppTheme_NoActionBar);
        if (night) {
            Configuration c = new Configuration();
            c.fontScale = 0;
            c.uiMode = Configuration.UI_MODE_NIGHT_YES;
            ctx.applyOverrideConfiguration(c);
        }
        return ctx;
    }

    /** 状态栏、导航栏与页面同色，图标深浅跟着背景走。 */
    public static void bars(Window window, Context ctx, int colorRes) {
        boolean dark = isDark(ctx);
        int color = ContextCompat.getColor(ctx, colorRes);
        // 老系统的栏图标只有白色，浅色底上看不见
        window.setStatusBarColor(dark || Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? color : 0xFF555555);
        window.setNavigationBarColor(dark || Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ? color : 0xFF000000);
        View decor = window.getDecorView();
        int light = lightBarFlags();
        int flags = decor.getSystemUiVisibility();
        decor.setSystemUiVisibility(dark ? flags & ~light : flags | light);
    }

    /**
     * 阅读器的导航栏，按底色决定图标深浅。
     * @param seeThrough true 时透明，露出下面的书页
     */
    public static void pageNavigationBar(Window window, int pageColor, boolean seeThrough) {
        boolean dark = ColorUtils.calculateLuminance(pageColor) < 0.5;
        boolean canLight = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O;
        window.setNavigationBarColor(!dark && !canLight ? 0xFF000000
                : seeThrough ? android.graphics.Color.TRANSPARENT : pageColor);
        // 三键导航时系统默认会垫一层半透明底
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.setNavigationBarContrastEnforced(false);
        if (!canLight) return;
        View decor = window.getDecorView();
        int flags = decor.getSystemUiVisibility();
        int light = View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        decor.setSystemUiVisibility(dark ? flags & ~light : flags | light);
    }

    private static int lightBarFlags() {
        int flags = 0;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        return flags;
    }

    /** 显示对话框：标题居中，按钮在底部平分一行。 */
    public static AlertDialog show(AlertDialog.Builder builder) {
        AlertDialog dialog = builder.show();
        Context ctx = dialog.getContext();
        TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
        if (title != null) {
            title.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
            title.setTextSize(17);
            title.setTypeface(null, android.graphics.Typeface.BOLD);
        }
        TextView message = dialog.findViewById(android.R.id.message);
        if (message != null) {
            message.setTextSize(14);
            message.setLineSpacing(0, 1.2f);
            message.setPadding(message.getPaddingLeft(), message.getPaddingTop(), message.getPaddingRight(),
                    Math.round(20 * ctx.getResources().getDisplayMetrics().density));
            // 更新说明这类长列表靠左更好读
            if (message.length() < 80) message.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        }
        Button ok = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        Button cancel = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
        button(cancel, ContextCompat.getColor(ctx, R.color.text_primary), false);
        button(ok, ContextCompat.getColor(ctx, R.color.colorAccent), true);
        Button any = ok != null ? ok : cancel;
        if (any != null && any.getParent() instanceof LinearLayout) {
            LinearLayout bar = (LinearLayout) any.getParent();
            bar.setPadding(0, 0, 0, 0);
            bar.setDividerDrawable(ContextCompat.getDrawable(ctx, R.drawable.divider));
            bar.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
            bar.setBackgroundResource(R.drawable.bg_top_line);
            for (int i = 0; i < bar.getChildCount(); i++) {
                if (!(bar.getChildAt(i) instanceof Button)) bar.getChildAt(i).setVisibility(View.GONE);
            }
        }
        return dialog;
    }

    private static void button(Button b, int color, boolean bold) {
        if (b == null) return;
        b.setTextColor(color);
        b.setTextSize(15);
        b.setAllCaps(false);
        b.setTypeface(null, bold ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        b.setMinHeight(Math.round(52 * b.getResources().getDisplayMetrics().density));
        b.setLayoutParams(lp);
        b.setBackgroundResource(R.drawable.bg_item_sel);
    }
}
