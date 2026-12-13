package Server;

import Application.LoadChartView;
import Athlete.Athlete;
import Athlete.Athletes;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;

/**
 * {@code GET /api/training-load?athlete=&week=YYYY-MM-DD&tz=}: the calendar's training load chart around
 * the week containing {@code week}: weekly TSS, CTL, ATL and TSB, with the weeks after today modelled
 * (see {@link LoadChartView}).
 */
final class TrainingLoadHandler implements HttpHandler {
    private final Athletes athletes;

    TrainingLoadHandler(Athletes athletes) {
        this.athletes = athletes;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        Athlete athlete = Http.athlete(exchange, athletes);
        if (athlete == null) {
            return;
        }
        LocalDate week = Http.queryDate(exchange, "week");
        if (week == null) {
            Http.sendError(exchange, 400, "Use ?week=YYYY-MM-DD");
            return;
        }
        Http.sendJson(exchange, 200, LoadChartView.build(athlete.rides(), week, Http.zone(exchange), Instant.now()));
    }
}
