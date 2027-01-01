package com.thl.reader.dialog;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.SeekBar;
import android.widget.TextView;

import com.thl.reader.Config;
import com.thl.reader.util.DisplayUtils;

/**
 * Created by Administrator on 2016/7/26 0026.
 */
public class SettingDialog extends Dialog implements View.OnClickListener {

    TextView tv_dark;
    SeekBar sb_brightness;
    TextView tv_bright;
    TextView tv_xitong;
    TextView tv_subtract;
    TextView tv_size;
    TextView tv_add;
    /** 顺序就是背景编号 Config.BOOK_BG_* */
    private final TextView[] backgrounds = new TextView[BG_IDS.length];
    TextView tv_size_default;
    TextView tv_line_space_subtract;
    TextView tv_line_space;
    TextView tv_line_space_add;
    TextView tv_line_space_default;
    TextView tv_font_name;
    TextView tv_font_pick;
    TextView tv_font_default;

    private static final int[] BG_IDS = {com.thl.reader.R.id.iv_bg_default, com.thl.reader.R.id.iv_bg_1,
            com.thl.reader.R.id.iv_bg_2, com.thl.reader.R.id.iv_bg_3,
            com.thl.reader.R.id.iv_bg_4, com.thl.reader.R.id.iv_bg_5};
    private static final int[] BG_COLORS = {com.thl.reader.R.color.read_bg_default, com.thl.reader.R.color.read_bg_1,
            com.thl.reader.R.color.read_bg_2, com.thl.reader.R.color.read_bg_3,
            com.thl.reader.R.color.read_bg_4, com.thl.reader.R.color.read_bg_5};

    private Config config;
    private Boolean isSystem;
    private SettingListener mSettingListener;
    private int FONT_SIZE_MIN;
    private int FONT_SIZE_MAX;
    private int currentFontSize;
    private int LINE_SPACE_MIN;
    private int LINE_SPACE_MAX;
    private int LINE_SPACE_STEP;
    private int currentLineSpace;

    private SettingDialog(Context context, boolean flag, OnCancelListener listener) {
        super(context, flag, listener);
    }

    public SettingDialog(Context context) {
        this(context, com.thl.reader.R.style.setting_dialog);
    }

    public SettingDialog(Context context, int themeResId) {
        super(context, themeResId);

    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(com.thl.reader.R.layout.dialog_setting);

        tv_dark = (TextView) findViewById(com.thl.reader.R.id.tv_dark);
        sb_brightness = (SeekBar) findViewById(com.thl.reader.R.id.sb_brightness);
        tv_bright = (TextView) findViewById(com.thl.reader.R.id.tv_bright);
        tv_xitong = (TextView) findViewById(com.thl.reader.R.id.tv_xitong);
        tv_subtract = (TextView) findViewById(com.thl.reader.R.id.tv_subtract);
        tv_size = (TextView) findViewById(com.thl.reader.R.id.tv_size);
        tv_add = (TextView) findViewById(com.thl.reader.R.id.tv_add);
        for (int i = 0; i < BG_IDS.length; i++) backgrounds[i] = findViewById(BG_IDS[i]);
        tv_size_default = (TextView) findViewById(com.thl.reader.R.id.tv_size_default);
        tv_line_space_subtract = (TextView) findViewById(com.thl.reader.R.id.tv_line_space_subtract);
        tv_line_space = (TextView) findViewById(com.thl.reader.R.id.tv_line_space);
        tv_line_space_add = (TextView) findViewById(com.thl.reader.R.id.tv_line_space_add);
        tv_line_space_default = (TextView) findViewById(com.thl.reader.R.id.tv_line_space_default);
        tv_font_name = (TextView) findViewById(com.thl.reader.R.id.tv_font_name);
        tv_font_pick = (TextView) findViewById(com.thl.reader.R.id.tv_font_pick);
        tv_font_default = (TextView) findViewById(com.thl.reader.R.id.tv_font_default);

        findViewById(com.thl.reader.R.id.tv_dark).setOnClickListener(this);
        findViewById(com.thl.reader.R.id.tv_bright).setOnClickListener(this);
        findViewById(com.thl.reader.R.id.tv_xitong).setOnClickListener(this);
        findViewById(com.thl.reader.R.id.tv_subtract).setOnClickListener(this);
        findViewById(com.thl.reader.R.id.tv_add).setOnClickListener(this);
        findViewById(com.thl.reader.R.id.tv_size_default).setOnClickListener(this);
        for (TextView bg : backgrounds) bg.setOnClickListener(this);
        findViewById(com.thl.reader.R.id.tv_line_space_subtract).setOnClickListener(this);
        findViewById(com.thl.reader.R.id.tv_line_space_add).setOnClickListener(this);
        findViewById(com.thl.reader.R.id.tv_line_space_default).setOnClickListener(this);
        findViewById(com.thl.reader.R.id.tv_font_pick).setOnClickListener(this);
        findViewById(com.thl.reader.R.id.tv_font_default).setOnClickListener(this);

        SheetStyle.bottom(this);

        FONT_SIZE_MIN = (int) getContext().getResources().getDimension(com.thl.reader.R.dimen.reading_min_text_size);
        FONT_SIZE_MAX = (int) getContext().getResources().getDimension(com.thl.reader.R.dimen.reading_max_text_size);
        LINE_SPACE_MIN = (int) getContext().getResources().getDimension(com.thl.reader.R.dimen.reading_min_line_spacing);
        LINE_SPACE_MAX = (int) getContext().getResources().getDimension(com.thl.reader.R.dimen.reading_max_line_spacing);
        LINE_SPACE_STEP = com.thl.reader.util.DisplayUtils.dp2px(getContext(), 2);

        config = Config.getInstance();

        //初始化亮度
        isSystem = config.isSystemLight();
        setTextViewSelect(tv_xitong, isSystem);
        setBrightness(config.getLight());

        //初始化字体大小
        currentFontSize = (int) config.getFontSize();
        tv_size.setText(currentFontSize + "");

        //初始化行间距
        currentLineSpace = (int) config.getLineSpace();
        tv_line_space.setText(com.thl.reader.util.DisplayUtils.px2dp(getContext(), currentLineSpace) + "");

        //初始化字体名显示
        String savedPath = config.getTypefacePath();
        if (savedPath == null || savedPath.equals(com.thl.reader.Config.FONTTYPE_DEFAULT)) {
            tv_font_name.setText("系统默认");
        } else {
            String name = savedPath.contains("/") ? savedPath.substring(savedPath.lastIndexOf('/') + 1) : savedPath;
            if (name.contains(".")) name = name.substring(0, name.lastIndexOf('.'));
            tv_font_name.setText(name);
        }

        //初始化字体
        selectBg(config.isEinkMode() ? Config.BOOK_BG_5 : config.getBookBgType());

        // 墨水屏模式开启时：锁定背景选择，显示提示
        if (config.isEinkMode()) {
            for (TextView bg : backgrounds) bg.setClickable(false);
            findViewById(com.thl.reader.R.id.tv_eink_lock_notice).setVisibility(View.VISIBLE);
        }

        sb_brightness.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (progress > 10) {
                    changeBright(false, progress);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {

            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {

            }
        });
    }

