package Application;

import Fit.FitActivity;
import Fit.FitLap;
import Fit.FitRecord;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * The data for a ride's graphs, ready to draw: power (3 s moving average, like the console app's
 * graph), heart rate, speed and cadence, each reduced to at most one point per pixel column, with
 * its average and maximum. Series without any data are left out.
 */
public final class RideGraph {
    public static final int MIN_POINTS = 50;
    public static final int MAX_POINTS = 4000;
    private static final int POWER_SMOOTHING_SECONDS = 3;

    private RideGraph() {
    }

    /** One measure: how to read it from a record and how to round it. */
    private record Measure(String key, String unit, int digits, Function<FitRecord, Double> read) {
    }

    private static final List<Measure> MEASURES = List.of(
            new Measure("power", "W", 0, r -> r.power() == null ? null : r.power().doubleValue()),
            new Measure("hr", "bpm", 0, r -> r.heartRate() == null ? null : r.heartRate().doubleValue()),
            new Measure("speed", "km/h", 1, r -> r.speed() == null ? null : r.speed() * 3.6),
            new Measure("cadence", "rpm", 0, r -> r.cadence() == null ? null : r.cadence().doubleValue()));

    /**
     * @param points how many points to return per series (usually the graph's width in pixels)
     */
    public static Map<String, Object> build(FitActivity activity, int points) {
        List<FitRecord> records = timedRecords(activity);
        if (records.isEmpty()) {
            return graph(0, List.of(), List.of(), List.of());
        }

        Instant first = records.get(0).timestamp();
        double[] seconds = secondsFrom(first, records);
        double total = Math.max(seconds[seconds.length - 1], 1);
        int count = pointCount(points, records.size());
        int[] bucket = buckets(seconds, total, count);

        List<Map<String, Object>> series = new ArrayList<>();
        for (Measure measure : MEASURES) {
            Double[] raw = values(records, measure);
            if (Arrays.stream(raw).noneMatch(v -> v != null && v > 0)) {
                continue; // nothing recorded for this measure (e.g. no power meter)
            }
            Double[] shown = measure.key().equals("power") ? smooth(seconds, raw, POWER_SMOOTHING_SECONDS) : raw;
            series.add(series(measure, raw, shown, bucket, count));
        }
        return graph(total, pointTimes(total, count), lapStarts(activity, first, total), series);
    }

