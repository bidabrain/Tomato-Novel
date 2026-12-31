package com.thl.book.fanqie;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** 登录 Cookie。只保存名字和值；内容不写日志。 */
final class FanqieCookies {

    private final Map<String, String> values = new LinkedHashMap<>();

    FanqieCookies(String header) {
        if (header == null) return;
        for (String pair : header.split("; ")) put(pair);
    }

    /** 收下一条 Set-Cookie：同名的换掉，清空或过期的删掉。 */
    synchronized void put(String setCookie) {
        String[] parts = setCookie.split(";");
        String pair = parts[0].trim();
        int eq = pair.indexOf('=');
        if (eq <= 0) return;
        for (int i = 0; i < pair.length(); i++) {
            char c = pair.charAt(i);
            if (c <= ' ' || c >= 127) return;
        }
        String name = pair.substring(0, eq);
        String value = pair.substring(eq + 1);
        // 这两条很长，只用于在不同网站之间共享登录，这里用不到
        if (name.startsWith("sid_ucp") || name.startsWith("ssid_ucp")) return;
        boolean drop = value.isEmpty();
        for (int i = 1; i < parts.length; i++) {
            String attr = parts[i].trim().toLowerCase(Locale.ROOT);
            if (attr.startsWith("max-age=0") || attr.startsWith("max-age=-")) drop = true;
        }
        values.remove(name);
        if (!drop) values.put(name, value);
    }

    synchronized String get(String name) {
        return values.get(name);
    }

    synchronized boolean signedIn() {
        return values.containsKey("sessionid") || values.containsKey("sessionid_ss");
    }

    synchronized String header() {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : values.entrySet()) {
            if (sb.length() > 0) sb.append("; ");
            sb.append(e.getKey()).append('=').append(e.getValue());
        }
        return sb.toString();
    }
}
