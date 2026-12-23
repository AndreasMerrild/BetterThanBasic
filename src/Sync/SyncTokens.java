package Sync;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What a service gave after logging in, to read the account without its password (which this app never sees).
 *
 * @param access    sent with every request
 * @param refresh   gets new tokens once {@code access} has expired, or null when the service gave none
 * @param expiresAt when {@code access} expires (epoch ms), or 0 when the service did not say
 * @param verifier  the secret text of the login (see {@link OAuth}), which some services ask for again
 */
public record SyncTokens(String access, String refresh, long expiresAt, String verifier) {
    /** New tokens are fetched this long before the old ones expire, so they do not expire on the way. */
    private static final long MARGIN_MS = 60_000;

    boolean isExpired(long now) {
        return expiresAt > 0 && now > expiresAt - MARGIN_MS;
    }

    Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("access", access);
        map.put("refresh", refresh);
        map.put("expiresAt", expiresAt);
        map.put("verifier", verifier);
        return map;
    }

    static SyncTokens fromMap(Map<?, ?> map) {
        return new SyncTokens((String) map.get("access"), (String) map.get("refresh"),
                ((Number) map.get("expiresAt")).longValue(), (String) map.get("verifier"));
    }

    /** Leaves the tokens out, so they never end up in a log. */
    @Override
    public String toString() {
        return "SyncTokens[expiresAt=" + expiresAt + "]";
    }
}
