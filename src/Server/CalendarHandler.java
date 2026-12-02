package Server;

import Application.CalendarView;
import Athlete.Athlete;
import Athlete.Athletes;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.time.LocalDate;

/**
 * {@code GET /api/calendar?athlete=&from=YYYY-MM-DD&weeks=N&tz=} — N weeks from the week containing
 * {@code from}: each week's ISO number and totals, and the rides on each day (see {@link CalendarView}).
 */
final class CalendarHandler implements HttpHandler {
    private final Athletes athletes;

    CalendarHandler(Athletes athletes) {
        this.athletes = athletes;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        Athlete athlete = Http.athlete(exchange, athletes);
        if (athlete == null) {
            return;
        }
        LocalDate from = Http.queryDate(exchange, "from");
        String weeks = Http.query(exchange, "weeks");
        if (from == null || weeks == null || !weeks.matches("\\d{1,3}")) {
            Http.sendError(exchange, 400, "Use ?from=YYYY-MM-DD&weeks=N");
            return;
        }
        Http.sendJson(exchange, 200,
                CalendarView.weeks(athlete.rides(), from, Integer.parseInt(weeks), Http.zone(exchange)));
    }
}
