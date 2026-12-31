package com.thl.book.fanqie;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 带登录 Cookie 的请求。Cookie 和 csrf 口令只发给 fanqienovel.com 的 HTTPS 地址，
 * 也只收它发来的 Cookie；跳转逐步检查，不是 HTTPS 就停下。
 */
class FanqieWeb {

    static final String SITE = "https://fanqienovel.com";
    private static final String HOST = "fanqienovel.com";
    private static final int MAX_HOPS = 8;
    private static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

    /** 发一次请求，不跟随跳转。测试里换成假服务器。 */
    interface Transport {
        Reply send(String url, Map<String, String> headers, String jsonBody) throws IOException;
    }

    static final class Reply {
        int code = 200;
        String location;
        String body = "";
        final List<String> setCookies = new ArrayList<>();
    }

    private final Transport transport;
    final FanqieCookies cookies;

    FanqieWeb(Transport transport, FanqieCookies cookies) {
        this.transport = transport;
        this.cookies = cookies;
    }

    /** jsonBody 为 null 时是 GET。 */
    String request(String url, String jsonBody) throws FanqieException {
        for (int hop = 0; hop < MAX_HOPS; hop++) {
            URI at = parse(url);
            boolean ours = isSite(at);
            // 要提交的内容只交给番茄
            if (jsonBody != null && !ours) throw new FanqieException(FanqieException.Kind.BAD);
            Map<String, String> headers = new LinkedHashMap<>();
            headers.put("User-Agent", UA);
            headers.put("Accept", "application/json, text/plain, */*");
            if (ours) {
                headers.put("Referer", SITE + "/main/writer/login");
                headers.put("Origin", SITE);
                String cookie = cookies.header();
                if (!cookie.isEmpty()) headers.put("Cookie", cookie);
                String csrf = cookies.get("passport_csrf_token");
                if (csrf != null) headers.put("x-tt-passport-csrf-token", csrf);
            }
            Reply reply;
            try {
                reply = transport.send(url, headers, jsonBody);
            } catch (IOException e) {
                throw new FanqieException(FanqieException.Kind.NETWORK);
            }
            if (ours) for (String c : reply.setCookies) cookies.put(c);
            if (reply.code >= 300 && reply.code < 400 && reply.location != null) {
                if (jsonBody != null) throw new FanqieException(FanqieException.Kind.BAD);
                try {
                    url = at.resolve(reply.location).toString();
                } catch (IllegalArgumentException e) {
                    throw new FanqieException(FanqieException.Kind.BAD);
                }
                continue;
            }
            if (reply.code != 200) throw new FanqieException(FanqieException.Kind.BAD);
            return reply.body;
        }
        throw new FanqieException(FanqieException.Kind.BAD);
    }

    private static URI parse(String url) throws FanqieException {
        try {
            URI uri = new URI(url);
            if ("https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                    && uri.getUserInfo() == null) return uri;
        } catch (java.net.URISyntaxException ignored) {}
        throw new FanqieException(FanqieException.Kind.BAD);
    }

    static boolean isSite(URI uri) {
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        return (host.equals(HOST) || host.endsWith("." + HOST))
                && (uri.getPort() == -1 || uri.getPort() == 443);
    }
}
