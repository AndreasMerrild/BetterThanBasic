package Sync;

/** Something a service did not do. The message is meant for the athlete. */
public final class SyncException extends Exception {
    /** What to do about it. */
    public enum Kind {
        /** The login is no longer accepted: the athlete has to connect again. */
        LOGIN,
        /** Too many requests: go on after {@link SyncException#waitSeconds()}. */
        LIMIT,
        /** This request was refused, but others may work. */
        REFUSED,
        /** The service cannot be reached or has a problem: try again later. */
        UNAVAILABLE
    }

    private final Kind kind;
    private final long waitSeconds;

    public SyncException(Kind kind, String message) {
        this(kind, message, 0);
    }

    private SyncException(Kind kind, String message, long waitSeconds) {
        super(message);
        this.kind = kind;
        this.waitSeconds = waitSeconds;
    }

    static SyncException limit(String service, long waitSeconds) {
        return new SyncException(Kind.LIMIT, service + " allows no more requests right now", waitSeconds);
    }

    public Kind kind() {
        return kind;
    }

    /** How long to wait before the next request; only for {@link Kind#LIMIT}. */
    public long waitSeconds() {
        return waitSeconds;
    }
}
