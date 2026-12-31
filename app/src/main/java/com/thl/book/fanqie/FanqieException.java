package com.thl.book.fanqie;

import java.io.IOException;

/** 番茄账号接口的失败；message 可以直接给用户看，不含地址、Cookie 或口令。 */
public class FanqieException extends IOException {

    public enum Kind { EXPIRED, LIMITED, NETWORK, BAD, CANCELLED }

    public final Kind kind;

    public FanqieException(Kind kind) {
        super(text(kind));
        this.kind = kind;
    }

    /** 后面的书也一定会失败，应当停下整轮。 */
    boolean stopsAll() {
        return kind == Kind.EXPIRED || kind == Kind.LIMITED || kind == Kind.CANCELLED;
    }

    private static String text(Kind kind) {
        switch (kind) {
            case EXPIRED:   return "番茄登录过期了，请重新扫码登录";
            case LIMITED:   return "番茄限制了请求，请过十分钟再试";
            case NETWORK:   return "连接番茄失败，请检查网络";
            case CANCELLED: return "已取消";
            default:        return "番茄返回的内容不对，可能是接口变了";
        }
    }
}
