package com.thl.reader.dialog;

import android.app.Dialog;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.TextView;

import com.thl.reader.R;

/** 阅读器底部面板共用的样式。 */
final class SheetStyle {

    private SheetStyle() {}

    /** 贴底、占满宽度。 */
    static void bottom(Dialog dialog) {
        Window window = dialog.getWindow();
        window.setGravity(Gravity.BOTTOM);
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
    }

    /** 选中的按钮反白，其余描边。 */
    static void select(TextView button, boolean selected) {
        button.setBackgroundResource(selected ? R.drawable.button_select_bg : R.drawable.button_bg);
        button.setTextColor(button.getResources().getColor(
                selected ? R.color.sheet_selected_text : R.color.text_primary));
        button.setSelected(selected);
    }
}
