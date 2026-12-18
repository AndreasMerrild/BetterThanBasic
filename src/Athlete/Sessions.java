package Athlete;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The open "this session only" visits (see {@link SessionRides}), kept in memory only. A session
 * ends when the athlete ends it, when it has not been used for {@link #IDLE_TIMEOUT}, or when the
 * server stops; its rides are then forgotten.
 */
public final class Sessions {
    /** A session not used for this long is forgotten. */
    public static final Duration IDLE_TIMEOUT = Duration.ofHours(2);
    /** Most sessions open at once; starting one more forgets the one used longest ago. */
    public static final int MAX_SESSIONS = 50;

    private final SecureRandom random = new SecureRandom();
    private final Map<String, SessionRides> sessions = new ConcurrentHashMap<>();

    /** Starts an empty session for the athlete. */
    public SessionRides start(String athleteId) {
        forgetIdle();
        while (sessions.size() >= MAX_SESSIONS) {
            sessions.values().stream()
                    .min((a, b) -> Long.compare(a.lastUsed(), b.lastUsed()))
                    .ifPresent(oldest -> sessions.remove(oldest.id()));
        }
        byte[] bytes = new byte[24];
        random.nextBytes(bytes);
        SessionRides session = new SessionRides(Base64.getUrlEncoder().withoutPadding().encodeToString(bytes), athleteId);
        sessions.put(session.id(), session);
        return session;
    }

    /** The session with this id (and marks it as used), or null when there is none or it has ended. */
    public SessionRides get(String id) {
        forgetIdle();
        SessionRides session = id == null ? null : sessions.get(id);
        if (session != null) {
            session.touch();
        }
        return session;
    }

    /** Ends a session: its rides are forgotten. */
    public void end(String id) {
        if (id != null) {
            sessions.remove(id);
        }
    }

    private void forgetIdle() {
        long oldest = System.currentTimeMillis() - IDLE_TIMEOUT.toMillis();
        sessions.values().removeIf(session -> session.lastUsed() < oldest);
    }
}
