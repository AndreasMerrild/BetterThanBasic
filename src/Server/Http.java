package Server;

import Athlete.Athlete;
import Athlete.Athletes;
import Fit.JsonWriter;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Map;

/** Reading requests and sending answers, shared by every handler. */
final class Http {
    /** Header every changing request must carry; see {@link #allowedToWrite}. */
    static final String WRITE_HEADER = "X-BetterThanBasic-Upload";

    private Http() {
    }

    // ---- Reading the request ----

    /** The decoded value of {@code ?key=}, or null. */
    static String query(HttpExchange exchange, String key) {
        String raw = exchange.getRequestURI().getRawQuery();
        if (raw == null) {
            return null;
        }
        for (String pair : raw.split("&")) {
            if (pair.startsWith(key + "=")) {
                return URLDecoder.decode(pair.substring(key.length() + 1), StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    /** {@code ?key=YYYY-MM-DD} as a date, or null when missing or unreadable. */
    static LocalDate queryDate(HttpExchange exchange, String key) {
        String text = query(exchange, key);
        try {
            return text == null ? null : LocalDate.parse(text);
        } catch (DateTimeParseException exception) {
            return null;
        }
    }

    /** The viewer's time zone from {@code ?tz=} (e.g. Europe/Copenhagen), or the server's own. */
    static ZoneId zone(HttpExchange exchange) {
        String tz = query(exchange, "tz");
        try {
            return tz == null || tz.isBlank() ? ZoneId.systemDefault() : ZoneId.of(tz);
        } catch (DateTimeException exception) {
            return ZoneId.systemDefault();
        }
    }

    static boolean isGet(HttpExchange exchange) {
        return "GET".equals(exchange.getRequestMethod());
    }

    static boolean isPost(HttpExchange exchange) {
        return "POST".equals(exchange.getRequestMethod());
    }

    /** The athlete named by {@code ?athlete=}, or null after answering 404 when there is no such athlete. */
    static Athlete athlete(HttpExchange exchange, Athletes athletes) throws IOException {
        Athlete athlete = athletes.get(query(exchange, "athlete"));
        if (athlete == null) {
            sendError(exchange, 404, "Unknown athlete");
        }
        return athlete;
    }

    /**
     * Changing requests must be POSTs carrying {@link #WRITE_HEADER}. Other websites cannot send that
     * header without the browser first asking permission (CORS preflight), which this server never grants.
     * Answers 405 or 403 and returns false when the request is not allowed.
     */
    static boolean allowedToWrite(HttpExchange exchange) throws IOException {
        if (!isPost(exchange)) {
            sendError(exchange, 405, "POST only");
            return false;
        }
        if (!"1".equals(exchange.getRequestHeaders().getFirst(WRITE_HEADER))) {
            sendError(exchange, 403, "Missing " + WRITE_HEADER + " header");
            return false;
        }
        return true;
    }

    // ---- Sending the answer ----

    /** Sends the value as JSON. */
    static void sendJson(HttpExchange exchange, int status, Object value) throws IOException {
        send(exchange, status, "application/json; charset=utf-8",
                JsonWriter.write(value).getBytes(StandardCharsets.UTF_8));
    }

    /** Sends {@code {"error": message}}. */
    static void sendError(HttpExchange exchange, int status, String message) throws IOException {
        sendJson(exchange, status, Map.of("error", message));
    }

    static void sendText(HttpExchange exchange, int status, String text) throws IOException {
        send(exchange, status, "text/plain", text.getBytes(StandardCharsets.UTF_8));
    }

    static void send(HttpExchange exchange, int status, String contentType, byte[] body) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(status, body.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(body);
        }
    }

    /** Answers with a JSON error instead of dropping the connection when a handler fails unexpectedly. */
    static HttpHandler safe(HttpHandler handler) {
        return exchange -> {
            try {
                handler.handle(exchange);
            } catch (Exception exception) {
                System.err.println("Request " + exchange.getRequestURI() + " failed: " + exception);
                try {
                    sendError(exchange, 500, "Server error: " + exception.getMessage());
                } catch (IOException | RuntimeException ignored) {
                    // The response had already started; nothing more can be sent.
                }
            } finally {
                exchange.close();
            }
        };
    }
}
