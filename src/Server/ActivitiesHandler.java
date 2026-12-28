package Server;

import Application.EquipmentView;
import Application.RideAnalysis;
import Application.RideGraph;
import Application.RideLaps;
import Application.RideSummary;
import Athlete.Athlete;
import Athlete.Athletes;
import Fit.FitActivity;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code GET /api/activities} — every ride's summary, oldest first;
 * {@code POST /api/activities/manual?tz=} with the ride as JSON in the body (see {@link ManualRideForm}) — saves a
 *     ride entered by hand, one that was not recorded (see {@link Athlete#addManualRide}); answers
 *     {@code {"ride": summary}}, or 409 when there is a ride at that time already or rides are read in a session;
 * {@code GET /api/activities/{id}} — one ride's summary with the ids of the rides before and after it;
 * {@code GET /api/activities/{id}/graph?points=N[&from=S&to=S]} — its graph data, optionally only the
 *     time from S to S seconds after the start, e.g. one lap (see {@link RideGraph});
 * {@code GET /api/activities/{id}/laps} — its lap breakdown (see {@link RideLaps});
 * {@code GET /api/activities/{id}/analysis?points=N} — its summary page: all metrics, W′, best power per lap
 *     (see {@link RideAnalysis}) and the rider's notes;
 * {@code POST /api/activities/{id}/notes} with the notes as plain UTF-8 text in the body — saves the
 *     rider's notes on the ride (empty clears them); answers {@code {"notes": text}};
 * {@code POST /api/activities/{id}/distance?km=N} — sets the ride's distance by hand (e.g. an indoor
 *     ride); an empty {@code km} goes back to the recorded distance; answers {@code {"ride": summary}};
 * {@code GET /api/activities/{id}/equipment} — the bike and chain chosen for the ride and what can be chosen
 *     (see {@link EquipmentView#ofRide}); {@code POST …/equipment?bike=ID|auto} chooses its bike,
 *     {@code ?chain=ID|none|auto} the chain, {@code ?wheel=} the wheelset and {@code ?tyre=} the tyres
 *     in the same way, ones of that bike, and
 *     {@code ?indoorOutdoor=indoor|outdoor|auto} whether it was indoor or outdoor; answers the same;
 * {@code GET /api/activities/{id}/deletion} — what deleting the ride would do, for the athlete to confirm first
 *     (see {@link Athlete.RideDeletion});
 * {@code POST /api/activities/{id}/delete} — deletes the ride from the server: its files, notes, typed-in distance and
 *     equipment choices; in a session only the session forgets it (see {@link Athlete#deleteRide});
 *     answers {@code {"deleted": true}}.
 * The id is the ride's start time in epoch ms.
 */
final class ActivitiesHandler implements HttpHandler {
    private static final int DEFAULT_GRAPH_POINTS = 1000;
    /** Longest notes accepted, in characters. */
    private static final int MAX_NOTES_CHARS = 20_000;
    /** Longest distance accepted for one ride, in km. */
    static final int MAX_DISTANCE_KM = 2_000;

    private final Athletes athletes;

    ActivitiesHandler(Athletes athletes) {
        this.athletes = athletes;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        // Read a POST's whole body before answering anything: replying while part of it is unread can
        // break the next request on the same keep-alive connection. (UTF-8 is up to 4 bytes a character.)
        byte[] body = Http.isPost(exchange) ? exchange.getRequestBody().readNBytes(MAX_NOTES_CHARS * 4 + 1) : null;
        Athlete athlete = Http.athlete(exchange, athletes);
        if (athlete == null) {
            return;
        }
        String[] parts = exchange.getRequestURI().getPath().split("/");
        if (parts.length == 4 && parts[3].equals("manual")) {
            addManualRide(exchange, athlete, body);
            return;
        }
        List<RideSummary> rides = athlete.rides();
        if (parts.length == 3) {
            Http.sendJson(exchange, 200, RideSummary.toMaps(rides));
            return;
        }
        int index = parts.length >= 4 && parts[3].matches("\\d{1,18}")
                ? RideSummary.indexOf(rides, Long.parseLong(parts[3])) : -1;
        if (index < 0) {
            Http.sendError(exchange, 404, "No such training");
        } else if (parts.length == 4) {
            sendRide(exchange, rides, index);
        } else if (parts.length == 5 && parts[4].equals("graph")) {
            sendGraph(exchange, athlete, rides.get(index));
        } else if (parts.length == 5 && parts[4].equals("laps")) {
            sendLaps(exchange, athlete, rides.get(index));
        } else if (parts.length == 5 && parts[4].equals("analysis")) {
            sendAnalysis(exchange, athlete, rides, rides.get(index));
        } else if (parts.length == 5 && parts[4].equals("notes")) {
            saveNotes(exchange, athlete, rides.get(index), body);
        } else if (parts.length == 5 && parts[4].equals("distance")) {
            saveDistance(exchange, athlete, rides.get(index));
        } else if (parts.length == 5 && parts[4].equals("equipment")) {
            rideEquipment(exchange, athlete, rides.get(index));
        } else if (parts.length == 5 && parts[4].equals("deletion")) {
            sendDeletion(exchange, athlete, rides.get(index));
        } else if (parts.length == 5 && parts[4].equals("delete")) {
            deleteRide(exchange, athlete, rides.get(index));
        } else {
            Http.sendError(exchange, 404, "Not found");
        }
    }

    /**
     * The ride's file cannot be read: gone from the rides folder (404), or in a session not sent by the
     * browser yet (409, see {@code POST /api/session/open}).
     */
    private static void sendMissingFile(HttpExchange exchange, Athlete athlete) throws IOException {
        if (athlete.session() != null) {
            Http.sendError(exchange, 409, "The browser has not sent this ride's file yet");
        } else {
            Http.sendError(exchange, 404, "Not found");
        }
    }

    private static void sendRide(HttpExchange exchange, List<RideSummary> rides, int index) throws IOException {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("ride", rides.get(index).toMap());
        result.put("previousId", index > 0 ? rides.get(index - 1).id() : null);
        result.put("nextId", index < rides.size() - 1 ? rides.get(index + 1).id() : null);
        Http.sendJson(exchange, 200, result);
    }

    private static void sendGraph(HttpExchange exchange, Athlete athlete, RideSummary ride) throws IOException {
        String points = Http.query(exchange, "points");
        int count = points != null && points.matches("\\d{1,5}") ? Integer.parseInt(points) : DEFAULT_GRAPH_POINTS;
        FitActivity activity = athlete.activity(ride);
        if (activity == null) {
            sendMissingFile(exchange, athlete);
            return;
        }
        Http.sendJson(exchange, 200, RideGraph.build(activity, count, seconds(exchange, "from"), seconds(exchange, "to")));
    }

    /** An optional {@code ?from=} / {@code ?to=} in seconds from the start of the ride, e.g. 2323.5. */
    private static Double seconds(HttpExchange exchange, String key) {
        String value = Http.query(exchange, key);
        return value != null && value.matches("\\d{1,6}(\\.\\d{1,3})?") ? Double.parseDouble(value) : null;
    }

    private static void sendAnalysis(HttpExchange exchange, Athlete athlete, List<RideSummary> rides, RideSummary ride)
            throws IOException {
        String points = Http.query(exchange, "points");
        int count = points != null && points.matches("\\d{1,5}") ? Integer.parseInt(points) : DEFAULT_GRAPH_POINTS;
        FitActivity activity = athlete.activity(ride);
        if (activity == null) {
            sendMissingFile(exchange, athlete);
            return;
        }
        Map<String, Object> analysis = RideAnalysis.build(measuredAgainstThreshold(activity, ride), ride, rides,
                athlete.settings().thresholdDays(), count, athlete.settings().weightKg());
        analysis.put("threshold", ride.threshold() == null ? null : ride.threshold().toMap());
        analysis.put("notes", athlete.notes(ride));
        Http.sendJson(exchange, 200, analysis);
    }

    /**
     * The ride with its IF and TSS measured against the same FTP/CP as in the ride list (see
     * {@link Application.RideThreshold}), so the summary, the laps and the calendar agree.
     */
    private static FitActivity measuredAgainstThreshold(FitActivity activity, RideSummary ride) {
        return activity.withFunctionalThresholdPower(
                ride.threshold() == null ? null : Math.toIntExact(ride.threshold().watts()));
    }

    private static void saveDistance(HttpExchange exchange, Athlete athlete, RideSummary ride) throws IOException {
        if (!Http.allowedToWrite(exchange)) {
            return;
        }
        String text = Http.query(exchange, "km");
        Double kilometers = null;
        if (text != null && !text.isBlank()) {
            try {
                kilometers = Double.parseDouble(text.trim().replace(',', '.'));
            } catch (NumberFormatException exception) {
                kilometers = Double.NaN;
            }
            if (!(kilometers >= 0 && kilometers <= MAX_DISTANCE_KM)) {
                Http.sendError(exchange, 400, "Distance must be a number of km from 0 to " + MAX_DISTANCE_KM);
                return;
            }
        }
        RideSummary summary = athlete.saveDistance(ride, kilometers);
        if (summary == null) {
            sendMissingFile(exchange, athlete);
        } else {
            Http.sendJson(exchange, 200, Map.of("ride", summary.toMap()));
        }
    }

    /** Sends the equipment of the ride, after choosing its bike, chain, wheelset, tyres or indoor/outdoor in a POST. */
    private static void rideEquipment(HttpExchange exchange, Athlete athlete, RideSummary ride) throws IOException {
        if (!Http.isGet(exchange)) {
            if (!Http.allowedToWrite(exchange)) {
                return;
            }
            String bike = Http.query(exchange, "bike");
            String chain = Http.query(exchange, "chain");
            String wheel = Http.query(exchange, "wheel");
            String tyre = Http.query(exchange, "tyre");
            String indoorOutdoor = Http.query(exchange, "indoorOutdoor");
            try {
                if (bike == null && chain == null && wheel == null && tyre == null && indoorOutdoor == null) {
                    throw new IllegalArgumentException("Choose a bike, a chain, a wheelset, tyres or indoor/outdoor");
                }
                if (bike != null) {
                    athlete.equipment().chooseRideBike(ride.id(), bike);
                }
                if (chain != null) {
                    athlete.equipment().chooseRideChain(ride.id(), chain);
                }
                if (wheel != null) {
                    athlete.equipment().chooseRideWheel(ride.id(), wheel);
                }
                if (tyre != null) {
                    athlete.equipment().chooseRideTyre(ride.id(), tyre);
                }
                if (indoorOutdoor != null) {
                    athlete.equipment().chooseRideIndoorOutdoor(ride.id(), indoorOutdoor);
                }
            } catch (IllegalArgumentException exception) {
                Http.sendError(exchange, 400, exception.getMessage());
                return;
            }
        }
        Http.sendJson(exchange, 200, EquipmentView.ofRide(athlete.equipment(), ride));
    }

    /** Saves the ride entered by hand in the body (see {@link ManualRideForm}); answers {@code {"ride": summary}}. */
    private static void addManualRide(HttpExchange exchange, Athlete athlete, byte[] body) throws IOException {
        if (!Http.allowedToWrite(exchange)) {
            return;
        }
        FitActivity activity;
        try {
            activity = ManualRideForm.read(body, Http.zone(exchange), Instant.now());
        } catch (IllegalArgumentException exception) {
            Http.sendError(exchange, 400, exception.getMessage());
            return;
        }
        Athlete.UploadResult saved = athlete.addManualRide(activity);
        if (saved.isFailed()) {
            Http.sendError(exchange, saved.error().equals(Athlete.NOT_IN_A_SESSION) ? 409 : 500, saved.error());
            return;
        }
        if (!saved.status().equals("added")) {
            Http.sendError(exchange, 409, "There is already a ride at that time");
            return;
        }
        List<RideSummary> rides = athlete.rides();
        int index = RideSummary.indexOf(rides, activity.startTime().toEpochMilli());
        if (index < 0) {
            Http.sendError(exchange, 500, "The ride was saved, but could not be read again");
        } else {
            Http.sendJson(exchange, 200, Map.of("ride", rides.get(index).toMap()));
        }
    }

    private static void sendDeletion(HttpExchange exchange, Athlete athlete, RideSummary ride) throws IOException {
        Athlete.RideDeletion deletion = athlete.rideDeletion(ride);
        if (deletion == null) {
            Http.sendError(exchange, 404, "No such training");
        } else {
            Http.sendJson(exchange, 200, deletion.toMap());
        }
    }

    private static void deleteRide(HttpExchange exchange, Athlete athlete, RideSummary ride) throws IOException {
        if (!Http.allowedToWrite(exchange)) {
            return;
        }
        if (!athlete.deleteRide(ride)) {
            Http.sendError(exchange, 404, "No such training");
        } else {
            Http.sendJson(exchange, 200, Map.of("deleted", true));
        }
    }

    private static void saveNotes(HttpExchange exchange, Athlete athlete, RideSummary ride, byte[] body)
            throws IOException {
        if (!Http.allowedToWrite(exchange)) {
            return;
        }
        String notes = new String(body, StandardCharsets.UTF_8);
        if (notes.length() > MAX_NOTES_CHARS || body.length > MAX_NOTES_CHARS * 4) {
            Http.sendError(exchange, 413, "Notes can be at most " + MAX_NOTES_CHARS + " characters");
        } else if (!athlete.saveNotes(ride, notes)) {
            Http.sendError(exchange, 404, "Not found");
        } else {
            Http.sendJson(exchange, 200, Map.of("notes", notes));
        }
    }

    private static void sendLaps(HttpExchange exchange, Athlete athlete, RideSummary ride) throws IOException {
        FitActivity activity = athlete.activity(ride);
        if (activity == null) {
            sendMissingFile(exchange, athlete);
            return;
        }
        Map<String, Object> laps = RideLaps.build(measuredAgainstThreshold(activity, ride));
        laps.put("threshold", ride.threshold() == null ? null : ride.threshold().toMap());
        Http.sendJson(exchange, 200, laps);
    }
}
