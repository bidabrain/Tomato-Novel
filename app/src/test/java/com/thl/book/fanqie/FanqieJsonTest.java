package com.thl.book.fanqie;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.thl.book.fanqie.FanqieException.Kind;

import org.junit.Test;

import java.util.Arrays;
import java.util.Map;

public class FanqieJsonTest {

    interface Call {
        void run() throws FanqieException;
    }

    static void fails(Kind kind, Call call) {
        try {
            call.run();
        } catch (FanqieException e) {
            assertEquals(kind, e.kind);
            return;
        }
        fail("should fail with " + kind);
    }

    @Test
    public void status() throws FanqieException {
        FanqieJson.check("{\"code\":0}");
        fails(Kind.LIMITED, () -> FanqieJson.check("{\"code\":100}"));
        fails(Kind.EXPIRED, () -> FanqieJson.check("{\"code\":101119}"));
        fails(Kind.EXPIRED, () -> FanqieJson.check("{\"code\":\"101108\"}"));
        fails(Kind.EXPIRED, () -> FanqieJson.check("{\"code\":-1,\"message\":\"请先登录\"}"));
        for (String bad : new String[]{"{\"code\":5}", "<html>", "{}", "", "[]", "{\"code\":"})
            fails(Kind.BAD, () -> FanqieJson.check(bad));
    }

    @Test
    public void shelf() throws FanqieException {
        assertEquals(Arrays.asList("71", "73"), FanqieJson.shelfIds("{\"code\":0,\"data\":{\"book_shelf_info\":["
                + "{\"book_id\":\"71\",\"book_type\":0},{\"book_id\":\"72\",\"book_type\":1},"
                + "{\"book_id\":\"../3\",\"book_type\":0},{\"book_id\":\"73\",\"book_type\":\"0\"},{\"book_id\":\"71\",\"book_type\":0}]}}"));
        assertTrue(FanqieJson.shelfIds("{\"code\":0,\"data\":[]}").isEmpty());
        // 坏回应不能当成空书架
        fails(Kind.BAD, () -> FanqieJson.shelfIds("{\"code\":0,\"data\":null}"));
        fails(Kind.BAD, () -> FanqieJson.shelfIds("{\"code\":0,\"data\":{}}"));
        fails(Kind.EXPIRED, () -> FanqieJson.shelfIds("{\"code\":101119,\"data\":[]}"));

        Map<String, CloudBook> d = FanqieJson.details("{\"code\":0,\"data\":{\"detail_list\":["
                + "{\"book_id\":\"71\",\"book_name\":\"书一\",\"author\":\"甲\",\"serial_count\":\"15\",\"genre\":\"0\",\"thumb_url\":\"https://a.test/1\"},"
                + "{\"book_id\":\"73\",\"book_name\":\"漫画\",\"genre\":1},{\"book_id\":\"9\"}]}}");
        assertEquals(1, d.size());
        assertEquals("书一", d.get("71").title);
        assertEquals(15, d.get("71").chapters);
        assertEquals("https://a.test/1", d.get("71").cover);
    }

    @Test
    public void bigIdsKeepAllDigits() throws FanqieException {
        Map<String, CloudProgress> p = FanqieJson.progress("{\"code\":0,\"data\":[{\"book_id\":\"7688747293457009688\","
                + "\"item_id\":7688747300818010648,\"read_timestamp\":\"1798740506\"},{\"book_id\":\"1\"}]}");
        assertEquals(1, p.size());
        assertEquals("7688747300818010648", p.get("7688747293457009688").item);
        assertEquals(1798740506000L, p.get("7688747293457009688").timeMs);
    }

    @Test
    public void userAndCatalog() throws FanqieException {
        assertEquals("换 行", FanqieJson.user("{\"code\":0,\"data\":{\"id\":\"55\",\"name\":\"换\\n行\"}}")[1]);
        fails(Kind.BAD, () -> FanqieJson.user("{\"code\":0,\"data\":{}}"));
        assertEquals(3, FanqieJson.catalog("{\"code\":0,\"data\":{\"chapterListWithVolume\":[[{\"itemId\":\"11\",\"title\":\"一\"},"
                + "{\"itemId\":\"12\",\"title\":\"二\"}],[{\"itemId\":\"13\",\"title\":\"三\"}]]}}").size());
        fails(Kind.BAD, () -> FanqieJson.catalog("{\"code\":0,\"data\":{\"chapterListWithVolume\":[]}}"));
    }

    @Test
    public void cookies() {
        FanqieCookies c = new FanqieCookies("a=1; b=2");
        c.put("b=3=3; Path=/; Max-Age=100");
        c.put("sid_ucp_v1=long");
        c.put("bad name=1");
        c.put("novalue");
        c.put("d=1\r\nX: y");
        assertEquals("a=1; b=3=3", c.header());
        c.put("a=; Path=/");
        c.put("b=x; max-age=0");
        assertEquals("", c.header());
        assertFalse(c.signedIn());
        c.put("sessionid=x; HttpOnly");
        assertTrue(c.signedIn());
    }
}
