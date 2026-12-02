package Server;

import Application.DashboardView;
import Application.RidePeriod;
import Athlete.Athlete;
import Athlete.Athletes;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.time.Instant;

/**
 * {@code GET /api/dashboard?athlete=&period=7|42|90|365|all} or {@code &from=YYYY-MM-DD&to=YYYY-MM-DD},
 * with {@code &tz=}: totals, best power per duration, best ever and the estimated FTP or Critical Power
 * (whichever the athlete's settings choose) and the training zones from FTP or CP (also a setting)
 * for that period (see {@link DashboardView}).
 */
final class DashboardHandler implements HttpHandler {
    private final Athletes athletes;

    DashboardHandler(Athletes athletes) {
        this.athletes = athletes;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        Athlete athlete = Http.athlete(exchange, athletes);
        if (athlete == null) {
            return;
        }
        RidePeriod period = RidePeriod.choose(Http.query(exchange, "period"),
                Http.queryDate(exchange, "from"), Http.queryDate(exchange, "to"));
        if (period == null) {
            Http.sendError(exchange, 400, "Use ?period=<days>|all or ?from=YYYY-MM-DD&to=YYYY-MM-DD");
            return;
        }
        Http.sendJson(exchange, 200, DashboardView.build(athlete.rides(), period, Http.zone(exchange), Instant.now(),
                athlete.settings().dashboardThreshold(), athlete.settings().zonesThreshold(),
                athlete.settings().thresholdDays()));
    }
}
