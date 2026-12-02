package Server;

import Athlete.Athlete;
import Athlete.Athletes;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;

/**
 * {@code GET /api/athletes} lists athletes; {@code POST /api/athletes?name=} adds one;
 * {@code POST /api/athletes/rename?athlete=&name=} renames one;
 * {@code /api/athletes/settings} is handled by {@link SettingsHandler}.
 */
final class AthletesHandler implements HttpHandler {
    private final Athletes athletes;
    private final SettingsHandler settings;

    AthletesHandler(Athletes athletes) {
        this.athletes = athletes;
        this.settings = new SettingsHandler(athletes);
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        if (path.equals("/api/athletes/settings")) {
            settings.handle(exchange);
        } else if (Http.isGet(exchange) && path.equals("/api/athletes")) {
            Http.sendJson(exchange, 200, athletes.all().stream().map(Athlete::toMap).toList());
        } else if (Http.allowedToWrite(exchange)) {
            change(exchange, path);
        }
    }

    /** Adds or renames an athlete and answers with its id and name. */
    private void change(HttpExchange exchange, String path) throws IOException {
        try {
            Athlete athlete;
            if (path.equals("/api/athletes")) {
                athlete = athletes.add(Http.query(exchange, "name"));
            } else if (path.equals("/api/athletes/rename")) {
                athlete = Http.athlete(exchange, athletes);
                if (athlete == null) {
                    return;
                }
                athletes.rename(athlete, Http.query(exchange, "name"));
            } else {
                Http.sendError(exchange, 404, "Not found");
                return;
            }
            Http.sendJson(exchange, 200, athlete.toMap());
        } catch (IllegalArgumentException exception) {
            Http.sendError(exchange, 400, exception.getMessage());
        }
    }
}
