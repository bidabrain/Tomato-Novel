package com.thl.book.fanqie;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.thl.book.fanqie.FanqieException.Kind;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class LoginTest {

    private final FakeSite site = new FakeSite();
    private final FanqieCookies cookies = new FanqieCookies(null);
    private final List<String> events = new ArrayList<>();
    private long now;
    private final QrLogin login = new QrLogin(
            new FanqieApiCalls(new FanqieWeb(site, cookies), ms -> now += ms), () -> now,
            new QrLogin.Listener() {
                @Override public void onCode(String image, long validMs) { events.add("code " + image); }
                @Override public void onScanned() { events.add("scanned"); }
            });

    private static String state(String status, String redirect) {
        return "{\"data\":{\"status\":\"" + status + "\",\"redirect_url\":\"" + redirect + "\"}}";
    }

    private void code() {
        site.on("get_qrcode", "{\"data\":{\"token\":\"token-0001\",\"qrcode\":\"PNG\",\"qrcode_index_url\":\"https://x\"}}")
                .setCookies.add("passport_csrf_token=csrf1; Path=/");
        site.on("/api/user/info", "{\"code\":0,\"data\":{\"id\":\"55\",\"name\":\"名字\"}}");
    }

    @Test
    public void followsRedirectForCookies() throws FanqieException {
        code();
        site.on("check_qrconnect", state("new", ""));
        site.on("check_qrconnect", state("scanned", ""));
        site.on("check_qrconnect", state("confirmed", "https://sso.other.test/go"));
        FanqieWeb.Reply hop = site.on("sso.other.test", "");
        hop.code = 302;
        hop.location = "https://fanqienovel.com/callback";
        hop.setCookies.add("sessionid=evil");
        site.on("/callback", "").setCookies.add("sessionid=good; HttpOnly");
        assertEquals("55", login.run()[0]);
        assertEquals("good", cookies.get("sessionid"));
        assertEquals(2, events.size());
        for (FakeSite.Request r : site.requests) {
            if (r.url.contains("other.test")) {
                assertNull(r.headers.get("Cookie"));
                assertNull(r.headers.get("x-tt-passport-csrf-token"));
            } else if (r.url.contains("check_qrconnect")) {
                assertEquals("csrf1", r.headers.get("x-tt-passport-csrf-token"));
            }
        }
    }

    @Test
    public void renewsExpiredCodesThenGivesUp() throws FanqieException {
        code();
        site.on("check_qrconnect", state("expired", ""));
        assertNull(login.run());
        assertEquals(QrLogin.MAX_CODES, events.size());
        // 一直是 new：到时间自己换
        site.clear("check_qrconnect");
        site.on("check_qrconnect", state("new", ""));
        events.clear();
        assertNull(login.run());
        assertEquals(QrLogin.MAX_CODES, events.size());
        assertEquals(0, site.count("/api/user/info"));
    }

    @Test
    public void confirmedWithoutSessionFails() {
        code();
        site.on("check_qrconnect", state("confirmed", ""));
        FanqieJsonTest.fails(Kind.BAD, login::run);
    }

    @Test
    public void cookiesOnlyGoToFanqie() throws FanqieException {
        FanqieWeb web = new FanqieWeb(site, new FanqieCookies("sessionid=s"));
        site.on("", "ok");
        for (String url : new String[]{"https://fanqienovel.com.evil.test/", "https://evilfanqienovel.com/",
                "https://fanqienovel.com:8443/", "https://www.fanqienovel.com/"}) web.request(url, null);
        assertNull(site.requests.get(0).headers.get("Cookie"));
        assertNull(site.requests.get(1).headers.get("Cookie"));
        assertNull(site.requests.get(2).headers.get("Cookie"));
        assertEquals("sessionid=s", site.requests.get(3).headers.get("Cookie"));
        int before = site.requests.size();
        FanqieJsonTest.fails(Kind.BAD, () -> web.request("http://fanqienovel.com/", null));
        FanqieJsonTest.fails(Kind.BAD, () -> web.request("https://user@fanqienovel.com/", null));
        FanqieJsonTest.fails(Kind.BAD, () -> web.request("https://other.test/", "{}"));
        assertEquals(before, site.requests.size());
        assertTrue(before == 4);
    }

    @Test
    public void redirectToPlainHttpStops() {
        FanqieWeb web = new FanqieWeb(site, new FanqieCookies("sessionid=s"));
        FanqieWeb.Reply r = site.on("/a", "");
        r.code = 302;
        r.location = "http://fanqienovel.com/b";
        FanqieJsonTest.fails(Kind.BAD, () -> web.request("https://fanqienovel.com/a", null));
        assertEquals(1, site.requests.size());
    }
}
