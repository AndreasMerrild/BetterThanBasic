package Server;

import Application.RideSummary;
import Athlete.Athlete;
import Athlete.Athletes;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;

/** {@code POST /api/reload?athlete=} looks through that athlete's training folder again (new, changed or deleted files) and returns the ride list. */
final class ReloadHandler implements HttpHandler {
    private final Athletes athletes;

    ReloadHandler(Athletes athletes) {
        this.athletes = athletes;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!Http.isPost(exchange)) {
            Http.sendText(exchange, 405, "POST only");
            return;
        }
        Athlete athlete = Http.athlete(exchange, athletes);
        if (athlete != null) {
            Http.sendJson(exchange, 200, RideSummary.toMaps(athlete.reloadRides()));
        }
    }
}
