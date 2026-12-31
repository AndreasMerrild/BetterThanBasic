package Fit;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The file a ride entered by hand is kept in (see {@link FitActivity#enteredByHand}): a ride that was not
 * recorded, so only its start, its length and the totals the rider knew are saved, never any seconds.
 *
 * <p>Layout: {@code {"manualActivity": {"start": "2026-12-28T11:00:00Z", "durationSeconds", "distanceKm",
 * "avgPower", "normalizedPower", "avgHeartRate", "maxHeartRate", "avgCadence", "calories", "elevationGainM"}}},
 * where an unknown value is {@code null}. It is a {@code .json} file like a GoldenCheetah ride, so it is found,
 * uploaded and read like every other training file ({@link TrainingFiles}); the {@code manualActivity} object
 * tells the two apart.
 */
public final class ManualActivityFile {
    /** Longest ride that can be entered by hand: 99:59:59. */
    public static final long MAX_DURATION_SECONDS = 100 * 3600 - 1;

    private static final String ROOT = "manualActivity";
    private static final DateTimeFormatter FILE_NAME_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private ManualActivityFile() {
    }

    /** The file's name, after the ride's start in {@code zone}: e.g. {@code manual-20261228-110000.json}. */
    public static String fileName(Instant start, ZoneId zone) {
        return "manual-" + FILE_NAME_TIME.format(start.atZone(zone)) + ".json";
    }

    /** Whether parsed JSON (see {@link JsonReader}) holds a ride entered by hand. */
    static boolean isManual(Object json) {
        return json instanceof Map<?, ?> root && root.get(ROOT) instanceof Map<?, ?>;
    }

    /** The file's text for a ride entered by hand. */
    public static String write(FitActivity activity) {
        if (!activity.isManual() || activity.startTime() == null) {
            throw new IllegalArgumentException("Only a ride entered by hand is saved in this file");
        }
        FitActivity.ManualTotals manual = activity.manual();
        Map<String, Object> ride = new LinkedHashMap<>();
        ride.put("start", activity.startTime().toString());
        ride.put("durationSeconds", activity.duration().toSeconds());
        ride.put("distanceKm", manual.distanceKm());
        ride.put("avgPower", manual.avgPower());
        ride.put("normalizedPower", manual.normalizedPower());
        ride.put("avgHeartRate", manual.avgHeartRate());
        ride.put("maxHeartRate", manual.maxHeartRate());
        ride.put("avgCadence", manual.avgCadence());
        ride.put("calories", activity.totals().calories());
        ride.put("elevationGainM", activity.totals().ascentMeters());
        return JsonWriter.write(Map.of(ROOT, ride));
    }

    /** Reads parsed JSON that {@link #isManual} holds a ride entered by hand. */
    static FitActivity read(Object json) {
        Map<?, ?> ride = (Map<?, ?>) ((Map<?, ?>) json).get(ROOT);
        Double seconds = number(ride.get("durationSeconds"));
        if (seconds == null || seconds < 0 || seconds > MAX_DURATION_SECONDS) {
            throw new IllegalArgumentException("The ride has no duration from 0 to " + MAX_DURATION_SECONDS + " seconds.");
        }
        FitActivity.ManualTotals manual = new FitActivity.ManualTotals(number(ride.get("distanceKm")),
                number(ride.get("avgPower")), number(ride.get("normalizedPower")), number(ride.get("avgHeartRate")),
                positiveInteger(ride.get("maxHeartRate")), number(ride.get("avgCadence")));
        Double ascent = number(ride.get("elevationGainM"));
        FitActivity.SessionTotals totals = new FitActivity.SessionTotals(positiveInteger(ride.get("calories")),
                ascent == null || ascent <= 0 ? null : ascent, null);
        return FitActivity.enteredByHand(start(ride.get("start")), Duration.ofSeconds(Math.round(seconds)), manual,
                totals);
    }

    private static Instant start(Object value) {
        if (!(value instanceof String text)) {
            throw new IllegalArgumentException("The ride has no start.");
        }
        try {
            return Instant.parse(text.trim());
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("Unreadable start \"" + text.trim() + "\"");
        }
    }

    private static Double number(Object value) {
        return value instanceof Double number && Double.isFinite(number) ? number : null;
    }

    private static Integer positiveInteger(Object value) {
        Double number = number(value);
        return number == null || number < 0.5 || number > Integer.MAX_VALUE ? null : (int) Math.round(number);
    }
}
