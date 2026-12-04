package com.yuewei.reader.application;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 进度上传门：去重、切章合并窗口、失败不记账。 */
class ProgressSyncGateTest {

    private static final long WINDOW = ProgressSyncGate.CHAPTER_MERGE_WINDOW_MS;

    @Test
    void skipsIdlePushWhenProgressUnchanged() {
        ProgressSyncGate gate = new ProgressSyncGate();
        assertTrue(gate.needsIdlePush(1, 5, 3000, "t1"));
        gate.markPushed(1, 5, 3000, "t1", 1000);
        assertFalse(gate.needsIdlePush(1, 5, 3000, "t1"));
    }

    @Test
    void idlePushAllowedWhenPercentChanges() {
        ProgressSyncGate gate = new ProgressSyncGate();
        gate.markPushed(1, 5, 3000, "t1", 1000);
        assertTrue(gate.needsIdlePush(1, 5, 4500, "t2"));
        assertTrue(gate.needsIdlePush(1, 6, 0, "t2"));
    }

    @Test
    void chapterPushMergedWithinWindow() {
        ProgressSyncGate gate = new ProgressSyncGate();
        gate.markPushed(1, 5, 0, "t1", 0);
        assertFalse(gate.allowChapterPush(1, 6, 0, "t2", WINDOW - 1));
        assertTrue(gate.allowChapterPush(1, 6, 0, "t2", WINDOW));
    }

    @Test
    void chapterPushAllowedAfterSwitchBook() {
        ProgressSyncGate gate = new ProgressSyncGate();
        gate.markPushed(1, 5, 0, "t1", 1000);
        assertTrue(gate.allowChapterPush(2, 1, 0, "t2", 1500));
    }

    @Test
    void unchangedProgressNeverPushes() {
        ProgressSyncGate gate = new ProgressSyncGate();
        gate.markPushed(1, 5, 0, "t1", 0);
        assertFalse(gate.allowChapterPush(1, 5, 0, "t1", WINDOW * 10));
        assertFalse(gate.needsIdlePush(1, 5, 0, "t1"));
    }

    @Test
    void failureKeepsOldSnapshotSoRetryWorks() {
        ProgressSyncGate gate = new ProgressSyncGate();
        // 上传失败：不调用 markPushed
        assertTrue(gate.needsIdlePush(1, 5, 100, "t1"));
        assertTrue(gate.needsIdlePush(1, 5, 100, "t1"));
    }

    @Test
    void firstPushAlwaysAllowed() {
        ProgressSyncGate gate = new ProgressSyncGate();
        assertTrue(gate.allowChapterPush(9, 3, 200, "t", 0));
        assertTrue(gate.needsIdlePush(9, 3, 200, "t"));
    }
}
