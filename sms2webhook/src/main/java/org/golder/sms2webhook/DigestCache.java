package org.golder.sms2webhook;

import android.content.Context;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class DigestCache {
    private static final String TAG = DigestCache.class.getSimpleName();

    /** Records kept before those of messages no longer in the inbox are dropped. */
    static final int MAX_ENTRIES = 5000;

    /** Below 999, the bound-variable limit of the SQLite shipped on older devices. */
    private static final int DELETE_BATCH_SIZE = 500;

    private static CacheDatabase getDatabase(Context context) {
        return CacheDatabase.getInstance(context);
    }

    public static void set(Context context, String key, int value) {
        CacheDatabase db = getDatabase(context);
        db.cacheDao().insert(new CacheEntry(key, String.valueOf(value)));
    }

    /**
     * Whether the cache is large enough to be worth pruning.
     *
     * <p>An inbox larger than {@link #MAX_ENTRIES} legitimately needs one record per
     * message, so only records beyond the inbox size can be stale. Checking that
     * first avoids digesting the whole inbox after every sync on such a device.
     */
    static boolean needsPruning(Context context, int inboxCount) {
        return getDatabase(context).cacheDao().getTotalCount() > Math.max(MAX_ENTRIES, inboxCount);
    }

    /**
     * Drops the oldest records of messages that have left the inbox.
     *
     * @param inboxDigests digests of every message still in the inbox
     */
    static void prune(Context context, Set<String> inboxDigests) {
        CacheDao dao = getDatabase(context).cacheDao();
        List<String> stale = selectPrunable(dao.getKeysOldestFirst(), inboxDigests, MAX_ENTRIES);
        for (int from = 0; from < stale.size(); from += DELETE_BATCH_SIZE) {
            dao.delete(stale.subList(from, Math.min(from + DELETE_BATCH_SIZE, stale.size())));
        }
    }

    /**
     * Picks which records to drop to bring the cache down to {@code maxEntries}.
     *
     * <p>A record whose message is still in the inbox is never picked, even if that
     * leaves the cache over the limit. A full sync rescans the whole inbox, so
     * dropping such a record would send its message to the webhook again.
     */
    static List<String> selectPrunable(List<String> keysOldestFirst, Set<String> inboxDigests,
                                       int maxEntries) {
        List<String> prunable = new ArrayList<>();
        int excess = keysOldestFirst.size() - maxEntries;
        for (String key : keysOldestFirst) {
            if (prunable.size() >= excess) {
                break;
            }
            if (!inboxDigests.contains(key)) {
                prunable.add(key);
            }
        }
        return prunable;
    }

    /**
     * Looks up the recorded outcome for a message.
     *
     * @return the status of its last terminal outcome, or
     *         {@link SmsStoreWorkerStatusHandling#TRANSPORT_FAILURE} when the message
     *         has never been dealt with, which is also what an unreadable entry
     *         reports
     */
    public static int get(Context context, String key) {
        CacheDatabase db = getDatabase(context);
        String value = db.cacheDao().get(key);
        if (value == null) {
            return SmsStoreWorkerStatusHandling.TRANSPORT_FAILURE;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            // A single corrupt row must not abandon the whole sync. Reporting it as
            // unrecorded re-attempts the message, which is the safe direction: a
            // duplicate upload is recoverable, a dropped one is not.
            Log.w(TAG, "Discarding unreadable cache entry: " + e.getMessage());
            return SmsStoreWorkerStatusHandling.TRANSPORT_FAILURE;
        }
    }
}