    /** 选中的背景外面多一圈；墨水屏看不出颜色，改写编号。 */
    private void selectBg(int type) {
        boolean eink = config.isEinkMode();
        int ink = getContext().getResources().getColor(com.thl.reader.R.color.text_primary);
        int thin = DisplayUtils.dp2px(getContext(), 1);
        for (int i = 0; i < backgrounds.length; i++) {
            GradientDrawable ring = new GradientDrawable();
            ring.setShape(GradientDrawable.OVAL);
            if (i == type) ring.setStroke(thin * 2, ink);
            GradientDrawable dot = new GradientDrawable();
            dot.setShape(GradientDrawable.OVAL);
            dot.setColor(eink ? Color.WHITE : getContext().getResources().getColor(BG_COLORS[i]));
            dot.setStroke(thin, ink);
            dot.setSize(thin * 30, thin * 30);
            ring.setSize(thin * 40, thin * 40);
            TextView view = backgrounds[i];
            view.setBackground(new Centered(ring, dot, thin * 40, thin * 30));
            view.setText(!eink ? "" : i == 0 ? "默" : String.valueOf(i));
            view.setSelected(i == type);
        }
    }

    /** 在格子中间画两个同心圆，格子多宽都不变形。 */
    private static final class Centered extends LayerDrawable {
        private final int outer, inner;

        Centered(Drawable ring, Drawable dot, int outer, int inner) {
            super(new Drawable[]{ring, dot});
            this.outer = outer;
            this.inner = inner;
        }

        @Override
        protected void onBoundsChange(Rect b) {
            super.onBoundsChange(b);
            int[] sizes = {outer, inner};
            for (int i = 0; i < 2; i++) {
                int half = sizes[i] / 2;
                getDrawable(i).setBounds(b.centerX() - half, b.centerY() - half,
                        b.centerX() + half, b.centerY() + half);
            }
        }
    }

    //设置字体
    public void setBookBg(int type) {
        config.setBookBg(type);
        if (mSettingListener != null) {
            mSettingListener.changeBookBg(type);
        }
    }


    //设置亮度
    public void setBrightness(float brightness) {
        sb_brightness.setProgress((int) (brightness * 100));
    }

    //设置按钮选择的背景
    private void setTextViewSelect(TextView textView, Boolean isSelect) {
        SheetStyle.select(textView, isSelect);
    }

