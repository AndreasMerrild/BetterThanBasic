package Sync;

import Fit.JsonReader;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

/** Requests to a service, with its refusals turned into a {@link SyncException}. */
final class SyncHttp {
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    /** The server handles one request at a time, so a service that does not answer may not hold it up for long. */
    private static final Duration ANSWER_TIMEOUT = Duration.ofSeconds(30);
    private static final long DEFAULT_WAIT_SECONDS = 300;
    private static final long MAX_WAIT_SECONDS = 24 * 3600;
    private static final int MAX_REASON_LENGTH = 200;

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT).followRedirects(HttpClient.Redirect.NORMAL).build();

    private SyncHttp() {
    }

    /** A request to {@code address}; one that is not a web address is refused. */
    static HttpRequest.Builder request(String service, String address) throws SyncException {
        try {
            return HttpRequest.newBuilder(URI.create(address.replace(" ", "%20"))).timeout(ANSWER_TIMEOUT);
        } catch (IllegalArgumentException exception) {
            throw new SyncException(SyncException.Kind.REFUSED, service + " gave an address that cannot be opened");
        }
    }

    /** The same, on behalf of the account the tokens are for. */
    static HttpRequest.Builder request(String service, String address, SyncTokens tokens) throws SyncException {
        return request(service, address)
                .header("Authorization", "Bearer " + tokens.access())
                .header("Accept", "application/json");
    }

    /** Sends the request and returns the body of the answer. */
    static byte[] send(String service, HttpRequest.Builder request) throws SyncException {
        HttpResponse<byte[]> response;
        try {
            response = CLIENT.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
        } catch (IOException exception) {
            throw new SyncException(SyncException.Kind.UNAVAILABLE,
                    "Could not reach " + service + ". Check the internet connection and try again.");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new SyncException(SyncException.Kind.UNAVAILABLE, "The request to " + service + " was stopped");
        }
        int status = response.statusCode();
        if (status >= 200 && status < 300) {
            return response.body();
        }
        if (status == 429) {
            throw SyncException.limit(service, waitSeconds(response));
        }
        SyncException.Kind kind = status == 401 ? SyncException.Kind.LOGIN
                : status < 500 ? SyncException.Kind.REFUSED : SyncException.Kind.UNAVAILABLE;
        throw new SyncException(kind, service + " answered " + status + reason(response.body()));
    }

    /** Sends the request and reads the answer as a JSON object. */
    static Map<?, ?> sendForJson(String service, HttpRequest.Builder request) throws SyncException {
        Map<?, ?> answer = jsonObject(send(service, request));
        if (answer == null) {
            throw new SyncException(SyncException.Kind.UNAVAILABLE, service + " gave an answer that cannot be read");
        }
        return answer;
    }

    /** How long the service says to wait before the next request. */
    private static long waitSeconds(HttpResponse<?> response) {
        String text = response.headers().firstValue("X-RateLimit-Reset")
                .or(() -> response.headers().firstValue("Retry-After")).orElse("").trim();
        long seconds = text.matches("\\d{1,9}") ? Long.parseLong(text) : 0;
        return seconds > 0 ? Math.min(seconds, MAX_WAIT_SECONDS) : DEFAULT_WAIT_SECONDS;
    }

    /** ": why", when the service gave a reason as JSON; otherwise nothing. */
    private static String reason(byte[] body) {
        Map<?, ?> answer = jsonObject(body);
        Object reason = answer == null ? null
                : answer.get("error_description") != null ? answer.get("error_description") : answer.get("error");
        if (!(reason instanceof String text) || text.isBlank()) {
            return "";
        }
        return ": " + (text.length() > MAX_REASON_LENGTH ? text.substring(0, MAX_REASON_LENGTH) + "…" : text);
    }

    private static Map<?, ?> jsonObject(byte[] body) {
        try {
            return JsonReader.parse(new String(body, StandardCharsets.UTF_8)) instanceof Map<?, ?> map ? map : null;
        } catch (RuntimeException exception) {
            return null;
        }
    }
}
