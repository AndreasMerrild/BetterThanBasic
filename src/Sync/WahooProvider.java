package Sync;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Rides from a Wahoo account, with Wahoo's Cloud API (https://cloud-api.wahooligan.com). An app made there as
 * "Sandbox" may send 25 requests per 5 minutes, 100 per hour and 250 per day; logging in and fetching files do
 * not count.
 */
public final class WahooProvider implements SyncProvider {
    private static final String NAME = "Wahoo";
    /**
     * The workout types that are rides on a bike (biking, cyclocross, indoor, mountain, recumbent, road, track, exercise
     * bike, cycling class, trainer, e-bike, virtual and handcycling): this program only knows cycling, so
     * a run or a swim would only disturb the numbers and the km on the bikes.
     */
    private static final Set<Long> BIKE_TYPES = Set.of(0L, 11L, 12L, 13L, 14L, 15L, 16L, 21L, 49L, 61L, 64L, 68L, 70L);

    private final String address;

    public WahooProvider() {
        this("https://api.wahooligan.com");
    }

    /** @param address where the API is; another one only for tests */
    public WahooProvider(String address) {
        this.address = address;
    }

    @Override
    public String id() {
        return "wahoo";
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String developerSite() {
        return "https://developers.wahooligan.com/applications";
    }

    @Override
    public boolean needsHttps() {
        return true;
    }

    @Override
    public List<String> setupSteps() {
        return List.of(
                "Sign in on Wahoo's developer site and add an application. \"Sandbox\" is enough for your own rides.",
                "Give it the redirect address below, written exactly the same. Wahoo only accepts https, which this "
                        + "program does not have, so the browser shows an error page after you log in. "
                        + "This page then tells how to finish.",
                "Choose the scopes user_read and workouts_read.",
                "Copy its client ID and client secret to the fields below. "
                        + "An application with \"Confidential?\" set to No needs no secret.");
    }

    @Override
    public OAuth oauth() {
        return new OAuth(NAME, address + "/oauth/authorize", address + "/oauth/token", "user_read workouts_read");
    }

    @Override
    public String accountName(SyncTokens tokens) throws SyncException {
        Map<?, ?> user = get("/v1/user", tokens);
        String name = (text(user.get("first")) + " " + text(user.get("last"))).trim();
        return name.isEmpty() ? null : name;
    }

    @Override
    public SyncPage rides(SyncTokens tokens, int page) throws SyncException {
        Map<?, ?> answer = get("/v1/workouts?page=" + page, tokens);
        if (!(answer.get("workouts") instanceof List<?> workouts)) {
            throw new SyncException(SyncException.Kind.UNAVAILABLE, NAME + " gave an answer without workouts");
        }
        List<SyncRide> rides = new ArrayList<>();
        for (Object workout : workouts) {
            SyncRide ride = workout instanceof Map<?, ?> fields ? ride(fields) : null;
            if (ride != null) {
                rides.add(ride);
            }
        }
        double seen = (page - 1) * number(answer.get("per_page")) + workouts.size();
        double total = number(answer.get("total")); // 0 when it is not told: then the list ends with an empty page
        return new SyncPage(rides, workouts.isEmpty() || (total > 0 && seen >= total));
    }

    /** The workout as a ride; null when it is not one, or still planned. */
    private static SyncRide ride(Map<?, ?> workout) {
        Instant start = time(workout.get("starts"));
        boolean bike = workout.get("workout_type_id") instanceof Number type && BIKE_TYPES.contains(type.longValue());
        if (!bike || start == null || start.isAfter(Instant.now()) || !(workout.get("id") instanceof Number id)) {
            return null;
        }
        double seconds = workout.get("workout_summary") instanceof Map<?, ?> summary
                ? number(summary.get("duration_total_accum")) : 0;
        if (seconds <= 0) {
            seconds = number(workout.get("minutes")) * 60;
        }
        return new SyncRide(String.valueOf(id.longValue()), start, Math.round(seconds), fileLink(workout));
    }

    @Override
    public byte[] download(SyncTokens tokens, SyncRide ride) throws SyncException {
        // The list does not always tell where the file is; the workout itself does.
        String link = ride.link() != null ? ride.link() : fileLink(get("/v1/workouts/" + ride.id(), tokens));
        return link == null ? null : SyncHttp.send(NAME, SyncHttp.request(NAME, link));
    }

    @Override
    public void disconnect(SyncTokens tokens) throws SyncException {
        SyncHttp.send(NAME, SyncHttp.request(NAME, address + "/v1/permissions", tokens).DELETE());
    }

    private Map<?, ?> get(String path, SyncTokens tokens) throws SyncException {
        return SyncHttp.sendForJson(NAME, SyncHttp.request(NAME, address + path, tokens));
    }

    /** Where the workout's FIT file is, or null when it has none (yet). */
    private static String fileLink(Map<?, ?> workout) {
        return workout.get("workout_summary") instanceof Map<?, ?> summary
                && summary.get("file") instanceof Map<?, ?> file
                && file.get("url") instanceof String link && !link.isBlank() ? link : null;
    }

    /** Wahoo writes decimals as text ("275.00"); 0 when it is not a number. */
    private static double number(Object value) {
        try {
            return value instanceof Number number ? number.doubleValue() : Double.parseDouble(text(value));
        } catch (NumberFormatException exception) {
            return 0;
        }
    }

    private static String text(Object value) {
        return value instanceof String text ? text.trim() : "";
    }

    private static Instant time(Object value) {
        try {
            return OffsetDateTime.parse(text(value)).toInstant();
        } catch (DateTimeException exception) {
            return null;
        }
    }
}
