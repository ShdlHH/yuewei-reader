package com.yuewei.reader.mobile;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.yuewei.reader.domain.TocChapter;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 追更检查：按间隔静默抓取在线书目录，把新增章节数写回书架标记。
 *
 * <p>只请求目录页、串行执行、单轮有上限；单本失败保留上次标记，不影响其他书。</p>
 */
final class UpdateCheckService {

    /** 单轮最多检查的书目数，其余下一轮继续。 */
    static final int MAX_BOOKS = 20;
    /** 相邻两本书之间的礼让间隔，避免对书源站点连续施压。 */
    private static final long REQUEST_GAP_MS = 400;

    interface Callback {
        void done(int checked, int updated);
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    /** 同一时间只跑一轮，避免快速切换页面时重复请求书源。 */
    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);

    private UpdateCheckService() {
    }

    /** 是否到了该检查的时间（开关关闭或间隔为 0 时不自动检查）。 */
    static boolean due(AppSettings settings) {
        if (!settings.updateCheckEnabled()) {
            return false;
        }
        int interval = settings.updateCheckIntervalMin();
        if (interval <= 0) {
            return false;
        }
        long last = settings.lastUpdateCheckAt();
        if (last <= 0) {
            return true;
        }
        return System.currentTimeMillis() - last >= interval * 60_000L;
    }

    /** 到期时在后台跑一轮检查；调用方负责在回调里刷新书架。 */
    static void runIfDue(Context context, Callback callback) {
        final AppSettings settings = new AppSettings(context);
        if (!due(settings) || !RUNNING.compareAndSet(false, true)) {
            return;
        }
        final Context app = context.getApplicationContext();
        new Thread(() -> {
            int checked = 0;
            int updated = 0;
            try {
                Library library = new Library(app);
                SourceStore sources = new SourceStore(app);
                OnlineService online = new OnlineService();
                List<Library.Book> books = library.onlineBooks();
                for (Library.Book book : books) {
                    if (checked >= MAX_BOOKS || Thread.currentThread().isInterrupted()) {
                        break;
                    }
                    SourceStore.Source source = sources.find(book.sourceUrl);
                    if (source == null) {
                        continue;
                    }
                    checked++;
                    try {
                        List<TocChapter> chapters = online.toc(source, book.bookUrl);
                        int added = library.appendToc(book, chapters, false);
                        library.markUpdate(book, added);
                        if (added > 0) {
                            updated++;
                        }
                    } catch (Exception ignored) {
                        // 单本失败保留上次标记，下一轮再试
                    }
                    if (checked < MAX_BOOKS && !Thread.currentThread().isInterrupted()) {
                        try {
                            Thread.sleep(REQUEST_GAP_MS);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            break;
                        }
                    }
                }
                library.save();
            } finally {
                settings.markUpdateCheckAt();
                RUNNING.set(false);
            }
            final int checkedCount = checked;
            final int updatedCount = updated;
            MAIN.post(() -> {
                if (callback != null) {
                    callback.done(checkedCount, updatedCount);
                }
            });
        }, "yuewei-update-check").start();
    }
}
