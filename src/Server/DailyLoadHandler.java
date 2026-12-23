package Server;

import Application.DailyLoadView;
import Athlete.Athlete;
import Athlete.Athletes;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.time.Instant;

/**
 * {@code GET /api/training-load/daily?athlete=&tz=}: the home page's training load graph: CTL, ATL and TSB
 * per day for the last months, with the days after today estimated (see {@link DailyLoadView}).
 */
final class DailyLoadHandler implements HttpHandler {
    private final Athletes athletes;

    DailyLoadHandler(Athletes athletes) {
        this.athletes = athletes;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        Athlete athlete = Http.athlete(exchange, athletes);
        if (athlete == null) {
            return;
        }
        Http.sendJson(exchange, 200, DailyLoadView.build(athlete.rides(), Http.zone(exchange), Instant.now()));
    }
}
