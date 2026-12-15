package Server;

import Athlete.Athlete;
import Athlete.Athletes;
import Equipment.Chain;
import Equipment.EquipmentStore;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.util.Map;

/**
 * {@code GET /api/equipment?athlete=} — the athlete's equipment: {@code {"chains": [{id, name, km, inUse}]}};
 * {@code POST /api/equipment/chains?athlete=&name=&km=} adds a chain with the km already on it (empty: 0);
 * {@code POST /api/equipment/chains/use?athlete=&id=} puts that chain in use instead of the current one;
 * {@code POST /api/equipment/chains/km?athlete=&id=&km=} states the km already on that chain.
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
                equipment.addChain(Http.query(exchange, "name"), EquipmentStore.parseKm(Http.query(exchange, "km")));
            } else if (path.equals("/api/equipment/chains/use")) {
                equipment.useChain(Http.query(exchange, "id"));
            } else if (path.equals("/api/equipment/chains/km")) {
                equipment.setChainKm(Http.query(exchange, "id"), EquipmentStore.parseKm(Http.query(exchange, "km")));
            } else if (!read) {
                Http.sendError(exchange, 404, "Not found");
                return;
            }
        } catch (IllegalArgumentException exception) {
            Http.sendError(exchange, 400, exception.getMessage());
            return;
        }
        Http.sendJson(exchange, 200, Map.of("chains", equipment.chains().stream().map(Chain::toMap).toList()));
    }
}
