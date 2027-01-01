package com.thl.book.network;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FanqieApiTest {

    /** 没填地址或地址格式不对时，各入口按失败返回，不能抛异常。 */
    @Test
    public void withoutUsableServerEveryEntryFailsQuietly() {
        for (String url : new String[]{null, "", "  ", "example.test:8080", "http://"}) {
            FanqieApi api = new FanqieApi("", url, "");
            assertFalse(api.hasServer());
            assertNull(api.getUpdateScan(true));
            assertNull(api.search("书名"));
            assertEquals(-1, api.createJob("1"));
        }
    }

    @Test
    public void acceptsNormalServerAddress() {
        assertTrue(new FanqieApi("", "http://example.test:8080/", "").hasServer());
    }
}
