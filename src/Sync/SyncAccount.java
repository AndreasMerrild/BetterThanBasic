package Sync;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * An athlete's account at one service, as saved.
 *
 * @param tokens   what it is read with, or null when it is not connected (any more)
 * @param name     the name on the account, or null when the service did not tell
 * @param lastSync when a sync last finished (epoch ms), or null
 * @param complete whether the last sync got to its end without missing a ride. Then the next one only has to look
 *                 at the latest rides; otherwise it looks at all of them again
 * @param handled  the service's ids of the rides that need not be fetched (again)
 */
public record SyncAccount(SyncTokens tokens, String name, Long lastSync, boolean complete, Set<String> handled) {
    static final SyncAccount NONE = new SyncAccount(null, null, null, false, Set.of());

    public SyncAccount {
        handled = Set.copyOf(handled);
    }

    boolean isConnected() {
        return tokens != null;
    }

    /** Connected with a new login. It may be another account than before, so every ride is looked at again. */
    SyncAccount connected(SyncTokens newTokens, String newName) {
        return new SyncAccount(newTokens, newName, lastSync, false, handled);
    }

    SyncAccount withTokens(SyncTokens newTokens) {
        return new SyncAccount(newTokens, name, lastSync, complete, handled);
    }

    /**
     * With one more ride that need not be fetched again. The sync is not complete until it is {@link #finished}:
     * the latest rides come first, so when it stops in between, older new ones may still be missing.
     */
    SyncAccount withHandled(String rideId) {
        Set<String> more = new LinkedHashSet<>(handled);
        more.add(rideId);
        return new SyncAccount(tokens, name, lastSync, false, more);
    }

    SyncAccount finished(long now, boolean missedNone) {
        return new SyncAccount(tokens, name, now, missedNone, handled);
    }

    Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("tokens", tokens == null ? null : tokens.toMap());
        map.put("name", name);
        map.put("lastSync", lastSync);
        map.put("complete", complete);
        map.put("handled", handled);
        return map;
    }

    static SyncAccount fromMap(Map<?, ?> map) {
        Set<String> handled = new LinkedHashSet<>();
        ((List<?>) map.get("handled")).forEach(id -> handled.add((String) id));
        return new SyncAccount(map.get("tokens") instanceof Map<?, ?> tokens ? SyncTokens.fromMap(tokens) : null,
                (String) map.get("name"),
                map.get("lastSync") instanceof Number time ? time.longValue() : null,
                Boolean.TRUE.equals(map.get("complete")), handled);
    }
}
