package Sync;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The developer app this program logs in with at a service, made by the person who runs the program (see
 * {@link SyncProvider#developerSite}). It is the same for all athletes.
 *
 * @param clientId        the app's ID
 * @param clientSecret    the app's secret, or null when it has none
 * @param redirectAddress where the service sends the browser after the login, exactly as filled in there
 */
public record SyncApp(String clientId, String clientSecret, String redirectAddress) {
    private static final int MAX_LENGTH = 500;

    public SyncApp {
        clientId = clean(clientId);
        clientSecret = clean(clientSecret);
        redirectAddress = clean(redirectAddress);
        if (clientId == null) {
            throw new IllegalArgumentException("Fill in the client ID");
        }
        if (redirectAddress == null || !isWebAddress(redirectAddress)) {
            throw new IllegalArgumentException("The redirect address must start with http:// or https://");
        }
    }

    /** This app with the secret of {@code saved} when none is given here and it is still the same app. */
    SyncApp keepingSecretOf(SyncApp saved) {
        return clientSecret == null && saved != null && saved.clientId.equals(clientId)
                ? new SyncApp(clientId, saved.clientSecret, redirectAddress) : this;
    }

    Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("clientId", clientId);
        map.put("clientSecret", clientSecret);
        map.put("redirectAddress", redirectAddress);
        return map;
    }

    static SyncApp fromMap(Map<?, ?> map) {
        return new SyncApp((String) map.get("clientId"), (String) map.get("clientSecret"),
                (String) map.get("redirectAddress"));
    }

    /** What the web app may know: never the secret itself, only whether there is one. */
    Map<String, Object> toPublicMap() {
        Map<String, Object> map = toMap();
        map.remove("clientSecret");
        map.put("hasSecret", clientSecret != null);
        return map;
    }

    private static String clean(String text) {
        String trimmed = text == null ? "" : text.trim();
        if (trimmed.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("That is too long");
        }
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static boolean isWebAddress(String text) {
        try {
            URI address = URI.create(text);
            return ("http".equals(address.getScheme()) || "https".equals(address.getScheme()))
                    && address.getHost() != null;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    /** Leaves the secret out, so it never ends up in a log. */
    @Override
    public String toString() {
        return "SyncApp[clientId=" + clientId + "]";
    }
}
