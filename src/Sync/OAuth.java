package Sync;

import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Logging in at a service with OAuth 2.0, which most services use: the athlete logs in on the service's own page,
 * which sends the browser back with a code, and that code is changed for {@link SyncTokens}. Always with PKCE: the
 * code only works together with a secret text made for this login, so the app itself needs no secret.
 *
 * @param service          the service's name, for messages
 * @param authorizeAddress the page where the athlete logs in
 * @param tokenAddress     where codes are changed for tokens
 * @param scopes           what the app asks to be allowed, separated by spaces
 */
public record OAuth(String service, String authorizeAddress, String tokenAddress, String scopes) {
    private static final SecureRandom RANDOM = new SecureRandom();

    /** A text nobody can guess, for the state and the verifier of a login. */
    static String randomText() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return base64(bytes);
    }

    /** The page to send the browser to. The service gives {@code state} back, to know which login the answer is for. */
    String loginAddress(SyncApp app, String state, String verifier) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("client_id", app.clientId());
        fields.put("redirect_uri", app.redirectAddress());
        fields.put("scope", scopes);
        fields.put("response_type", "code");
        fields.put("state", state);
        fields.put("code_challenge", base64(sha256(verifier)));
        fields.put("code_challenge_method", "S256");
        return authorizeAddress + "?" + encode(fields);
    }

    /** Changes the code of a login for tokens. */
    SyncTokens login(SyncApp app, String code, String verifier) throws SyncException {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("grant_type", "authorization_code");
        fields.put("code", code);
        fields.put("redirect_uri", app.redirectAddress());
        return requestTokens(app, fields, verifier, null);
    }

    /** The tokens to use now: the same, or new ones when they have expired. */
    SyncTokens valid(SyncApp app, SyncTokens tokens) throws SyncException {
        return tokens.isExpired(System.currentTimeMillis()) ? refresh(app, tokens) : tokens;
    }

    /** New tokens for ones that have expired; the old ones no longer work once the new ones are used. */
    private SyncTokens refresh(SyncApp app, SyncTokens expired) throws SyncException {
        if (expired.refresh() == null) {
            throw new SyncException(SyncException.Kind.LOGIN, "The login at " + service + " has expired");
        }
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("grant_type", "refresh_token");
        fields.put("refresh_token", expired.refresh());
        try {
            return requestTokens(app, fields, expired.verifier(), expired.refresh());
        } catch (SyncException exception) {
            throw exception.kind() == SyncException.Kind.REFUSED
                    ? new SyncException(SyncException.Kind.LOGIN, exception.getMessage()) : exception;
        }
    }

    /** Asks for tokens; in the body of the request, as addresses end up in logs. */
    private SyncTokens requestTokens(SyncApp app, Map<String, String> fields, String verifier, String oldRefresh)
            throws SyncException {
        fields.put("client_id", app.clientId());
        if (app.clientSecret() != null) {
            fields.put("client_secret", app.clientSecret());
        }
        fields.put("code_verifier", verifier);
        Map<?, ?> answer = SyncHttp.sendForJson(service, SyncHttp.request(service, tokenAddress)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(encode(fields))));
        if (!(answer.get("access_token") instanceof String access)) {
            throw new SyncException(SyncException.Kind.UNAVAILABLE, service + " gave an answer without a login");
        }
        long expiresAt = answer.get("expires_in") instanceof Number seconds
                ? System.currentTimeMillis() + seconds.longValue() * 1000 : 0;
        return new SyncTokens(access, answer.get("refresh_token") instanceof String refresh ? refresh : oldRefresh,
                expiresAt, verifier);
    }

    /** The fields as in an address or a form; spaces as %20, which is read the same in both. */
    private static String encode(Map<String, String> fields) {
        return fields.entrySet().stream()
                .map(field -> field.getKey() + "="
                        + URLEncoder.encode(field.getValue(), StandardCharsets.UTF_8).replace("+", "%20"))
                .collect(Collectors.joining("&"));
    }

    private static byte[] sha256(String text) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception); // every Java has SHA-256
        }
    }

    private static String base64(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
