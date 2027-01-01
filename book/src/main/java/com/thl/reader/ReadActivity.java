package com.thl.reader;

import android.app.Activity;
import android.app.Dialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Point;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Message;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import android.util.Log;
import android.view.Display;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.Animation;
import android.view.animation.AnimationUtils;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.thl.reader.base.BaseActivity;
import com.thl.reader.db.BookList;
import com.thl.reader.dialog.PageModeDialog;
import com.thl.reader.dialog.SettingDialog;
import com.thl.reader.dialog.TtsDialog;
import com.thl.reader.util.BrightnessUtil;

import androidx.core.view.ViewCompat;

import androidx.core.view.WindowInsetsCompat;

import com.thl.reader.util.PageFactory;
import com.thl.reader.util.ReadingStatsManager;
import com.thl.reader.util.UiTheme;
import com.thl.reader.view.PageWidget;

import com.thl.reader.db.DB;

import java.io.IOException;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class ReadActivity extends BaseActivity implements View.OnClickListener {
    private static final String TAG = "ReadActivity";
    private final static String EXTRA_BOOK = "bookList";
    private final static int MESSAGE_CHANGEPROGRESS = 1;
    private final static int REQUEST_FONT_FILE = 101;

    private PageWidget bookpage;
    private TextView tv_progress;
    private TextView tv_time;
    private TextView tv_pre;
    private SeekBar sb_progress;
    private TextView tv_next;
    private TextView tv_directory;
    private TextView tv_dayornight;
    private TextView tv_pagemode;
    private TextView tv_setting;
    private View rl_bottom;
    private View appbar;
    /** 菜单和面板用的颜色：夜间模式是深色，其余跟随系统或墨水屏模式 */
    private Context sheetContext;

    private Config config;
    private WindowManager.LayoutParams lp;
    private BookList bookList;
    private PageFactory pageFactory;
    private int screenWidth, screenHeight;
    // popwindow是否显示
    private Boolean isShow = false;
    private SettingDialog mSettingDialog;
    private PageModeDialog mPageModeDialog;
    private TtsDialog mTtsDialog;
    private TtsManager mTtsManager;
    private TextView tv_listen;
    private Boolean mDayOrNight;

    // 接收电池信息更新的广播
    private BroadcastReceiver myReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent.getAction().equals(Intent.ACTION_BATTERY_CHANGED)) {
                Log.e(TAG, Intent.ACTION_BATTERY_CHANGED);
                int level = intent.getIntExtra("level", 0);
                pageFactory.updateBattery(level);
            } else if (intent.getAction().equals(Intent.ACTION_TIME_TICK)) {
                Log.e(TAG, Intent.ACTION_TIME_TICK);
                pageFactory.updateTime();
            }
        }
    };

    @Override
    public int getLayoutRes() {
        return R.layout.activity_read;
    }

    @Override
    protected void initData() {
        bookpage = (PageWidget) findViewById(R.id.bookpage);
        if (Build.VERSION.SDK_INT >= 14 && Build.VERSION.SDK_INT < 19) {
            bookpage.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }

        config = Config.getInstance();
        pageFactory = PageFactory.getInstance();

        IntentFilter mfilter = new IntentFilter();
        mfilter.addAction(Intent.ACTION_BATTERY_CHANGED);
        mfilter.addAction(Intent.ACTION_TIME_TICK);
        registerReceiver(myReceiver, mfilter);

        mTtsManager = new TtsManager(this, pageFactory, new TtsManager.TtsListener() {
            @Override
            public void onInitSuccess() { }

            @Override
            public void onInitFail() {
                Toast.makeText(ReadActivity.this,
                        "当前设备不支持中文语音，请在系统设置中安装中文 TTS 语音包",
                        Toast.LENGTH_LONG).show();
            }

            @Override
            public void onPlayStateChanged(boolean isPlaying) {
                if (mTtsDialog != null) mTtsDialog.setPlayState(isPlaying);
                showListenState();
            }

            @Override
            public void onPageSync(long absPosition) {
                pageFactory.changeChapter(absPosition);
            }

            @Override
            public void onEngineChanged(boolean isEdge) {
                if (mTtsDialog != null) mTtsDialog.setEngine(isEdge);
            }

            @Override
            public void onEdgeTtsFallback() {
                Toast.makeText(ReadActivity.this,
                        "Edge TTS 连接失败，已自动切换到系统 TTS",
                        Toast.LENGTH_LONG).show();
            }
        });

        //获取屏幕宽高
        WindowManager manage = getWindowManager();
        Display display = manage.getDefaultDisplay();
        Point displaysize = new Point();
        display.getSize(displaysize);
        screenWidth = displaysize.x;
        screenHeight = displaysize.y;
        //保持屏幕常亮（墨水屏模式下不常亮，节省前光）
        if (!config.isEinkMode()) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        //隐藏
        hideSystemUI();
        //改变屏幕亮度
        if (!config.isSystemLight()) {
            BrightnessUtil.setBrightness(this, config.getLight());
        }
        //获取intent中的携带的信息
        Intent intent = getIntent();
        bookList = (BookList) intent.getSerializableExtra(EXTRA_BOOK);

        // Clear the "新+X章" update badge when the user opens the book to read
        if (bookList.getMsg() != null && bookList.getMsg().contains("（新+")) {
            String cleanMsg = bookList.getMsg().replaceAll("（新\\+\\d+）", "");
            bookList.setMsg(cleanMsg);
            new Thread(() -> DB.bookList().updateCharsetAndMsg(bookList.getId(), null, cleanMsg)).start();
        }

        bookpage.setPageMode(config.getPageMode());
        bookpage.setSingleHandMode(config.isSingleHandMode());
        pageFactory.setPageWidget(bookpage);
        // 书页铺满全屏，底栏要让开系统导航栏。菜单打开时父布局会吃掉这个边距，所以取窗口的原始值
        ViewCompat.setOnApplyWindowInsetsListener(bookpage, (v, insets) -> {
            WindowInsetsCompat root = ViewCompat.getRootWindowInsets(v);
            int bottom = (root != null ? root : insets)
                    .getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
            PageWidget page = (PageWidget) v;
            pageFactory.updateScreenSize(page.getScreenWidth(), page.getScreenHeight() - bottom);
            return insets;
        });

        try {
            pageFactory.openBook(bookList);
        } catch (IOException e) {
            e.printStackTrace();
            Toast.makeText(this, "打开电子书失败", Toast.LENGTH_SHORT).show();
        }
        buildMenus();
        UiTheme.pageNavigationBar(getWindow(), pageFactory.getBookPageBg(), true);

        // 主界面已开启墨水屏模式：openBook() 完成后再应用，避免 PageWidget 初始化前调用崩溃
        if (config.isEinkMode()) {
            bookpage.setPageMode(Config.PAGE_MODE_NONE);
            bookpage.post(() -> {
                pageFactory.changeBookBg(Config.BOOK_BG_5);
                if (!isShow) UiTheme.pageNavigationBar(getWindow(), pageFactory.getBookPageBg(), true);
            });
        }
    }

    /** 放上阅读菜单和三个面板。切换日夜时按新的颜色重新放一遍。 */
    private void buildMenus() {
        mDayOrNight = config.getDayOrNight();
        sheetContext = UiTheme.sheet(this, mDayOrNight && !config.isEinkMode());

        ViewGroup container = findViewById(R.id.menu_container);
        container.removeAllViews();
        LayoutInflater.from(sheetContext).inflate(R.layout.read_menu, container, true);
        tv_progress = findViewById(R.id.tv_progress);
        tv_time = findViewById(R.id.tv_time);
        tv_pre = findViewById(R.id.tv_pre);
        sb_progress = findViewById(R.id.sb_progress);
        tv_next = findViewById(R.id.tv_next);
        tv_directory = findViewById(R.id.tv_directory);
        tv_dayornight = findViewById(R.id.tv_dayornight);
        tv_pagemode = findViewById(R.id.tv_pagemode);
        tv_listen = findViewById(R.id.tv_listen);
        tv_setting = findViewById(R.id.tv_setting);
        rl_bottom = findViewById(R.id.rl_bottom);
        appbar = findViewById(R.id.appbar);
        setPageTitle(bookList.getBookname());
        ViewCompat.setOnApplyWindowInsetsListener(appbar, (v, insets) -> {
            v.setPadding(0, insets.getInsets(WindowInsetsCompat.Type.statusBars()
                    | WindowInsetsCompat.Type.displayCutout()).top, 0, 0);
            return insets;
        });
        ViewCompat.requestApplyInsets(appbar);

        tv_dayornight.setText(mDayOrNight ? R.string.read_setting_day : R.string.read_setting_night);
        tv_dayornight.setCompoundDrawablesWithIntrinsicBounds(
                null, sheetContext.getResources().getDrawable(
                        mDayOrNight ? R.drawable.ic_day : R.drawable.ic_night), null, null);
        showListenState();

        TtsDialog oldTts = mTtsDialog;
        mSettingDialog = new SettingDialog(sheetContext);
        mPageModeDialog = new PageModeDialog(sheetContext);
        mTtsDialog = new TtsDialog(sheetContext);
        mTtsDialog.setTtsListener(new TtsDialog.TtsListener() {
            @Override
            public void onPlay() { mTtsManager.resume(); }

            @Override
            public void onPause() { mTtsManager.pause(); }

            @Override
            public void onPrevChapter() { mTtsManager.prevChapter(); }

            @Override
            public void onNextChapter() { mTtsManager.nextChapter(); }

            @Override
            public void onSpeedChange(float speed) { mTtsManager.setSpeed(speed); }

            @Override
            public void onEngineSwitch(boolean useEdge) { mTtsManager.switchEngine(useEdge); }
        });
        if (oldTts != null) mTtsDialog.copyState(oldTts);
        // 同步对话框中的引擎高亮
        mTtsDialog.setEngine(Config.getInstance().isEdgeTts());
        // 面板打开时导航栏跟面板同色，关掉后换回书页的颜色
        for (Dialog panel : new Dialog[]{mSettingDialog, mPageModeDialog, mTtsDialog}) {
            panel.setOnShowListener(d -> UiTheme.pageNavigationBar(
                    getWindow(), sheetContext.getResources().getColor(R.color.bg_card), false));
            panel.setOnDismissListener(d ->
                    UiTheme.pageNavigationBar(getWindow(), pageFactory.getBookPageBg(), true));
        }
        initMenuListener();
    }

    private void showListenState() {
        if (tv_listen == null) return;
        tv_listen.setTextColor(sheetContext.getResources().getColor(
                mTtsManager != null && mTtsManager.isPlaying() ? R.color.colorAccent : R.color.text_primary));
    }

    private void initMenuListener() {
        findViewById(R.id.tv_pre).setOnClickListener(this);
        findViewById(R.id.tv_next).setOnClickListener(this);
        findViewById(R.id.tv_directory).setOnClickListener(this);
        findViewById(R.id.tv_dayornight).setOnClickListener(this);
        findViewById(R.id.tv_pagemode).setOnClickListener(this);
        findViewById(R.id.tv_setting).setOnClickListener(this);
        findViewById(R.id.tv_listen).setOnClickListener(this);

        sb_progress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            float pro;

            // 触发操作，拖动
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                pro = (float) (progress / 10000.0);
                showProgress(pro);
            }

            // 表示进度条刚开始拖动，开始拖动时候触发的操作
            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {

            }

            // 停止拖动时候
            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                pageFactory.changeProgress(pro);
            }
        });
        mPageModeDialog.setOnCancelListener(new DialogInterface.OnCancelListener() {
            @Override
            public void onCancel(DialogInterface dialog) {
                hideSystemUI();
            }
        });
        mPageModeDialog.setPageModeListener(new PageModeDialog.PageModeListener() {
            @Override
            public void changePageMode(int pageMode) {
                bookpage.setPageMode(pageMode);
            }
        });
        mPageModeDialog.setSingleHandListener(new PageModeDialog.SingleHandListener() {
            @Override
            public void onSingleHandChanged(boolean enabled) {
                bookpage.setSingleHandMode(enabled);
            }
        });
        mSettingDialog.setOnCancelListener(new DialogInterface.OnCancelListener() {
            @Override
            public void onCancel(DialogInterface dialog) {
                hideSystemUI();
            }
        });
        mSettingDialog.setSettingListener(new SettingDialog.SettingListener() {
            @Override
            public void changeSystemBright(Boolean isSystem, float brightness) {
                if (!isSystem) {
                    BrightnessUtil.setBrightness(ReadActivity.this, brightness);
                } else {
                    int bh = BrightnessUtil.getScreenBrightness(ReadActivity.this);
                    BrightnessUtil.setBrightness(ReadActivity.this, bh);
                }
            }

            @Override
            public void changeFontSize(int fontSize) {
                pageFactory.changeFontSize(fontSize);
            }

            @Override
            public void changeTypeFace(Typeface typeface) {
                pageFactory.changeTypeface(typeface);
            }

            @Override
            public void changeBookBg(int type) {
                pageFactory.changeBookBg(type);
            }

            @Override
            public void changeLineSpace(int lineSpace) {
                pageFactory.changeLineSpace(lineSpace);
            }

            @Override
            public void pickFont() {
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                        "font/ttf", "font/otf",
                        "application/x-font-ttf", "application/x-font-otf",
                        "application/octet-stream"
                });
                startActivityForResult(intent, REQUEST_FONT_FILE);
            }
        });
    }

    @Override
    protected void initListener() {
        pageFactory.setPageEvent(new PageFactory.PageEvent() {
            @Override
            public void changeProgress(float progress) {
                Message message = new Message();
                message.what = MESSAGE_CHANGEPROGRESS;
                message.obj = progress;
                mHandler.sendMessage(message);
            }
        });

        bookpage.setTouchListener(new PageWidget.TouchListener() {
            @Override
            public void center() {
                if (isShow) {
                    hideReadSetting();
                } else {
                    showReadSetting();
                }
            }

            @Override
            public Boolean prePage() {
                if (isShow) {
                    return false;
                }

                pageFactory.prePage();
                if (pageFactory.isfirstPage()) {
                    return false;
                }
                if (mTtsManager != null && mTtsManager.isPlaying()) {
                    mTtsManager.seekToCurrentPage();
                }
                return true;
            }

            @Override
            public Boolean nextPage() {
                Log.e("setTouchListener", "nextPage");
                if (isShow) {
                    return false;
                }
                if (pageFactory.islastPage()) {
                    // 已提示过最后一页，再划一次退出
                    finish();
                    return false;
                }
                pageFactory.nextPage();
                if (pageFactory.islastPage()) {
                    return false;
                }
                if (mTtsManager != null && mTtsManager.isPlaying()) {
                    mTtsManager.seekToCurrentPage();
                }
                return true;
            }

            @Override
            public void cancel() {
                pageFactory.cancelPage();
            }
        });

    }

    private Handler mHandler = new Handler() {
        @Override
        public void handleMessage(Message msg) {
            super.handleMessage(msg);
            switch (msg.what) {
                case MESSAGE_CHANGEPROGRESS:
                    float progress = (float) msg.obj;
                    setSeekBarProgress(progress);
                    break;
            }
        }
    };


    @Override
    protected void onResume() {
        super.onResume();
        if (!isShow) {
            hideSystemUI();
        }
        ReadingStatsManager.recordStart(this);
    }

    @Override
    protected void onStop() {
        super.onStop();
        ReadingStatsManager.recordStop(this);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_FONT_FILE && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri == null) return;
            try {
                // 将字体文件复制到 app 私有目录
                File fontsDir = new File(getFilesDir(), "fonts");
                if (!fontsDir.exists()) fontsDir.mkdirs();

                String fileName = uri.getLastPathSegment();
                if (fileName != null && fileName.contains("/")) {
                    fileName = fileName.substring(fileName.lastIndexOf('/') + 1);
                }
                if (fileName == null || fileName.isEmpty()) fileName = "custom_font.ttf";

                File destFile = new File(fontsDir, fileName);
                try (InputStream in = getContentResolver().openInputStream(uri);
                     FileOutputStream out = new FileOutputStream(destFile)) {
                    byte[] buf = new byte[4096];
                    int len;
                    while ((len = in.read(buf)) > 0) out.write(buf, 0, len);
                }

                Typeface typeface = Typeface.createFromFile(destFile);
                config.setTypeface(destFile.getAbsolutePath());
                pageFactory.changeTypeface(typeface);

                // 更新弹窗显示的字体名
                String displayName = fileName.contains(".")
                        ? fileName.substring(0, fileName.lastIndexOf('.'))
                        : fileName;
                mSettingDialog.setFontName(displayName);

            } catch (Exception e) {
                Toast.makeText(this, "字体加载失败：" + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (mTtsManager != null) mTtsManager.destroy();
        pageFactory.clear();
        bookpage = null;
        unregisterReceiver(myReceiver);
    }

    @Override
    public void onBackPressed() {
        if (mSettingDialog != null && mSettingDialog.isShowing()) {
            mSettingDialog.hide();
            return;
        }
        if (mPageModeDialog != null && mPageModeDialog.isShowing()) {
            mPageModeDialog.hide();
            return;
        }
        if (isShow) {
            hideReadSetting();
            return;
        }
        finish();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            onBackPressed();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    public static boolean openBook(final BookList bookList, Activity context) {
        if (bookList == null) {
            throw new NullPointerException("BookList can not be null");
        }

        Intent intent = new Intent(context, ReadActivity.class);
        intent.putExtra(EXTRA_BOOK, bookList);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        context.overridePendingTransition(R.anim.in_from_right, R.anim.out_to_left);
        context.startActivity(intent);
        return true;
    }

    /**
     * 隐藏菜单。沉浸式阅读
     */
    private void hideSystemUI() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_FULLSCREEN // hide status bar
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        );
        UiTheme.pageNavigationBar(getWindow(), pageFactory.getBookPageBg(), true);
    }

    private void showSystemUI() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        );
        UiTheme.bars(getWindow(), sheetContext, R.color.bg_card);
    }

    //显示书本进度
    public void showProgress(float progress) {
        setProgress(progress);
    }

    //改变显示模式
    public void changeDayOrNight() {
        config.setDayOrNight(!mDayOrNight);
        int progress = sb_progress.getProgress();
        pageFactory.setDayOrNight(!mDayOrNight);
        buildMenus();
        sb_progress.setProgress(progress);
        showReadSetting(false);
    }

    private void setProgress(float progress) {
        DecimalFormat decimalFormat = new DecimalFormat("0.0");
        String p = decimalFormat.format(progress * 100.0);//format 返回的是字符串
        tv_progress.setText(p + "%");
    }

    public void setSeekBarProgress(float progress) {
        sb_progress.setProgress((int) (progress * 10000));
    }

    private void showReadSetting() {
        showReadSetting(!config.isEinkMode());
    }

    private void showReadSetting(boolean animate) {
        isShow = true;
        tv_time.setText(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date()));
        showSystemUI();
        if (animate) {
            Animation topAnim = AnimationUtils.loadAnimation(this, R.anim.dialog_top_enter);
            rl_bottom.startAnimation(topAnim);
            appbar.startAnimation(topAnim);
        }
        rl_bottom.setVisibility(View.VISIBLE);
        appbar.setVisibility(View.VISIBLE);
    }

    private void hideReadSetting() {
        isShow = false;
        if (!config.isEinkMode()) {
            Animation topAnim = AnimationUtils.loadAnimation(this, R.anim.dialog_top_exit);
            if (rl_bottom.getVisibility() == View.VISIBLE) {
                rl_bottom.startAnimation(topAnim);
            }
            if (appbar.getVisibility() == View.VISIBLE) {
                appbar.startAnimation(topAnim);
            }
        }
        rl_bottom.setVisibility(View.GONE);
        appbar.setVisibility(View.GONE);
        hideSystemUI();
    }

    public void onClick(View view) {
        int i = view.getId();
        if (i == R.id.tv_pre) {
            pageFactory.preChapter();

        } else if (i == R.id.tv_next) {
            pageFactory.nextChapter();

        } else if (i == R.id.tv_directory) {
            Intent intent = new Intent(ReadActivity.this, CatalogActivity.class);
            startActivity(intent);

        } else if (i == R.id.tv_dayornight) {
            if (config.isEinkMode()) {
                Toast.makeText(this, "墨水屏模式已开启，夜间模式已锁定", Toast.LENGTH_SHORT).show();
            } else {
                changeDayOrNight();
            }

        } else if (i == R.id.tv_pagemode) {
            hideReadSetting();
            mPageModeDialog.show();

        } else if (i == R.id.tv_setting) {
            hideReadSetting();
            mSettingDialog.show();

        } else if (i == R.id.tv_listen) {
            hideReadSetting();
            if (!Config.getInstance().isTtsNoticeShown()) {
                showEdgeTtsNoticeDialog();
            } else {
                openTtsDialog();
            }

        }
    }

    private void showEdgeTtsNoticeDialog() {
        UiTheme.show(new androidx.appcompat.app.AlertDialog.Builder(sheetContext)
                .setTitle("听书提示")
                .setMessage("在线朗读（Edge TTS）使用微软服务，需要消耗流量，建议在 Wi-Fi 环境下使用。\n\n是否使用在线朗读？")
                .setPositiveButton("Edge TTS（在线）", (dialog, which) -> {
                    Config.getInstance().setTtsNoticeShown();
                    Config.getInstance().setEdgeTts(true);
                    mTtsManager.switchEngine(true);
                    openTtsDialog();
                })
                .setNegativeButton("系统 TTS（离线）", (dialog, which) -> {
                    Config.getInstance().setTtsNoticeShown();
                    Config.getInstance().setEdgeTts(false);
                    mTtsManager.switchEngine(false);
                    openTtsDialog();
                })
                .setCancelable(true));
    }

    private void openTtsDialog() {
        mTtsDialog.setPlayState(mTtsManager.isPlaying());
        mTtsDialog.show();
        if (!mTtsManager.isPlaying() && !mTtsManager.isInitialized()) {
            // TTS 尚未初始化完成，等待回调
        } else if (!mTtsManager.isPlaying()) {
            mTtsManager.play();
        }
    }
}
