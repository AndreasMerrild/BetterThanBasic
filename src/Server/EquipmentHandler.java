package Server;

import Application.EquipmentView;
import Athlete.Athlete;
import Athlete.Athletes;
import Equipment.EquipmentStore;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * {@code GET /api/equipment?athlete=&tz=} — the athlete's equipment:
 * {@code {"bikes": [{id, name, inUse, periods, chains: [{id, bike, name, km, kmSince, totalKm, ridden: {km, rides},
 * inUse, periods, waxed, lastWaxed, sinceWax: {km, rides}}], wheels and tyres: [the same without waxing, but
 * wheels with tyre (the id of the tyres on it), tyres with wheel (its name), tubeless, sealantDate and sealantDays]}],
 * indoorOutdoor: {standard}}} (lastWaxed and sinceWax are null unless it is waxed; totalKm is km plus the
 * rides with it that are not in those km yet, ridden; see {@link EquipmentView});
 * {@code GET /api/equipment/in-use?athlete=&tz=} — the bike, chain, wheelset and tyres in use now with their km (see
 * {@link EquipmentView#inUse});
 * {@code POST /api/equipment/bikes?athlete=&name=} adds a bike;
 * {@code POST /api/equipment/bikes/name?athlete=&id=&name=} renames it;
 * {@code POST /api/equipment/bikes/use?athlete=&id=} puts that bike in use instead of the current one, from now;
 * {@code POST /api/equipment/bikes/delete?athlete=&id=} deletes that bike and its chains;
 * {@code POST /api/equipment/chains?athlete=&bike=&name=&km=&waxed=true|false&lastWaxed=YYYY-MM-DD&tz=} adds
 * a chain to that bike, with the km already on it (empty: 0);
 * {@code POST /api/equipment/chains/use?athlete=&id=} puts that chain in use on its bike, from now;
 * {@code POST /api/equipment/chains/km?athlete=&id=&km=} states the km on that chain now, the new starting point of its total;
 * {@code POST /api/equipment/chains/wax?athlete=&id=&waxed=true|false&lastWaxed=YYYY-MM-DD&tz=} states
 * whether that chain is waxed and when that was last done;
 * {@code POST /api/equipment/chains/delete?athlete=&id=} deletes that chain;
 * {@code POST /api/equipment/wheels?athlete=&bike=&name=&km=}, {@code …/wheels/use?id=},
 * {@code …/wheels/km?id=&km=} and {@code …/wheels/delete?id=} do the same for wheelsets (without waxing), and
 * the same under {@code /api/equipment/tyres} for sets of tyres, which can be tubeless: adding them also takes
 * {@code tubeless=true|false&sealantDate=YYYY-MM-DD&tz=}, and {@code …/tyres/tubeless?id=} with those states it later;
 * {@code POST /api/equipment/wheels/tyre?athlete=&id=&tyre=} states which tyres are on that wheelset (empty: none),
 * which go in and out of use with it from then on (see {@link EquipmentStore#setWheelTyre});
 * {@code GET /api/equipment/deletion?athlete=&bike=|chain=|wheel=|tyre=} tells what deleting that would do, before it is
 * done (see {@link EquipmentView#bikeDeletion}, {@link EquipmentView#chainDeletion} and
 * {@link EquipmentView#wheelDeletion}, {@link EquipmentView#tyreDeletion});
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
        boolean read = Http.isGet(exchange)
                && (path.equals("/api/equipment") || path.equals("/api/equipment/in-use")
                || path.equals("/api/equipment/deletion"));
        if (!read && !Http.allowedToWrite(exchange)) {
            return;
        }
        Athlete athlete = Http.athlete(exchange, athletes);
        if (athlete == null) {
            return;
        }
        EquipmentStore equipment = athlete.equipment();
        ZoneId zone = Http.zone(exchange);
        LocalDate today = LocalDate.now(zone);
        if (path.equals("/api/equipment/in-use")) {
            Http.sendJson(exchange, 200, EquipmentView.inUse(equipment, athlete.rides(), today, zone));
            return;
        }
        if (path.equals("/api/equipment/deletion")) {
            sendDeletion(exchange, athlete, equipment);
            return;
        }
        try {
            if (path.equals("/api/equipment/bikes")) {
                equipment.addBike(Http.query(exchange, "name"));
            } else if (path.equals("/api/equipment/bikes/name")) {
                equipment.renameBike(Http.query(exchange, "id"), Http.query(exchange, "name"));
            } else if (path.equals("/api/equipment/bikes/use")) {
                equipment.useBike(Http.query(exchange, "id"), System.currentTimeMillis());
            } else if (path.equals("/api/equipment/bikes/delete")) {
                equipment.deleteBike(Http.query(exchange, "id"));
            } else if (path.equals("/api/equipment/chains")) {
                equipment.addChain(Http.query(exchange, "bike"), Http.query(exchange, "name"),
                        EquipmentStore.parseKm(Http.query(exchange, "km")), isTrue(exchange, "waxed"),
                        lastWaxed(exchange, today), System.currentTimeMillis());
            } else if (path.equals("/api/equipment/chains/use")) {
                equipment.useChain(Http.query(exchange, "id"), System.currentTimeMillis());
            } else if (path.equals("/api/equipment/chains/km")) {
                equipment.setChainKm(Http.query(exchange, "id"), EquipmentStore.parseKm(Http.query(exchange, "km")),
                        System.currentTimeMillis());
            } else if (path.equals("/api/equipment/chains/wax")) {
                equipment.setChainWax(Http.query(exchange, "id"), isTrue(exchange, "waxed"),
                        lastWaxed(exchange, today));
            } else if (path.equals("/api/equipment/chains/delete")) {
                equipment.deleteChain(Http.query(exchange, "id"));
            } else if (path.equals("/api/equipment/wheels")) {
                equipment.addWheel(Http.query(exchange, "bike"), Http.query(exchange, "name"),
                        EquipmentStore.parseKm(Http.query(exchange, "km")), System.currentTimeMillis());
            } else if (path.equals("/api/equipment/wheels/use")) {
                equipment.useWheel(Http.query(exchange, "id"), System.currentTimeMillis());
            } else if (path.equals("/api/equipment/wheels/km")) {
                equipment.setWheelKm(Http.query(exchange, "id"), EquipmentStore.parseKm(Http.query(exchange, "km")),
                        System.currentTimeMillis());
            } else if (path.equals("/api/equipment/wheels/tyre")) {
                equipment.setWheelTyre(Http.query(exchange, "id"), Http.query(exchange, "tyre"),
                        System.currentTimeMillis());
            } else if (path.equals("/api/equipment/wheels/delete")) {
                equipment.deleteWheel(Http.query(exchange, "id"));
            } else if (path.equals("/api/equipment/tyres")) {
                equipment.addTyre(Http.query(exchange, "bike"), Http.query(exchange, "name"),
                        EquipmentStore.parseKm(Http.query(exchange, "km")), isTrue(exchange, "tubeless"),
                        sealantDate(exchange, today), System.currentTimeMillis());
            } else if (path.equals("/api/equipment/tyres/use")) {
                equipment.useTyre(Http.query(exchange, "id"), System.currentTimeMillis());
            } else if (path.equals("/api/equipment/tyres/km")) {
                equipment.setTyreKm(Http.query(exchange, "id"), EquipmentStore.parseKm(Http.query(exchange, "km")),
                        System.currentTimeMillis());
            } else if (path.equals("/api/equipment/tyres/tubeless")) {
                equipment.setTyreTubeless(Http.query(exchange, "id"), isTrue(exchange, "tubeless"),
                        sealantDate(exchange, today));
            } else if (path.equals("/api/equipment/tyres/delete")) {
                equipment.deleteTyre(Http.query(exchange, "id"));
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
        Http.sendJson(exchange, 200, EquipmentView.of(equipment, athlete.rides(), today, zone));
    }

    /** Sends what deleting {@code ?bike=}, {@code ?wheel=}, {@code ?tyre=} or {@code ?chain=} would do (see {@link EquipmentView}). */
    private static void sendDeletion(HttpExchange exchange, Athlete athlete, EquipmentStore equipment)
            throws IOException {
        String bike = Http.query(exchange, "bike");
        String wheel = Http.query(exchange, "wheel");
        String tyre = Http.query(exchange, "tyre");
        try {
            Http.sendJson(exchange, 200, bike != null ? EquipmentView.bikeDeletion(equipment, bike, athlete.rides())
                    : wheel != null ? EquipmentView.wheelDeletion(equipment, wheel, athlete.rides())
                    : tyre != null ? EquipmentView.tyreDeletion(equipment, tyre, athlete.rides())
                    : EquipmentView.chainDeletion(equipment, Http.query(exchange, "chain"), athlete.rides()));
        } catch (IllegalArgumentException exception) {
            Http.sendError(exchange, 400, exception.getMessage());
        }
    }

    private static boolean isTrue(HttpExchange exchange, String name) {
        return "true".equals(Http.query(exchange, name));
    }

    private static LocalDate lastWaxed(HttpExchange exchange, LocalDate today) {
        return dateWhen(exchange, "waxed", "lastWaxed", today, "The date of last waxing cannot be in the future");
    }

    private static LocalDate sealantDate(HttpExchange exchange, LocalDate today) {
        return dateWhen(exchange, "tubeless", "sealantDate", today, "The date of the sealant cannot be in the future");
    }

    /**
     * The date in the parameter {@code dateName} (null when missing or unreadable) when {@code name} is true, otherwise
     * null; one after today is refused with the message {@code inFuture}.
     */
    private static LocalDate dateWhen(HttpExchange exchange, String name, String dateName, LocalDate today,
                                      String inFuture) {
        LocalDate date = isTrue(exchange, name) ? Http.queryDate(exchange, dateName) : null;
        if (date != null && date.isAfter(today)) {
            throw new IllegalArgumentException(inFuture);
        }
        return date;
    }
}
