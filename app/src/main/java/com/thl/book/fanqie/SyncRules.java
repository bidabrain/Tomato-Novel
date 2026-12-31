package com.thl.book.fanqie;

/** 该上传、该问还是不动。章节 ID 为 null 表示没有。 */
final class SyncRules {

    enum Action {
        NOTHING,
        RECORD,     // 两边已经一样，记下来
        UPLOAD,     // 只有本机换了章
        ASK,        // 让用户选
        MISSING     // 云端那章本机还没有
    }

    String local, cloud, mark;  // 本机章节、云端章节、上次两边一致时的章节
    boolean cloudHere;          // 云端那章在本机的 TXT 里
    long localTime, cloudTime;  // 毫秒，0 是不知道

    /** 只对 ASK 有意义：默认选云端那边。 */
    boolean preferCloud;

    Action decide() {
        preferCloud = false;
        if (local == null ? cloud == null : local.equals(cloud))
            return local == null || local.equals(mark) ? Action.NOTHING : Action.RECORD;
        if (cloud == null) {
            // 云端没有这本的进度：第一次先问，之后换了章就传
            if (local.equals(mark)) return Action.NOTHING;
            return mark != null && localTime > 0 ? Action.UPLOAD : Action.ASK;
        }
        if (local != null && cloud.equals(mark)) return localTime > 0 ? Action.UPLOAD : Action.ASK;
        if (!cloudHere) return Action.MISSING;
        preferCloud = local == null || local.equals(mark) || cloudTime >= localTime;
        return Action.ASK;
    }
}
