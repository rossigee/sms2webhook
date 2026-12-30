package org.golder.sms2webhook;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Pins which cache records pruning may drop. */
public class DigestCacheTest {

    private static final List<String> OLDEST_FIRST = Arrays.asList("a", "b", "c", "d", "e");

    private static Set<String> inbox(String... digests) {
        return new HashSet<>(Arrays.asList(digests));
    }

    @Test
    public void nothingIsDroppedAtTheLimit() {
        assertEquals(Collections.emptyList(),
                DigestCache.selectPrunable(OLDEST_FIRST, inbox(), 5));
    }

    @Test
    public void oldestRecordsOfDeletedMessagesAreDroppedDownToTheLimit() {
        assertEquals(Arrays.asList("a", "b"),
                DigestCache.selectPrunable(OLDEST_FIRST, inbox(), 3));
    }

    @Test
    public void anOldMessageStillInTheInboxKeepsItsRecord() {
        assertEquals(Arrays.asList("b", "d"),
                DigestCache.selectPrunable(OLDEST_FIRST, inbox("a", "c"), 3));
    }

    /** Dropping any of these would re-upload it on the next full sync. */
    @Test
    public void anInboxLargerThanTheLimitKeepsEveryRecord() {
        assertEquals(Collections.emptyList(),
                DigestCache.selectPrunable(OLDEST_FIRST, inbox("a", "b", "c", "d", "e"), 2));
    }
}
