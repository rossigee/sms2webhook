package org.golder.sms2webhook;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.work.Data;

import org.junit.Test;

/** Pins how a sync recognises the message that queued it. */
public class IncomingSmsTest {

    private static final long SENT = 1_700_000_000_000L;
    private static final long RECEIVED = 1_700_000_012_345L;

    private final IncomingSms incoming = IncomingSms.of("hello", SENT, RECEIVED);

    @Test
    public void matchesOnSentTimeWhenTheProviderKeepsIt() {
        assertTrue(incoming.matches("hello", SENT, 0));
    }

    @Test
    public void matchesOnReceivedTimeWhenTheProviderDropsTheSentTime() {
        assertTrue(incoming.matches("hello", 0, RECEIVED + 800));
    }

    @Test
    public void matchesARowStampedSlightlyBeforeTheBroadcast() {
        assertTrue(incoming.matches("hello", 0, RECEIVED - 300));
    }

    @Test
    public void anotherMessageFromTheSameSecondIsNotThisOne() {
        assertFalse(incoming.matches("goodbye", SENT, RECEIVED));
    }

    @Test
    public void anEarlierMessageWithTheSameTextIsNotThisOne() {
        assertFalse(incoming.matches("hello", SENT - 60_000, RECEIVED - 60_000));
    }

    @Test
    public void aMissingBodyMatchesAnEmptyOne() {
        assertTrue(IncomingSms.of(null, SENT, RECEIVED).matches("", SENT, RECEIVED));
    }

    @Test
    public void formFeedsMatchTheNewlinesTheyAreStoredAs() {
        assertTrue(IncomingSms.of("a\fb", SENT, RECEIVED).matches("a\nb", SENT, RECEIVED));
    }

    @Test
    public void survivesTheTripThroughWorkData() {
        IncomingSms restored = IncomingSms.fromData(incoming.toData());

        assertTrue(restored.matches("hello", SENT, 0));
        assertTrue(restored.matches("hello", 0, RECEIVED));
        assertFalse(restored.matches("goodbye", SENT, RECEIVED));
    }

    /** A sync started from the toolbar is not waiting for any message. */
    @Test
    public void workWithoutAMessageHasNothingToWaitFor() {
        assertNull(IncomingSms.fromData(Data.EMPTY));
    }
}
