package com.thl.book.fanqie;

/** 番茄记录的“读到哪一章”。 */
final class CloudProgress {
    final String item;
    final long timeMs;

    CloudProgress(String item, long timeMs) {
        this.item = item;
        this.timeMs = timeMs;
    }
}
