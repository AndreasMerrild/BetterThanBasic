package Server;

import Fit.FitActivity;
import Fit.JsonReader;
import Fit.ManualActivityFile;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.function.Function;

/**
 * Reads a ride entered by hand from the body of {@code POST /api/activities/manual}: a JSON object with
 * {@code "date"} (YYYY-MM-DD) and {@code "time"} (HH:MM) of the start in the viewer's time zone, the duration as
 * {@code "hours"}, {@code "minutes"} and {@code "seconds"}, and {@code "distanceKm"}, {@code "avgPower"},
 * {@code "normalizedPower"}, {@code "avgHeartRate"}, {@code "maxHeartRate"}, {@code "avgCadence"},
 * {@code "calories"} and {@code "elevationGainM"}. Each number may be a JSON number or text as typed (a decimal
 * comma is fine); 0, empty or left out means not known.
 */
final class ManualRideForm {
    static final long MAX_HOURS = ManualActivityFile.MAX_DURATION_SECONDS / 3600; // 99:59:59 at most
    static final double MAX_WATTS = 3_000;
    static final double MAX_HEART_RATE = 250;
    static final double MAX_CADENCE = 250;
    static final double MAX_CALORIES = 50_000;
    static final double MAX_ELEVATION_M = 30_000;

    private ManualRideForm() {
    }

    /**
     * The ride in the body, which must have started by {@code now}.
     *
     * @param zone the viewer's time zone, which the date and time are in
     * @throws IllegalArgumentException when something is missing or out of range, with a message for the athlete
     */
    static FitActivity read(byte[] body, ZoneId zone, Instant now) {
        Map<?, ?> form = form(body);
        Instant start = start(form, zone);
        if (start.isAfter(now)) {
            throw new IllegalArgumentException("The ride cannot start in the future");
        }
        Duration duration = Duration.ofHours(wholeNumber(form, "hours", "Hours", MAX_HOURS))
                .plusMinutes(wholeNumber(form, "minutes", "Minutes", 59))
                .plusSeconds(wholeNumber(form, "seconds", "Seconds", 59));
        double distanceKm = number(form, "distanceKm", "Distance", ActivitiesHandler.MAX_DISTANCE_KM);
        double avgPower = number(form, "avgPower", "Average power", MAX_WATTS);
        double normalizedPower = number(form, "normalizedPower", "Normalized power", MAX_WATTS);
        double avgHeartRate = number(form, "avgHeartRate", "Average heart rate", MAX_HEART_RATE);
        long maxHeartRate = wholeNumber(form, "maxHeartRate", "Max heart rate", (long) MAX_HEART_RATE);
        double avgCadence = number(form, "avgCadence", "Average cadence", MAX_CADENCE);
        long calories = wholeNumber(form, "calories", "Calories", (long) MAX_CALORIES);
        double elevationGainM = number(form, "elevationGainM", "Elevation gain", MAX_ELEVATION_M);

        // 0 is not known, so only two known values are compared.
        if (avgPower > 0 && normalizedPower > 0 && normalizedPower < avgPower) {
            throw new IllegalArgumentException("Normalized power cannot be below the average power");
        }
        if (avgHeartRate > 0 && maxHeartRate > 0 && maxHeartRate < avgHeartRate) {
            throw new IllegalArgumentException("Max heart rate cannot be below the average heart rate");
        }
        // Both keep 0 as not known (null).
        FitActivity.ManualTotals manual = new FitActivity.ManualTotals(distanceKm, avgPower, normalizedPower,
                avgHeartRate, (int) maxHeartRate, avgCadence);
        FitActivity.SessionTotals totals = new FitActivity.SessionTotals(calories > 0 ? (int) calories : null,
                elevationGainM > 0 ? elevationGainM : null, null);
        return FitActivity.enteredByHand(start, duration, manual, totals);
    }

    private static Map<?, ?> form(byte[] body) {
        try {
            if (JsonReader.parse(new String(body, StandardCharsets.UTF_8)) instanceof Map<?, ?> form) {
                return form;
            }
        } catch (IllegalArgumentException exception) {
            // not JSON: answered below
        }
        throw new IllegalArgumentException("Send the ride as a JSON object");
    }

    /** The start: the date and time of day in {@code zone}, from 1970 on (ride ids are positive epoch ms). */
    private static Instant start(Map<?, ?> form, ZoneId zone) {
        LocalDate date = parsed(form, "date", LocalDate::parse, "Choose the day of the ride (YYYY-MM-DD)");
        LocalTime time = parsed(form, "time", LocalTime::parse, "Choose the time the ride started (HH:MM)");
        Instant start = date.atTime(time).atZone(zone).toInstant();
        if (start.isBefore(Instant.EPOCH)) {
            throw new IllegalArgumentException("The ride must be from 1970 or later");
        }
        return start;
    }

    /** The text at {@code key} read by {@code parse}; {@code message} when it is missing or unreadable. */
    private static <T> T parsed(Map<?, ?> form, String key, Function<String, T> parse, String message) {
        if (form.get(key) instanceof String text && !text.isBlank()) {
            try {
                return parse.apply(text.trim());
            } catch (DateTimeParseException exception) {
                // answered below
            }
        }
        throw new IllegalArgumentException(message);
    }

    /**
     * The number at {@code key}, from 0 to {@code max}; 0 when it is left out or empty.
     *
     * @param label what it is called in the message when it is not such a number
     */
    private static double number(Map<?, ?> form, String key, String label, double max) {
        Object value = form.get(key);
        if (value == null || value instanceof String text && text.isBlank()) {
            return 0;
        }
        double number = Double.NaN;
        if (value instanceof Double typed) {
            number = typed;
        } else if (value instanceof String text) {
            try {
                number = Double.parseDouble(text.trim().replace(',', '.'));
            } catch (NumberFormatException exception) {
                // not a number: answered below
            }
        }
        if (!(number >= 0 && number <= max)) {
            throw new IllegalArgumentException(label + " must be a number from 0 to " + (long) max);
        }
        return number;
    }

    /** A {@link #number} without decimals. */
    private static long wholeNumber(Map<?, ?> form, String key, String label, long max) {
        double number = number(form, key, label, max);
        if (number != Math.rint(number)) {
            throw new IllegalArgumentException(label + " must be a whole number from 0 to " + max);
        }
        return (long) number;
    }
}
