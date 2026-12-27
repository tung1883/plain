package com.plainphone.app;

import android.content.Context;

/** Queue helpers for global/search maintenance work. */
final class SearchJobs {

    private SearchJobs() {}

    static final String TYPE_FILE_INDEX = "search.file-index";
    static final String TYPE_CONTENT_INDEX = "search.content-index";
    static final String TYPE_SCREENSHOTS = "search.screenshots";

    /** Read new screenshots for payments (does nothing unless switched on in Money). */
    static void startScreenshots(Context context) {
        if (!ScreenshotScanner.enabled(context)) return;
        if (JobQueue.anyOfType(context, TYPE_SCREENSHOTS)) {
            JobQueue.resumeIfPending(context);
            return;
        }
        if (ScreenshotScanner.candidates(context).isEmpty()) return;
        JobQueue.enqueue(context, new JobQueue.Spec(TYPE_SCREENSHOTS)
                .label("Reading screenshots for payments")
                .priority(-34));
    }

    static void startFileIndex(Context context) {
        if (JobQueue.anyOfType(context, TYPE_FILE_INDEX)) {
            JobQueue.resumeIfPending(context);
            return;
        }
        JobQueue.enqueue(context, new JobQueue.Spec(TYPE_FILE_INDEX)
                .label("Indexing files")
                .priority(-20));
    }

    /** Read new and changed documents into the content index (does nothing when the feature is off). */
    static void startContentIndex(Context context) {
        if (!Config.isContentSearchEnabled(context) || !FileIndex.canWalk(context)) return;
        if (Config.isContentUserPaused(context)) return;     // the user stopped it; only Resume starts it again
        if (JobQueue.anyOfType(context, TYPE_CONTENT_INDEX)) {
            JobQueue.resumeIfPending(context);
            return;
        }
        JobQueue.enqueue(context, new JobQueue.Spec(TYPE_CONTENT_INDEX)
                .label("Indexing documents")
                .priority(-30));
    }

    /** Pause content indexing: the files being read finish, then the run stops and nothing restarts it. */
    static void pauseContentIndex(Context context) {
        Config.setContentUserPaused(context, true);
    }

    /** Continue after {@link #pauseContentIndex}: the index is the progress, so only unread files are read. */
    static void resumeContentIndex(Context context) {
        Config.setContentUserPaused(context, false);
        startContentIndex(context);
    }

    static boolean isType(String type) {
        return TYPE_FILE_INDEX.equals(type) || TYPE_CONTENT_INDEX.equals(type) || TYPE_SCREENSHOTS.equals(type);
    }
}
