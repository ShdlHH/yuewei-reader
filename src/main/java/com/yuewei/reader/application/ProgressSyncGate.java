package com.yuewei.reader.application;

import java.util.Objects;

/**
 * 阅读进度上传门：负责「进度是否变化」与「切章上传合并窗口」。
 *
 * <p>纯内存状态，不依赖 UI 与数据库，便于单元测试。只有确认写入成功后才调用
 * {@link #markPushed}，失败时保持旧快照，保证下次还能重试。</p>
 */
public class ProgressSyncGate {

    /** 切章上传合并窗口：窗口内多次切章只发一次。 */
    public static final long CHAPTER_MERGE_WINDOW_MS = 30_000L;

    private boolean pushed;
    private long lastBookId = -1;
    private int lastChapter = -1;
    private int lastPercent = -1;
    private String lastUpdatedAt;
    private long lastPushAtMs;

    /** 与上次成功上传的快照完全一致。 */
    public boolean unchanged(long bookId, int chapter, int percent, String updatedAt) {
        return pushed
                && bookId == lastBookId
                && chapter == lastChapter
                && percent == lastPercent
                && Objects.equals(lastUpdatedAt, updatedAt);
    }

    /** 切章上传：进度有变化，且距上次成功上传超过合并窗口（换书立即允许）。 */
    public boolean allowChapterPush(long bookId, int chapter, int percent, String updatedAt, long nowMs) {
        if (unchanged(bookId, chapter, percent, updatedAt)) {
            return false;
        }
        if (!pushed || bookId != lastBookId) {
            return true;
        }
        return nowMs - lastPushAtMs >= CHAPTER_MERGE_WINDOW_MS;
    }

    /** 空闲上传：只做去重，不受合并窗口限制。 */
    public boolean needsIdlePush(long bookId, int chapter, int percent, String updatedAt) {
        return !unchanged(bookId, chapter, percent, updatedAt);
    }

    /** 上传确认写入后记账。 */
    public void markPushed(long bookId, int chapter, int percent, String updatedAt, long nowMs) {
        this.pushed = true;
        this.lastBookId = bookId;
        this.lastChapter = chapter;
        this.lastPercent = percent;
        this.lastUpdatedAt = updatedAt;
        this.lastPushAtMs = nowMs;
    }
}
