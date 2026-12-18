package Server;

import Application.EquipmentView;
import Athlete.Athlete;
import Athlete.Athletes;
import Equipment.EquipmentStore;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.time.LocalDate;

/**
 * {@code GET /api/equipment?athlete=&tz=} — the athlete's equipment:
 * {@code {"chains": [{id, name, km, kmSince, totalKm, ridden: {km, rides}, inUse, periods, waxed,
 * lastWaxed, sinceWax: {km, rides}}], indoorOutdoor: {standard}}} (lastWaxed and sinceWax are null unless it
 * is waxed; totalKm is km plus the rides ridden with it since kmSince; see {@link EquipmentView});
 * {@code POST /api/equipment/chains?athlete=&name=&km=&waxed=true|false&lastWaxed=YYYY-MM-DD&tz=} adds a
 * chain with the km already on it (empty: 0);
 * {@code POST /api/equipment/chains/use?athlete=&id=} puts that chain in use instead of the current one, from now;
 * {@code POST /api/equipment/chains/km?athlete=&id=&km=} states the km on that chain now, the new starting point of its total;
 * {@code POST /api/equipment/chains/wax?athlete=&id=&waxed=true|false&lastWaxed=YYYY-MM-DD&tz=} states
 * whether that chain is waxed and when that was last done;
 * {@code POST /api/equipment/indoor-outdoor?athlete=&standard=indoor|outdoor} makes rides indoor or outdoor by
 * default from now on.
 * Changes answer with all equipment again.
 */
final class EquipmentHandler implements HttpHandler {
    private final Athletes athletes;

    EquipmentHandler(Athletes athletes) {
        this.athletes = athletes;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        boolean read = Http.isGet(exchange) && path.equals("/api/equipment");
        if (!read && !Http.allowedToWrite(exchange)) {
            return;
        }
        Athlete athlete = Http.athlete(exchange, athletes);
        if (athlete == null) {
            return;
        }
        EquipmentStore equipment = athlete.equipment();
        try {
            if (path.equals("/api/equipment/chains")) {
                equipment.addChain(Http.query(exchange, "name"), EquipmentStore.parseKm(Http.query(exchange, "km")),
                        waxed(exchange), lastWaxed(exchange), System.currentTimeMillis());
            } else if (path.equals("/api/equipment/chains/use")) {
                equipment.useChain(Http.query(exchange, "id"), System.currentTimeMillis());
            } else if (path.equals("/api/equipment/chains/km")) {
                equipment.setChainKm(Http.query(exchange, "id"), EquipmentStore.parseKm(Http.query(exchange, "km")),
                        System.currentTimeMillis());
            } else if (path.equals("/api/equipment/chains/wax")) {
                equipment.setChainWax(Http.query(exchange, "id"), waxed(exchange), lastWaxed(exchange));
            } else if (path.equals("/api/equipment/indoor-outdoor")) {
                equipment.setIndoorOutdoorStandard(Http.query(exchange, "standard"), System.currentTimeMillis());
            } else if (!read) {
                Http.sendError(exchange, 404, "Not found");
                return;
            }
        } catch (IllegalArgumentException exception) {
            Http.sendError(exchange, 400, exception.getMessage());
            return;
        }
        Http.sendJson(exchange, 200, EquipmentView.of(equipment, athlete.rides(), Http.zone(exchange)));
    }

    private static boolean waxed(HttpExchange exchange) {
        return "true".equals(Http.query(exchange, "waxed"));
    }

    /** The {@code ?lastWaxed=} of a waxed chain (null when missing or unreadable), or null when it is not waxed. */
    private static LocalDate lastWaxed(HttpExchange exchange) {
        LocalDate date = waxed(exchange) ? Http.queryDate(exchange, "lastWaxed") : null;
        if (date != null && date.isAfter(LocalDate.now(Http.zone(exchange)))) {
            throw new IllegalArgumentException("The date of last waxing cannot be in the future");
        }
        return date;
    }
}
