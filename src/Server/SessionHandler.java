package Server;

import Application.RideSummary;
import Athlete.Athlete;
import Athlete.Athletes;
import Athlete.SessionRides;
import Fit.JsonReader;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * "This session only": the athlete's browser reads the training files from their own computer and
 * sends them here to be worked out; only the summaries are kept, in memory, until the session ends.
 * No file is saved. Every request but {@code start} carries the session's id in
 * {@link Http#SESSION_HEADER}; changing ones also need {@link Http#WRITE_HEADER}.
 *
 * <ul>
 *   <li>{@code POST /api/session/start?athlete=} starts one: {@code {"session", "version"}}.</li>
 *   <li>{@code GET /api/session?athlete=}: {@code {"rides"}}, how many rides it holds (410 when it ended).</li>
 *   <li>{@code POST /api/session/files?athlete=&name=<path in the folder>} with the file as the body:
 *       {@code {"name", "status": "added"|"exists"|"failed", "error", "summary"}}. {@code summary}
 *       (with {@code version}) may be kept by the browser and sent back in a later session instead.</li>
 *   <li>{@code POST /api/session/summaries?athlete=&version=} with {@code {"<path>": "<summary>", …}}:
 *       adds kept summaries; answers {@code {"needFiles": [paths], "rides"}}, the files to send instead.</li>
 *   <li>{@code GET /api/session/ride?athlete=&id=}: {@code {"file", "open"}}, the ride's file and whether it
 *       is read already.</li>
 *   <li>{@code POST /api/session/open?athlete=&id=} with the ride's file as the body: keeps it read, so
 *       the ride page can show it in full.</li>
 *   <li>{@code POST /api/session/end}: forgets the session and its rides.</li>
 * </ul>
 */
final class SessionHandler implements HttpHandler {
    /** Largest training file accepted (a long ride is a few MB). */
    private static final int MAX_FILE_BYTES = 50 * 1024 * 1024;
    /** Largest batch of kept summaries accepted at once. */
    private static final int MAX_SUMMARIES_BYTES = 16 * 1024 * 1024;
    /** Longest path of a file inside the chosen folder. */
    private static final int MAX_KEY_LENGTH = 1000;

    private final Athletes athletes;

    SessionHandler(Athletes athletes) {
        this.athletes = athletes;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        boolean get = Http.isGet(exchange);
        // Read a POST's whole body before answering, so the next request on the connection is not broken.
        int limit = path.equals("/api/session/summaries") ? MAX_SUMMARIES_BYTES : MAX_FILE_BYTES;
        byte[] body = get ? null : exchange.getRequestBody().readNBytes(limit + 1);
        if (!get && !Http.allowedToWrite(exchange)) {
            return;
        }
        if (body != null && body.length > limit) {
            Http.sendError(exchange, 413, "Too large");
            return;
        }
        switch (path) {
            case "/api/session/start" -> start(exchange);
            case "/api/session/end" -> end(exchange);
            case "/api/session" -> {
                Athlete athlete = sessionAthlete(exchange);
                if (athlete != null) {
                    Http.sendJson(exchange, 200, Map.of("rides", athlete.session().size()));
                }
            }
            case "/api/session/files" -> addFile(exchange, body);
            case "/api/session/summaries" -> addSummaries(exchange, body);
            case "/api/session/ride" -> ride(exchange);
            case "/api/session/open" -> open(exchange, body);
            default -> Http.sendError(exchange, 404, "Not found");
        }
    }

    private void start(HttpExchange exchange) throws IOException {
        Athlete athlete = athletes.get(Http.query(exchange, "athlete"));
        if (athlete == null) {
            Http.sendError(exchange, 404, "Unknown athlete");
            return;
        }
        SessionRides session = athletes.sessions().start(athlete.id());
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("session", session.id());
        answer.put("version", RideSummary.VERSION);
        Http.sendJson(exchange, 200, answer);
    }

    private void end(HttpExchange exchange) throws IOException {
        athletes.sessions().end(exchange.getRequestHeaders().getFirst(Http.SESSION_HEADER));
        Http.sendJson(exchange, 200, Map.of("ended", true));
    }

    /** The athlete with the session's rides, or null after answering when there is no session. */
    private Athlete sessionAthlete(HttpExchange exchange) throws IOException {
        Athlete athlete = Http.athlete(exchange, athletes);
        if (athlete != null && athlete.session() == null) {
            Http.sendError(exchange, 400, "No session given (or it belongs to another athlete)");
            return null;
        }
        return athlete;
    }

    private void addFile(HttpExchange exchange, byte[] body) throws IOException {
        Athlete athlete = sessionAthlete(exchange);
        if (athlete == null) {
            return;
        }
        String key = Http.query(exchange, "name");
        String fileName = Athlete.uploadFileName(key);
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("name", key);
        if (fileName == null || key.length() > MAX_KEY_LENGTH) {
            answer.put("status", "failed");
            answer.put("error", "Only .fit and .json files can be read");
            Http.sendJson(exchange, 400, answer);
            return;
        }
        SessionRides.AddResult result = athlete.addSessionFile(key, fileName, body);
        answer.put("status", result.status());
        if (result.error() != null) {
            answer.put("error", result.error());
        }
        if (result.summaryJson() != null) {
            answer.put("summary", result.summaryJson());
            answer.put("version", RideSummary.VERSION);
        }
        Http.sendJson(exchange, 200, answer);
    }

    private void addSummaries(HttpExchange exchange, byte[] body) throws IOException {
        Athlete athlete = sessionAthlete(exchange);
        if (athlete == null) {
            return;
        }
        Object parsed;
        try {
            parsed = JsonReader.parse(new String(body, StandardCharsets.UTF_8));
        } catch (RuntimeException exception) {
            parsed = null;
        }
        if (!(parsed instanceof Map<?, ?> map)) {
            Http.sendError(exchange, 400, "Send {\"<file>\": \"<summary>\", …}");
            return;
        }
        Map<String, String> summaries = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (entry.getKey() instanceof String key && key.length() <= MAX_KEY_LENGTH
                    && entry.getValue() instanceof String summary) {
                summaries.put(key, summary);
            }
        }
        // Summaries of another version were worked out differently: their files are read again.
        boolean sameVersion = String.valueOf(RideSummary.VERSION).equals(Http.query(exchange, "version"));
        List<String> needFiles = sameVersion
                ? athlete.addSessionSummaries(summaries)
                : List.copyOf(summaries.keySet());
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("needFiles", needFiles);
        answer.put("rides", athlete.session().size());
        Http.sendJson(exchange, 200, answer);
    }

    private void ride(HttpExchange exchange) throws IOException {
        Athlete athlete = sessionAthlete(exchange);
        Long id = athlete == null ? null : rideId(exchange);
        if (id == null) {
            return;
        }
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("file", athlete.session().fileOf(id));
        answer.put("open", athlete.session().isOpen(id));
        Http.sendJson(exchange, 200, answer);
    }

    private void open(HttpExchange exchange, byte[] body) throws IOException {
        Athlete athlete = sessionAthlete(exchange);
        Long id = athlete == null ? null : rideId(exchange);
        if (id == null) {
            return;
        }
        String fileName = Athlete.uploadFileName(athlete.session().fileOf(id));
        if (fileName == null || !athlete.openSessionRide(id, fileName, body)) {
            Http.sendError(exchange, 400, "This file does not hold the ride");
            return;
        }
        Http.sendJson(exchange, 200, Map.of("open", true));
    }

    /** {@code ?id=} of a ride in the session, or null after answering 404. */
    private static Long rideId(HttpExchange exchange) throws IOException {
        String text = Http.query(exchange, "id");
        if (text == null || !text.matches("\\d{1,18}")) {
            Http.sendError(exchange, 404, "No such training");
            return null;
        }
        return Long.parseLong(text);
    }
}
