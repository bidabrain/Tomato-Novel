package com.thl.book.fanqie;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/** 账号专用的连接：不自动跟随跳转，不带缓存和日志，不和其他请求共用。 */
final class OkTransport implements FanqieWeb.Transport {

    private static final long MAX_BODY = 16L * 1024 * 1024;

    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build();

    @Override
    public FanqieWeb.Reply send(String url, Map<String, String> headers, String jsonBody) throws IOException {
        Request.Builder b = new Request.Builder().url(url);
        for (Map.Entry<String, String> h : headers.entrySet()) b.header(h.getKey(), h.getValue());
        if (jsonBody != null) b.post(RequestBody.create(jsonBody, MediaType.get("application/json; charset=utf-8")));
        try (Response r = CLIENT.newCall(b.build()).execute()) {
            FanqieWeb.Reply reply = new FanqieWeb.Reply();
            reply.code = r.code();
            reply.location = r.header("Location");
            reply.setCookies.addAll(r.headers("Set-Cookie"));
            if (r.body() != null) {
                okio.BufferedSource source = r.body().source();
                if (source.request(MAX_BODY + 1)) throw new IOException("too large");
                reply.body = r.body().string();
            }
            return reply;
        }
    }
}