    private void applyCompat() {
        if (Build.VERSION.SDK_INT < 19) {
            return;
        }
        this.getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);//去掉信息栏
    }

    public Boolean isShow() {
        return isShowing();
    }


    public void onClick(View view) {
        int i = view.getId();
        if (i == com.thl.reader.R.id.tv_dark) {
        } else if (i == com.thl.reader.R.id.tv_bright) {
        } else if (i == com.thl.reader.R.id.tv_xitong) {
            isSystem = !isSystem;
            changeBright(isSystem, sb_brightness.getProgress());

        } else if (i == com.thl.reader.R.id.tv_subtract) {
            subtractFontSize();

        } else if (i == com.thl.reader.R.id.tv_add) {
            addFontSize();

        } else if (i == com.thl.reader.R.id.tv_size_default) {
            defaultFontSize();

        } else if (i == com.thl.reader.R.id.tv_font_pick) {
            if (mSettingListener != null) mSettingListener.pickFont();
        } else if (i == com.thl.reader.R.id.tv_font_default) {
            config.setTypeface(com.thl.reader.Config.FONTTYPE_DEFAULT);
            tv_font_name.setText("系统默认");
            if (mSettingListener != null) mSettingListener.changeTypeFace(android.graphics.Typeface.DEFAULT);

        } else if (i == com.thl.reader.R.id.tv_line_space_subtract) {
            subtractLineSpace();
        } else if (i == com.thl.reader.R.id.tv_line_space_add) {
            addLineSpace();
        } else if (i == com.thl.reader.R.id.tv_line_space_default) {
            defaultLineSpace();

        } else {
            for (int type = 0; type < BG_IDS.length; type++) {
                if (i != BG_IDS[type]) continue;
                setBookBg(type);
                selectBg(type);
            }
        }
    }

    //变大书本字体
    private void addFontSize() {
        if (currentFontSize < FONT_SIZE_MAX) {
            currentFontSize += 1;
            tv_size.setText(currentFontSize + "");
            config.setFontSize(currentFontSize);
            if (mSettingListener != null) {
                mSettingListener.changeFontSize(currentFontSize);
            }
        }
    }

    private void defaultFontSize() {
        currentFontSize = (int) getContext().getResources().getDimension(com.thl.reader.R.dimen.reading_default_text_size);
        tv_size.setText(currentFontSize + "");
        config.setFontSize(currentFontSize);
        if (mSettingListener != null) {
            mSettingListener.changeFontSize(currentFontSize);
        }
    }

    //变小书本字体
    private void subtractFontSize() {
        if (currentFontSize > FONT_SIZE_MIN) {
            currentFontSize -= 1;
            tv_size.setText(currentFontSize + "");
            config.setFontSize(currentFontSize);
            if (mSettingListener != null) {
                mSettingListener.changeFontSize(currentFontSize);
            }
        }
    }

    //增大行间距
    private void addLineSpace() {
        if (currentLineSpace < LINE_SPACE_MAX) {
            currentLineSpace += LINE_SPACE_STEP;
            tv_line_space.setText(com.thl.reader.util.DisplayUtils.px2dp(getContext(), currentLineSpace) + "");
            config.setLineSpace(currentLineSpace);
            if (mSettingListener != null) {
                mSettingListener.changeLineSpace(currentLineSpace);
            }
        }
    }

    //减小行间距
    private void subtractLineSpace() {
        if (currentLineSpace > LINE_SPACE_MIN) {
            currentLineSpace -= LINE_SPACE_STEP;
            tv_line_space.setText(com.thl.reader.util.DisplayUtils.px2dp(getContext(), currentLineSpace) + "");
            config.setLineSpace(currentLineSpace);
            if (mSettingListener != null) {
                mSettingListener.changeLineSpace(currentLineSpace);
            }
        }
    }

    //恢复默认行间距
    private void defaultLineSpace() {
        currentLineSpace = (int) getContext().getResources().getDimension(com.thl.reader.R.dimen.reading_line_spacing);
        tv_line_space.setText(com.thl.reader.util.DisplayUtils.px2dp(getContext(), currentLineSpace) + "");
        config.setLineSpace(currentLineSpace);
        if (mSettingListener != null) {
            mSettingListener.changeLineSpace(currentLineSpace);
        }
    }

    //改变亮度
    public void changeBright(Boolean isSystem, int brightness) {
        float light = (float) (brightness / 100.0);
        setTextViewSelect(tv_xitong, isSystem);
        config.setSystemLight(isSystem);
        config.setLight(light);
        if (mSettingListener != null) {
            mSettingListener.changeSystemBright(isSystem, light);
        }
    }

    public void setFontName(String name) {
        if (tv_font_name != null) tv_font_name.setText(name);
    }

    public void setSettingListener(SettingListener settingListener) {
        this.mSettingListener = settingListener;
    }

    public interface SettingListener {
        void changeSystemBright(Boolean isSystem, float brightness);

        void changeFontSize(int fontSize);

        void changeTypeFace(Typeface typeface);

        void changeBookBg(int type);

        void changeLineSpace(int lineSpace);

        void pickFont();
    }

}