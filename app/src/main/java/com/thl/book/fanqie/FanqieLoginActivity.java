package com.thl.book.fanqie;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Base64;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import com.thl.book.R;
import com.thl.book.base.BaseActivity;

import java.io.IOException;

/** 扫码登录：显示二维码，用另一台设备上的番茄小说 App 扫。 */
public class FanqieLoginActivity extends BaseActivity {

    private final Handler handler = new Handler(Looper.getMainLooper());
    private ImageView qr;
    private TextView status, renew;
    private QrLogin login;
    private Thread worker;
    private long validUntil;
    private boolean scanned;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (scanned || validUntil == 0) return;
            long left = (validUntil - SystemClock.elapsedRealtime() + 999) / 1000;
            if (left <= 0) {
                status.setText("二维码过期了，正在换一张…");
                return;
            }
            status.setText("二维码还有 " + left + " 秒有效，过期会自动换新");
            // 墨水屏少刷新
            handler.postDelayed(this, Eink.on(FanqieLoginActivity.this) ? 10_000 : 1000);
        }
    };

    @Override
    protected int initLayout() {
        return R.layout.activity_fanqie_login;
    }

    @Override
    protected void initView() {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        findViewById(R.id.iv_back).setOnClickListener(v -> finish());
        qr = findViewById(R.id.iv_qr);
        status = findViewById(R.id.tv_status);
        renew = findViewById(R.id.btn_renew);
        Eink.apply(findViewById(R.id.root));
        Eink.button(renew, true);
        renew.setOnClickListener(v -> {
            if (worker != null) {
                stopClock();
                status.setText("正在换一张…");
                renew.setVisibility(View.INVISIBLE);
                login.renew();
            } else {
                start();
            }
        });
    }

    @Override
    protected void initData(Bundle savedInstanceState) {
        if (!FanqieAccount.isSupported()) {
            status.setText("番茄账号功能需要安卓 6 以上");
            return;
        }
        start();
    }

    private void start() {
        stopClock();
        status.setText("正在获取二维码…");
        renew.setVisibility(View.INVISIBLE);
        FanqieCookies cookies = new FanqieCookies(null);
        FanqieApiCalls api = new FanqieApiCalls(new FanqieWeb(new OkTransport(), cookies), Thread::sleep);
        login = new QrLogin(api, SystemClock::elapsedRealtime, new QrLogin.Listener() {
            @Override public void onCode(String image, long validMs) {
                Bitmap bitmap = decode(image);
                long until = SystemClock.elapsedRealtime() + validMs;
                ui(() -> showCode(bitmap, until));
            }

            @Override public void onScanned() {
                ui(() -> {
                    scanned = true;
                    renew.setVisibility(View.INVISIBLE);
                    status.setText("已扫码，请在那台设备上点确认登录");
                });
            }
        });
        final QrLogin job = login;
        worker = new Thread(() -> {
            String error;
            try {
                String[] user = job.run();
                if (user == null) {
                    error = "一直没有扫码，已经停止。点下面重新获取";
                } else if (Thread.currentThread().isInterrupted()) {
                    return;
                } else {
                    FanqieAccount.saveLogin(getApplicationContext(), cookies, user);
                    ui(this::done);
                    return;
                }
            } catch (FanqieException e) {
                if (e.kind == FanqieException.Kind.CANCELLED) return;
                error = e.kind == FanqieException.Kind.NETWORK ? e.getMessage() : "登录没有成功，请重试";
            } catch (IOException e) {
                error = "登录信息没能保存到本机，请重试";
            }
            final String message = error;
            ui(() -> {
                worker = null;
                stopClock();
                qr.setImageDrawable(null);
                status.setText(message);
                renew.setText("重新获取");
                renew.setVisibility(View.VISIBLE);
            });
        }, "fanqie-login");
        worker.start();
    }

    private void showCode(Bitmap bitmap, long until) {
        if (bitmap == null) {
            status.setText("二维码显示不出来，请换一张");
        } else {
            scanned = false;
            validUntil = until;
            qr.setImageBitmap(bitmap);
            handler.removeCallbacks(tick);
            tick.run();
        }
        renew.setText("换一张");
        renew.setVisibility(View.VISIBLE);
    }

    private void stopClock() {
        validUntil = 0;
        scanned = false;
        handler.removeCallbacks(tick);
    }

    private void done() {
        Toast.makeText(this, "已登录：" + FanqieAccount.getName(this), Toast.LENGTH_SHORT).show();
        startActivity(new Intent(this, AccountShelfActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));
        finish();
    }

    private static Bitmap decode(String image) {
        try {
            byte[] png = Base64.decode(image.substring(image.indexOf(',') + 1), Base64.DEFAULT);
            return BitmapFactory.decodeByteArray(png, 0, png.length);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private void ui(Runnable r) {
        runOnUiThread(() -> {
            if (!isDestroyed() && !isFinishing()) r.run();
        });
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (worker != null) worker.interrupt();
        super.onDestroy();
    }
}
