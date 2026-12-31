package com.thl.book.fanqie;

import com.google.gson.JsonObject;

/** 扫码登录：取二维码、等另一台设备上的番茄 App 确认、收下登录 Cookie、取账号信息。 */
final class QrLogin {

    static final long LIVE_MS = 55_000;             // 番茄的二维码约 57 秒失效
    private static final long CONFIRM_MS = 60_000;  // 扫了以后等确认的时间
    private static final long POLL_MS = 1500;
    static final int MAX_CODES = 10;                // 没人扫时最多换这么多张

    private static final String PASSPORT = "passport_jssdk_version=3.0.16&passport_jssdk_type=normal"
            + "&aid=2503&language=zh&account_sdk_source=web";
    private static final String NEXT = "&next=https%3A%2F%2Ffanqienovel.com%2F";

    interface Listener {
        /** image 是 base64 的 PNG；到 validMs 之后会换新的。 */
        void onCode(String image, long validMs);
        void onScanned();
    }

    interface Clock {
        long now();
    }

    private final FanqieApiCalls api;
    private final Clock clock;
    private final Listener listener;
    private volatile boolean renew;

    QrLogin(FanqieApiCalls api, Clock clock, Listener listener) {
        this.api = api;
        this.clock = clock;
        this.listener = listener;
    }

    /** 换一张。 */
    void renew() {
        renew = true;
    }

    /** 返回 {账号 ID, 昵称}；一直没人扫返回 null。 */
    String[] run() throws FanqieException {
        for (int i = 0; i < MAX_CODES; i++) {
            renew = false;
            JsonObject data = FanqieJson.passport(api.web.request(FanqieWeb.SITE
                    + "/passport/web/get_qrcode/?" + PASSPORT + "&need_logo=false" + NEXT, null));
            String token = FanqieJson.text(data, "token");
            String image = FanqieJson.text(data, "qrcode");
            if (!token.matches("[A-Za-z0-9_.-]{8,200}") || image.isEmpty())
                throw new FanqieException(FanqieException.Kind.BAD);
            listener.onCode(image, LIVE_MS);
            if (waitForPhone(token)) return api.user();
        }
        return null;
    }

    /** true 是登录成功；false 是这张码不能用了，要换一张。 */
    private boolean waitForPhone(String token) throws FanqieException {
        long until = clock.now() + LIVE_MS;
        boolean scanned = false;
        int drops = 0;
        while (true) {
            api.pause(POLL_MS);
            if (renew || clock.now() > until) return false;
            JsonObject data;
            try {
                data = FanqieJson.passport(api.web.request(FanqieWeb.SITE
                        + "/passport/web/check_qrconnect/?" + PASSPORT + "&token=" + token + NEXT, null));
                drops = 0;
            } catch (FanqieException e) {
                if (++drops >= 5) throw e;
                continue;
            }
            String status = FanqieJson.text(data, "status");
            if ("expired".equals(status)) return false;
            if ("scanned".equals(status) && !scanned) {
                scanned = true;
                until = clock.now() + CONFIRM_MS;
                listener.onScanned();
            }
            if (!"confirmed".equals(status) && !"success".equals(status)) continue;
            // 登录 Cookie 有时在这个回应里，有时要跟着给的地址走一趟
            String redirect = FanqieJson.text(data, "redirect_url");
            if (!api.web.cookies.signedIn() && !redirect.isEmpty()) {
                try {
                    api.web.request(redirect, null);
                } catch (FanqieException ignored) {
                    // 只要途中收到了 Cookie 就行，最后一页打不开没关系
                }
            }
            if (!api.web.cookies.signedIn()) throw new FanqieException(FanqieException.Kind.BAD);
            return true;
        }
    }

    static void logout(FanqieWeb web) throws FanqieException {
        web.request(FanqieWeb.SITE + "/passport/web/logout/?" + PASSPORT + NEXT, null);
    }
}
