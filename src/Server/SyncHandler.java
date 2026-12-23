package Server;

import Athlete.Athlete;
import Athlete.Athletes;
import Fit.JsonReader;
import Sync.SyncApp;
import Sync.SyncException;
import Sync.SyncService;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Fetching rides from the athlete's accounts at other services (see {@link SyncService}); {@code service} is the id
 * of one, e.g. {@code wahoo}.
 *
 * <ul>
 *   <li>{@code GET /api/sync?athlete=}: {@code {"services": [...], "redirectAddress"}}, every service with the state
 *       of the athlete's account, and the address of {@code callback} to fill in at a service.</li>
 *   <li>{@code POST /api/sync/app?athlete=&service=} with {@code {"clientId", "clientSecret", "redirectAddress"}}:
 *       saves the developer app to log in with. The secret is never sent back.</li>
 *   <li>{@code POST /api/sync/connect?athlete=&service=}: {@code {"address"}}, the page to log in on.</li>
 *   <li>{@code GET /api/sync/callback?state=&code=}: where the service sends the browser after the login;
 *       forwards to the sync page.</li>
 *   <li>{@code POST /api/sync/finish?athlete=} with {@code {"address"}}: the same with the address the service
 *       sent the browser to, for when the browser could not open it.</li>
 *   <li>{@code POST /api/sync/disconnect?athlete=&service=}: forgets the account.</li>
 *   <li>{@code POST /api/sync/start?athlete=&service=} starts a sync and {@code POST /api/sync/step?…} does the next
 *       bit of it: {@code {"running", "waitSeconds", "added", "exists", "failed", "problems", "reached"}}.</li>
 * </ul>
 * {@code app}, {@code finish} and {@code disconnect} answer like {@code GET /api/sync}.
 */
final class SyncHandler implements HttpHandler {
    private static final String CALLBACK = "/api/sync/callback";
    private static final int MAX_BODY_BYTES = 64 * 1024;

    private final Athletes athletes;
    private final SyncService sync;

    SyncHandler(Athletes athletes, SyncService sync) {
        this.athletes = athletes;
        this.sync = sync;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        if (Http.isGet(exchange) && path.equals(CALLBACK)) {
            callback(exchange);
            return;
        }
        boolean read = Http.isGet(exchange) && path.equals("/api/sync");
        // Read a POST's whole body before answering, so the next request on the connection is not broken.
        byte[] body = read ? null : exchange.getRequestBody().readNBytes(MAX_BODY_BYTES);
        if (!read && !Http.allowedToWrite(exchange)) {
            return;
        }
        Athlete athlete = Http.athlete(exchange, athletes);
        if (athlete == null) {
            return;
        }
        String service = Http.query(exchange, "service");
        try {
            switch (path) {
                case "/api/sync" -> sendServices(exchange, athlete);
                case "/api/sync/app" -> {
                    Map<?, ?> app = json(body);
                    sync.saveApp(service, new SyncApp(text(app, "clientId"), text(app, "clientSecret"),
                            text(app, "redirectAddress")));
                    sendServices(exchange, athlete);
                }
                case "/api/sync/connect" ->
                        Http.sendJson(exchange, 200, Map.of("address", sync.startLogin(athlete, service)));
                case "/api/sync/finish" -> {
                    finishLogin(text(json(body), "address"));
                    sendServices(exchange, athlete);
                }
                case "/api/sync/disconnect" -> {
                    sync.disconnect(athlete, service);
                    sendServices(exchange, athlete);
                }
                case "/api/sync/start" -> Http.sendJson(exchange, 200, sync.start(athlete, service));
                case "/api/sync/step" -> Http.sendJson(exchange, 200, sync.step(athlete, service));
                default -> Http.sendError(exchange, 404, "Not found");
            }
        } catch (IllegalArgumentException exception) {
            Http.sendError(exchange, 400, exception.getMessage());
        } catch (SyncException exception) {
            Http.sendError(exchange, 502, exception.getMessage());
        }
    }

    /** The browser comes back from the service: only the state shows it is a login started here. */
    private void callback(HttpExchange exchange) throws IOException {
        try {
            String athleteId = finishLogin(exchange.getRequestURI().toString());
            Http.redirect(exchange, "/Sync/sync.html?athlete=" + athleteId);
        } catch (IllegalArgumentException exception) {
            Http.sendText(exchange, 400, exception.getMessage());
        }
    }

    /** Finishes the login with the address the service sent the browser to; returns the athlete's id. */
    private String finishLogin(String address) throws IOException {
        String query = address == null ? "" : address.trim().replaceFirst("#.*$", "").replaceFirst("^[^?]*\\??", "");
        String state = Http.parameter(query, "state");
        if (state == null) {
            throw new IllegalArgumentException(
                    "This is not the address the service sent you to: it should have \"state=\" in it");
        }
        String refusal = Http.parameter(query, "error_description");
        return sync.finishLogin(state, Http.parameter(query, "code"),
                refusal != null ? refusal : Http.parameter(query, "error"));
    }

    private void sendServices(HttpExchange exchange, Athlete athlete) throws IOException {
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("services", sync.services(athlete));
        answer.put("redirectAddress", redirectAddress(exchange));
        Http.sendJson(exchange, 200, answer);
    }

    /** The address of {@link #CALLBACK} as this browser reaches the server, e.g. {@code http://localhost:8080/…}. */
    private static String redirectAddress(HttpExchange exchange) {
        String host = exchange.getRequestHeaders().getFirst("Host");
        boolean usable = host != null && host.matches("([A-Za-z0-9.-]+|\\[[0-9A-Fa-f:]+])(:\\d{1,5})?");
        return "http://" + (usable ? host : "localhost:" + exchange.getLocalAddress().getPort()) + CALLBACK;
    }

    private static Map<?, ?> json(byte[] body) {
        try {
            return (Map<?, ?>) JsonReader.parse(new String(body, StandardCharsets.UTF_8));
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("The request cannot be read");
        }
    }

    private static String text(Map<?, ?> fields, String name) {
        return fields.get(name) instanceof String text ? text : null;
    }
}
