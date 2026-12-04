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
    /** Holes in the recording up to this long are drawn as a line; longer ones (real pauses) break it. */
    private static final double BRIDGE_SECONDS = 10;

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
        return build(activity, points, null, null);
    }

    /**
     * Graph data for part of the ride, e.g. one lap: only the time from {@code fromSeconds} to
     * {@code toSeconds} after the start (null = from the start / to the end). Point times stay in
     * seconds from the start of the ride, and the averages and maxima are for that part only.
     * Power is smoothed over the whole ride first, so the part's first seconds are smoothed correctly.
     */
    public static Map<String, Object> build(FitActivity activity, int points, Double fromSeconds, Double toSeconds) {
        List<FitRecord> records = timedRecords(activity);
        if (records.isEmpty()) {
            return graph(0, 0, 0, List.of(), List.of(), List.of());
        }

        Instant first = records.get(0).timestamp();
        double[] allSeconds = secondsFrom(first, records);
        double total = Math.max(allSeconds[allSeconds.length - 1], 1);
        double from = fromSeconds == null ? 0 : Math.max(0, Math.min(fromSeconds, total));
        double to = toSeconds == null ? total : Math.max(from, Math.min(toSeconds, total));
        double span = Math.max(to - from, 1);

        // The records inside the window: one run, since they are in time order.
        int lo = 0;
        while (lo < allSeconds.length && allSeconds[lo] < from) {
            lo++;
        }
        int hi = lo;
        while (hi < allSeconds.length && (allSeconds[hi] < to || (toSeconds == null && allSeconds[hi] <= to))) {
            hi++;
        }
        if (hi - lo < 2) {
            return graph(total, from, to, List.of(), lapStarts(activity, first, from, to), List.of());
        }
        double[] seconds = Arrays.copyOfRange(allSeconds, lo, hi);
        int count = pointCount(points, hi - lo);
        int[] bucket = buckets(seconds, from, span, count);

        List<Map<String, Object>> series = new ArrayList<>();
        for (Measure measure : MEASURES) {
            Double[] allRaw = values(records, measure);
            Double[] raw = Arrays.copyOfRange(allRaw, lo, hi);
            if (Arrays.stream(raw).noneMatch(v -> v != null && v > 0)) {
                continue; // nothing recorded for this measure here (e.g. no power meter)
            }
            Double[] shown = measure.key().equals("power")
                    ? Arrays.copyOfRange(smooth(allSeconds, allRaw, POWER_SMOOTHING_SECONDS), lo, hi) : raw;
            series.add(series(measure, raw, shown, seconds, bucket, count));
        }
        return graph(total, from, to, pointTimes(from, span, count), lapStarts(activity, first, from, to), series);
    }

    private static Map<String, Object> graph(double durationSeconds, double from, double to, List<Double> times,
                                             List<Double> lapStarts, List<Map<String, Object>> series) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("durationSeconds", durationSeconds);
        result.put("from", from); // the shown part, in seconds from the start of the ride
        result.put("to", to);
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

    /** Point i covers the time from i/count to (i+1)/count of the shown part; its time is the middle of that. */
    private static List<Double> pointTimes(double from, double span, int count) {
        List<Double> times = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            times.add(from + (i + 0.5) * span / count);
        }
        return times;
    }

    /** Which point each record belongs to. */
    private static int[] buckets(double[] seconds, double from, double span, int count) {
        int[] bucket = new int[seconds.length];
        for (int i = 0; i < seconds.length; i++) {
            bucket[i] = Math.max(0, Math.min(count - 1, (int) ((seconds[i] - from) / span * count)));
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

    /** Where each lap starts inside the shown part (not at its very edges), in seconds from the start of the ride. */
    private static List<Double> lapStarts(FitActivity activity, Instant first, double from, double to) {
        List<Double> lapStarts = new ArrayList<>();
        for (FitLap lap : activity.laps()) {
            if (lap.startTime() != null) {
                double at = Duration.between(first, lap.startTime()).toMillis() / 1000.0;
                if (at > from && at < to) {
                    lapStarts.add(at);
                }
            }
        }
        return lapStarts;
    }

    private static Map<String, Object> series(Measure measure, Double[] raw, Double[] shown, double[] seconds,
                                              int[] bucket, int count) {
        List<Double> values = bucketAverages(shown, seconds, bucket, count, measure.digits());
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

    /**
     * The average value in each point. A point with no samples in it is bridged (drawn on a straight
     * line between its neighbours) when the samples on either side are at most {@link #BRIDGE_SECONDS}
     * apart: that is just a dropped sample, or a point narrower than the recording interval. Longer
     * holes are real pauses in the recording and stay null, so the line breaks there.
     */
    private static List<Double> bucketAverages(Double[] shown, double[] seconds, int[] bucket, int count, int digits) {
        double[] sum = new double[count];
        int[] samples = new int[count];
        double[] firstSecond = new double[count];
        double[] lastSecond = new double[count];
        for (int i = 0; i < shown.length; i++) {
            if (shown[i] != null) {
                int b = bucket[i];
                if (samples[b] == 0) {
                    firstSecond[b] = seconds[i];
                }
                lastSecond[b] = seconds[i];
                sum[b] += shown[i];
                samples[b]++;
            }
        }
        Double[] values = new Double[count];
        for (int i = 0; i < count; i++) {
            values[i] = samples[i] == 0 ? null : sum[i] / samples[i];
        }

        // Bridge short holes between two points that have samples.
        int previous = -1;
        for (int i = 0; i < count; i++) {
            if (values[i] == null) {
                continue;
            }
            if (previous >= 0 && i - previous > 1 && firstSecond[i] - lastSecond[previous] <= BRIDGE_SECONDS) {
                for (int hole = previous + 1; hole < i; hole++) {
                    double share = (double) (hole - previous) / (i - previous);
                    values[hole] = values[previous] + (values[i] - values[previous]) * share;
                }
            }
            previous = i;
        }

        List<Double> rounded = new ArrayList<>(count);
        for (Double value : values) {
            rounded.add(value == null ? null : round(value, digits));
        }
        return rounded;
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
