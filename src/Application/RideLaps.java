package Application;

import Fit.FitActivity;
import Fit.FitLap;
import Fit.FitRecord;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * A ride's lap breakdown, ready to show: for every lap its timing, distance, speed, power (average,
 * normalized, maximum), intensity factor, TSS, left/right balance, heart rate and cadence (average,
 * maximum, minimum), plus the same numbers for the whole ride.
 *
 * Each lap's numbers are worked out from the recorded seconds inside it, by cutting them out as a
 * small {@link FitActivity} of their own. That reuses exactly the ride calculations (NP, IF, TSS …),
 * gives every lap a normalized power (FIT files don't store one per lap) and treats FIT and
 * GoldenCheetah rides the same. Only the distance comes from the head unit's lap when it has one.
 */
public final class RideLaps {
    /** Below this the rider is coasting or stopping (sensors report e.g. 1–10 rpm), so it is not a "minimum cadence". */
    static final int MIN_PEDALLING_CADENCE = 20;

    private RideLaps() {
    }

    /** One lap: its number, where it starts in the ride, its distance and its recorded seconds. */
    record LapPart(int number, double startSeconds, Double distanceKm, FitActivity part) {
    }

    public static Map<String, Object> build(FitActivity activity) {
        List<Map<String, Object>> laps = new ArrayList<>();
        for (LapPart lap : parts(activity)) {
            Map<String, Object> row = numbers(lap.part(), lap.distanceKm());
            row.put("number", lap.number());
            row.put("startSeconds", lap.startSeconds());
            laps.add(row);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("ftp", activity.functionalThresholdPower());
        result.put("laps", laps);
        result.put("total", numbers(activity, activity.distanceKilometers()));
        return result;
    }

    /** The ride's laps, each with the recorded seconds inside it as an activity of its own. */
    static List<LapPart> parts(FitActivity activity) {
        Instant rideStart = activity.startTime();
        List<LapPart> parts = new ArrayList<>();
        for (FitLap lap : activity.laps()) {
            if (lap.startTime() == null || lap.duration() == null || lap.duration().isZero() || rideStart == null) {
                continue;
            }
            Instant end = lap.startTime().plus(lap.duration());
            List<FitRecord> inside = activity.records().stream()
                    .filter(r -> r.timestamp() != null
                            && !r.timestamp().isBefore(lap.startTime()) && r.timestamp().isBefore(end))
                    .toList();
            FitActivity part = new FitActivity(activity.deviceName(), lap.startTime(), end,
                    activity.functionalThresholdPower(), inside);
            Double distanceKm = lap.distanceMeters() != null && lap.distanceMeters() > 0
                    ? lap.distanceMeters() / 1000.0 : part.recordedDistanceKilometers();
            double startSeconds = Duration.between(rideStart, lap.startTime()).toMillis() / 1000.0;
            parts.add(new LapPart(parts.size() + 1, startSeconds, distanceKm, part));
        }
        return parts;
    }

    /** The numbers shown for one lap (or the whole ride). */
    static Map<String, Object> numbers(FitActivity part, Double distanceKm) {
        double seconds = part.duration().toMillis() / 1000.0;
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("durationSeconds", seconds);
        row.put("distanceKm", distanceKm != null && distanceKm > 0 ? distanceKm : null);
        row.put("avgSpeedKmh", positive(part.averageSpeed()));
        row.put("maxSpeedKmh", max(part, r -> r.speed() == null ? null : r.speed() * 3.6));
        row.put("avgPower", part.averagePower());
        row.put("normalizedPower", positive(part.normalizedPower()));
        row.put("maxPower", max(part, r -> r.power() == null ? null : r.power().doubleValue()));
        row.put("intensityFactor", positive(part.intensityFactor()));
        row.put("tss", positive(part.TSS()));
        row.put("leftBalance", leftBalance(part));
        row.put("avgHeartRate", part.averageHeartRate());
        row.put("maxHeartRate", part.maxHeartRate());
        row.put("minHeartRate", part.minHeartRate());
        row.put("avgCadence", part.averageCadence());
        row.put("maxCadence", max(part, r -> r.cadence() == null ? null : r.cadence().doubleValue()));
        row.put("minCadence", min(part, r -> r.cadence() == null || r.cadence() < MIN_PEDALLING_CADENCE
                ? null : r.cadence().doubleValue()));
        return row;
    }

    /**
     * The left leg's average share of the power in percent, over the samples where the rider pedalled
     * (power above zero) and the power meter measured each leg; null when it did not.
     */
    static Double leftBalance(FitActivity part) {
        return part.records().stream()
                .filter(r -> r.leftBalance() != null && r.power() != null && r.power() > 0)
                .mapToDouble(FitRecord::leftBalance)
                .average().stream().boxed().findFirst().orElse(null);
    }

    private static Double max(FitActivity part, Function<FitRecord, Double> read) {
        return part.records().stream().map(read).filter(Objects::nonNull)
                .mapToDouble(Double::doubleValue).max().stream().boxed()
                .filter(value -> value > 0).findFirst().orElse(null);
    }

    /** The lowest value above zero (zero cadence is coasting, not a low cadence). */
    private static Double min(FitActivity part, Function<FitRecord, Double> read) {
        return part.records().stream().map(read).filter(v -> v != null && v > 0)
                .mapToDouble(Double::doubleValue).min().stream().boxed().findFirst().orElse(null);
    }

    private static Double positive(Double value) {
        return value != null && value > 0 && Double.isFinite(value) ? value : null;
    }

    private static Double positive(double value) {
        return value > 0 && Double.isFinite(value) ? value : null;
    }
}