    private static Map<String, Object> graph(double durationSeconds, List<Double> times, List<Double> lapStarts,
                                             List<Map<String, Object>> series) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("durationSeconds", durationSeconds);
        result.put("t", times);
        result.put("lapStarts", lapStarts);
        result.put("series", series);
        return result;
    }

    /** The records that have a time, in time order. */
    private static List<FitRecord> timedRecords(FitActivity activity) {
        return activity.records().stream()
                .filter(record -> record.timestamp() != null)
                .sorted(Comparator.comparing(FitRecord::timestamp))
                .toList();
    }

    private static double[] secondsFrom(Instant first, List<FitRecord> records) {
        double[] seconds = new double[records.size()];
        for (int i = 0; i < records.size(); i++) {
            seconds[i] = Duration.between(first, records.get(i).timestamp()).toMillis() / 1000.0;
        }
        return seconds;
    }

    /** The asked number of points, kept between the limits and never more than there are records (but at least 2). */
    private static int pointCount(int asked, int recordCount) {
        int count = Math.max(MIN_POINTS, Math.min(asked, MAX_POINTS));
        return Math.min(count, Math.max(2, recordCount));
    }

    /** Point i covers the time from i/count to (i+1)/count of the ride; its time is the middle of that. */
    private static List<Double> pointTimes(double total, int count) {
        List<Double> times = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            times.add((i + 0.5) * total / count);
        }
        return times;
    }

    /** Which point each record belongs to. */
    private static int[] buckets(double[] seconds, double total, int count) {
        int[] bucket = new int[seconds.length];
        for (int i = 0; i < seconds.length; i++) {
            bucket[i] = Math.min(count - 1, (int) (seconds[i] / total * count));
        }
        return bucket;
    }

    private static Double[] values(List<FitRecord> records, Measure measure) {
        Double[] raw = new Double[records.size()];
        for (int i = 0; i < records.size(); i++) {
            raw[i] = measure.read().apply(records.get(i));
        }
        return raw;
    }

    /** Where each lap after the first starts, in seconds from the start of the ride. */
    private static List<Double> lapStarts(FitActivity activity, Instant first, double total) {
        List<Double> lapStarts = new ArrayList<>();
        for (FitLap lap : activity.laps()) {
            if (lap.startTime() != null) {
                double at = Duration.between(first, lap.startTime()).toMillis() / 1000.0;
                if (at > 0 && at < total) {
                    lapStarts.add(at);
                }
            }
        }
        return lapStarts;
    }

    private static Map<String, Object> series(Measure measure, Double[] raw, Double[] shown, int[] bucket, int count) {
        List<Double> values = bucketAverages(shown, bucket, count, measure.digits());
        List<Double> drawn = values.stream().filter(Objects::nonNull).toList();

        Map<String, Object> map = new LinkedHashMap<>();
        map.put("key", measure.key());
        map.put("unit", measure.unit());
        map.put("digits", measure.digits());
        map.put("average", round(average(raw), measure.digits()));
        map.put("max", round(positiveExtreme(raw, true), measure.digits()));
        map.put("min", round(positiveExtreme(raw, false), measure.digits()));
        // Range of the drawn line, for the graph's scale.
        map.put("shownMin", drawn.stream().mapToDouble(Double::doubleValue).min().orElse(Double.POSITIVE_INFINITY));
        map.put("shownMax", drawn.stream().mapToDouble(Double::doubleValue).max().orElse(Double.NEGATIVE_INFINITY));
        map.put("values", values);
        return map;
    }

    /** The average value in each point (null = nothing recorded there: the line breaks). */
    private static List<Double> bucketAverages(Double[] shown, int[] bucket, int count, int digits) {
        double[] sum = new double[count];
        int[] samples = new int[count];
        for (int i = 0; i < shown.length; i++) {
            if (shown[i] != null) {
                sum[bucket[i]] += shown[i];
                samples[bucket[i]]++;
            }
        }
        List<Double> values = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            values.add(samples[i] == 0 ? null : round(sum[i] / samples[i], digits));
        }
        return values;
    }

    /** Average over every recorded sample, zeros included (matches the training summary). */
    private static double average(Double[] raw) {
        double total = 0;
        int recorded = 0;
        for (Double value : raw) {
            if (value != null) {
                total += value;
                recorded++;
            }
        }
        return total / recorded;
    }

    /** Highest (or lowest) of the samples that were above zero. */
    private static double positiveExtreme(Double[] raw, boolean highest) {
        double extreme = highest ? Double.NEGATIVE_INFINITY : Double.POSITIVE_INFINITY;
        for (Double value : raw) {
            if (value != null && value > 0) {
                extreme = highest ? Math.max(extreme, value) : Math.min(extreme, value);
            }
        }
        return extreme;
    }

    /** Trailing moving average over {@code windowSeconds}. */
    private static Double[] smooth(double[] seconds, Double[] values, int windowSeconds) {
        Double[] out = new Double[values.length];
        int start = 0;
        double sum = 0;
        int count = 0;
        for (int i = 0; i < values.length; i++) {
            if (values[i] != null) {
                sum += values[i];
                count++;
            }
            while (seconds[i] - seconds[start] >= windowSeconds) {
                if (values[start] != null) {
                    sum -= values[start];
                    count--;
                }
                start++;
            }
            out[i] = values[i] == null || count == 0 ? null : sum / count;
        }
        return out;
    }

    private static double round(double value, int digits) {
        double factor = Math.pow(10, digits);
        return Math.round(value * factor) / factor;
    }
}
