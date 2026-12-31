package com.thl.book.fanqie;

import static com.thl.book.fanqie.SyncRules.Action.ASK;
import static com.thl.book.fanqie.SyncRules.Action.MISSING;
import static com.thl.book.fanqie.SyncRules.Action.NOTHING;
import static com.thl.book.fanqie.SyncRules.Action.RECORD;
import static com.thl.book.fanqie.SyncRules.Action.UPLOAD;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class SyncRulesTest {

    private static void check(SyncRules.Action want, boolean cloudFirst, String local, String cloud, String mark,
                              boolean cloudHere, long localTime, long cloudTime) {
        SyncRules s = new SyncRules();
        s.local = local;
        s.cloud = cloud;
        s.mark = mark;
        s.cloudHere = cloudHere;
        s.localTime = localTime;
        s.cloudTime = cloudTime;
        assertEquals(want, s.decide());
        assertEquals(cloudFirst, s.preferCloud);
    }

    @Test
    public void table() {
        check(NOTHING, false, null, null, null, false, 0, 0);
        check(NOTHING, false, "5", "5", "5", true, 1, 1);
        check(RECORD, false, "5", "5", null, true, 1, 1);
        check(RECORD, false, "6", "6", "5", true, 1, 1);
        // 只有本机换了章
        check(UPLOAD, false, "6", "5", "5", true, 1, 9);
        check(ASK, false, "6", "5", "5", true, 0, 9);
        // 只有官方 App 换了章
        check(ASK, true, "5", "6", "5", true, 9, 1);
        check(MISSING, false, "5", "6", "5", false, 9, 1);
        // 都换了，或第一次就不一样：默认较新的
        check(ASK, false, "6", "7", "5", true, 9, 8);
        check(ASK, true, "6", "7", "5", true, 8, 9);
        check(ASK, true, "6", "7", null, true, 8, 9);
        check(ASK, false, "6", "7", null, true, 9, 8);
        // 本机没读过
        check(ASK, true, null, "7", null, true, 0, 1);
        check(MISSING, false, null, "7", null, false, 0, 1);
        // 云端没有进度
        check(ASK, false, "6", null, null, false, 1, 0);
        check(NOTHING, false, "6", null, "6", false, 1, 0);
        check(UPLOAD, false, "7", null, "6", false, 1, 0);
    }
}
