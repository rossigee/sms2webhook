package org.golder.sms2webhook;

import androidx.work.Data;

import java.nio.charset.StandardCharsets;
import java.security.NoSuchAlgorithmException;

/**
 * Identifies the message whose arrival queued a sync, so the sync can tell whether
 * the messaging app has saved it yet.
 *
 * <p>SMS_RECEIVED reaches this app and the messaging app independently, and only
 * the messaging app writes to the inbox. A sync that starts first does not see the
 * message at all.
 *
 * <p>The sender is not compared, because the provider may store it in a different
 * format from the one in the broadcast. The body is carried as a digest so that
 * message text is not copied into WorkManager's database.
 */
final class IncomingSms {

    private static final String KEY_BODY_DIGEST = "incoming_body_digest";
    private static final String KEY_SENT_AT = "incoming_sent_at";
    private static final String KEY_RECEIVED_AT = "incoming_received_at";

    /**
     * How far before the broadcast a saved row may be dated and still be this
     * message. The messaging app stamps the row itself and can do so slightly
     * earlier. Kept short so an earlier message with the same text is not mistaken
     * for this one.
     */
    static final long RECEIVED_TOLERANCE_MS = 5_000;

    private final String bodyDigest;
    /** Service centre timestamp, which the provider stores as {@code date_sent}. */
    final long sentAt;
    /** When the broadcast arrived, by this device's clock. */
    final long receivedAt;

    private IncomingSms(String bodyDigest, long sentAt, long receivedAt) {
        this.bodyDigest = bodyDigest;
        this.sentAt = sentAt;
        this.receivedAt = receivedAt;
    }

    static IncomingSms of(String body, long sentAt, long receivedAt) {
        return new IncomingSms(digest(body), sentAt, receivedAt);
    }

    /** @return the message described by a work request, or null if it has none */
    static IncomingSms fromData(Data data) {
        String bodyDigest = data.getString(KEY_BODY_DIGEST);
        if (bodyDigest == null) {
            return null;
        }
        return new IncomingSms(bodyDigest,
                data.getLong(KEY_SENT_AT, 0), data.getLong(KEY_RECEIVED_AT, 0));
    }

    Data toData() {
        return new Data.Builder()
                .putString(KEY_BODY_DIGEST, bodyDigest)
                .putLong(KEY_SENT_AT, sentAt)
                .putLong(KEY_RECEIVED_AT, receivedAt)
                .build();
    }

    /** Earliest {@code date} a saved row of this message can carry. */
    long earliestDate() {
        return receivedAt - RECEIVED_TOLERANCE_MS;
    }

    /**
     * Whether an inbox row is this message.
     *
     * <p>Either timestamp will do, because providers differ in which one they fill
     * in reliably. The body must always match: service centre timestamps have a
     * resolution of one second, so two messages can share one.
     */
    boolean matches(String body, long dateSent, long date) {
        return (dateSent == sentAt || date >= earliestDate()) && bodyDigest.equals(digest(body));
    }

    private static String digest(String body) {
        // Android's own inbox code stores form feeds as newlines.
        String text = body == null ? "" : body.replace('\f', '\n');
        try {
            return DigestUtil.getHexSHA256Hash(text.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
