package Application;

import CP.cp;
import Fit.FitActivity;
import Fit.FitRecord;
import Ftp.ftp;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * A ride's summary page: time (elapsed, riding, paused), every average and maximum, NP, VI, IF, TSS,
 * left/right balance, time in each power zone, W′ (balance through the ride, deepest depletion, work
 * above Critical Power) and the best power for each duration in the whole ride and in each lap.
 */
public final class RideAnalysis {
    /** Durations shown in the best-power-per-lap table. */
    static final int[] BEST_POWER_SECONDS = {1, 5, 10, 30, 60, 120, 300, 600, 1200, 1800, 3600};

    private RideAnalysis() {
    }

    /**
     * @param ride          the ride's summary (its own best power curve is already worked out)
     * @param rides         all the athlete's rides, for the Critical Power and W′ in force on the ride's date
     * @param thresholdDays Critical Power uses the best efforts of this many days up to the ride (0 = all earlier rides)
     * @param points        points for the W′ balance graph (usually its width in pixels)
     * @param weightKg      the athlete's weight, for the aerobic capacity (null when not set)
     */
    public static Map<String, Object> build(FitActivity activity, RideSummary ride, List<RideSummary> rides,
                                            int thresholdDays, int points, Double weightKg) {
        List<FitRecord> records = RideGraph.timedRecords(activity);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("time", time(activity, records));

        Map<String, Object> metrics = RideLaps.numbers(activity, activity.distanceKilometers());
        double np = activity.normalizedPower();
        Double average = activity.averagePower();
        // Entered by hand without a normalized power, the average power stands in for it: that says nothing about VI.
        boolean npKnown = !activity.isManual() || activity.manual().normalizedPower() != null;
        metrics.put("variabilityIndex", npKnown && np > 0 && average != null && average > 0 ? np / average : null);
        metrics.put("distanceEdited", activity.isDistanceEdited());
        double recordedKm = activity.deviceDistanceKilometers();
        metrics.put("recordedDistanceKm", recordedKm > 0 ? recordedKm : null);
        metrics.put("efficiencyFactor", efficiencyFactor(np, activity.averageHeartRate()));
        metrics.put("aerobicCapacity", aerobicCapacity(ride.bestPower().get(FIVE_MINUTES), weightKg));
        FitActivity.SessionTotals totals = activity.totals();
        metrics.put("calories", totals.calories());
        metrics.put("elevationGainM", totals.ascentMeters());
        metrics.put("elevationLossM", totals.descentMeters());
        result.put("metrics", metrics);

        result.put("powerZones", activity.isManual() ? unavailable(ENTERED_BY_HAND)
                : timeInZones(records, ride.threshold()));
        result.put("wPrime", wPrime(records, ride, rides, thresholdDays, activity, points));
        result.put("bestPower", bestPowerPerLap(activity, ride));
        return result;
    }

    /** Why a ride without recorded power has no time in zones or W′ balance. */
    static final String NO_POWER = "This ride has no power data.";
    /** The same for a ride entered by hand, which may have a typed-in average power but no seconds. */
    static final String ENTERED_BY_HAND =
            "This ride was entered by hand, so it has no power second by second to work this out from.";

    /** {@code {"available": false, "reason"}}: something that cannot be shown for the ride, and why. */
    private static Map<String, Object> unavailable(String reason) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("available", false);
        result.put("reason", reason);
        return result;
    }

    // ---------- Efficiency and aerobic capacity ----------

    private static final int FIVE_MINUTES = 300;

    /** Efficiency factor: Normalized Power per heartbeat (NP / average heart rate); null without power or heart rate. */
    static Double efficiencyFactor(double normalizedPower, Double averageHeartRate) {
        return normalizedPower > 0 && averageHeartRate != null && averageHeartRate > 0
                ? normalizedPower / averageHeartRate : null;
    }

    /**
     * Aerobic capacity (VO2max estimate, ml/kg/min) from the best 5-minute power:
     * ((0.01251 × P5min) − 0.368) × 1000 / weight. Null without a 5-minute power or a weight.
     */
    static Double aerobicCapacity(Double bestFiveMinutePower, Double weightKg) {
        if (bestFiveMinutePower == null || bestFiveMinutePower <= 0 || weightKg == null || weightKg <= 0) {
            return null;
        }
        return (0.01251 * bestFiveMinutePower - 0.368) * 1000 / weightKg;
    }

    // ---------- Time ----------

    /**
     * Elapsed time (first to last sample), paused time (holes in the recording longer than
     * {@link RideGraph#BRIDGE_SECONDS}, i.e. auto-pause or a stopped head unit) and riding time (the rest).
     */
    private static Map<String, Object> time(FitActivity activity, List<FitRecord> records) {
        double elapsed = activity.duration().toMillis() / 1000.0;
        double paused = 0;
        for (int i = 1; i < records.size(); i++) {
            double gap = Duration.between(records.get(i - 1).timestamp(), records.get(i).timestamp()).toMillis() / 1000.0;
            if (gap > RideGraph.BRIDGE_SECONDS) {
                paused += gap;
            }
        }
        Map<String, Object> time = new LinkedHashMap<>();
        time.put("elapsedSeconds", elapsed);
        time.put("ridingSeconds", Math.max(0, elapsed - paused));
        time.put("pausedSeconds", paused);
        return time;
    }

    // ---------- Time in power zones ----------

    /**
     * How long the ride spent in each of the seven power zones (see {@link ftp#zones}) of the ride's
     * threshold, the same FTP or CP its IF and TSS use: {@code {"available", "reason", "basedOn",
     * "thresholdWatts", "fromHeadUnit", "totalSeconds", "zones": [{"number", "name", "fromWatts", "toWatts",
     * "openEnded", "seconds", "percent"}, ...]}}. A zone runs from its own lower limit up to the next
     * zone's, so no power falls between zones. Each sample counts for the time since the one before it;
     * pauses in the recording (longer than {@link RideGraph#BRIDGE_SECONDS}) and seconds without a power
     * reading are left out, and {@code percent} is the share of the time that is counted.
     */
    public static Map<String, Object> timeInZones(List<FitRecord> records, RideThreshold threshold) {
        boolean hasPower = records.stream().anyMatch(r -> r.power() != null && r.power() > 0);
        if (!hasPower || threshold == null || threshold.watts() <= 0) {
            return unavailable(!hasPower ? NO_POWER
                    : "Power zones need an FTP or CP: the rides before this one have no efforts to work one "
                    + "out from, and the head unit stored no FTP.");
        }
        ftp.Zone[] zones = ftp.zones(threshold.watts());
        double[] spent = new double[zones.length];
        double total = 0;
        double[] seconds = RideGraph.secondsFrom(records.get(0).timestamp(), records);
        for (int i = 1; i < records.size(); i++) {
            double dt = seconds[i] - seconds[i - 1];
            Integer power = records.get(i).power();
            if (dt <= 0 || dt > RideGraph.BRIDGE_SECONDS || power == null) {
                continue;
            }
            int zone = 0;
            while (zone + 1 < zones.length && power >= zones[zone + 1].fromWatts()) {
                zone++;
            }
            spent[zone] += dt;
            total += dt;
        }

        List<Map<String, Object>> list = new ArrayList<>();
        for (int i = 0; i < zones.length; i++) {
            ftp.Zone zone = zones[i];
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("number", zone.number());
            map.put("name", zone.name());
            map.put("fromWatts", Math.round(zone.fromWatts()));
            map.put("toWatts", zone.openEnded() ? null : Math.round(zone.toWatts()));
            map.put("openEnded", zone.openEnded());
            map.put("seconds", spent[i]);
            map.put("percent", total > 0 ? spent[i] / total * 100 : 0.0);
            list.add(map);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("available", true);
        result.put("basedOn", threshold.kind().name());
        result.put("thresholdWatts", threshold.watts());
        result.put("fromHeadUnit", threshold.isFromHeadUnit());
        result.put("totalSeconds", total);
        result.put("zones", list);
        return result;
    }

    // ---------- W′ ----------

    /**
     * W′ through the ride, with the Critical Power and W′ in force on the ride's date: fitted (see
     * {@link cp#fit}) to the best efforts of the rides in the {@code thresholdDays} up to and including
     * this one. The balance follows Skiba's model: above CP it drops by the work done above CP; below
     * CP it recovers exponentially, faster the further below CP (Skiba et al. 2015, as in GoldenCheetah).
     */
    private static Map<String, Object> wPrime(List<FitRecord> records, RideSummary ride, List<RideSummary> rides,
                                              int thresholdDays, FitActivity activity, int points) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("basedOnDays", thresholdDays);
        // The same rides as the ride's FTP/CP for IF and TSS (see RideThreshold), so the CP shown here matches.
        Map<Integer, Double> bests = RideThreshold.windowBests(ride, rides, thresholdDays);
        result.put("ridesUsed", RideThreshold.windowRideCount(ride, rides, thresholdDays));
        cp.Fit fit = cp.fit(bests);
        boolean hasPower = records.stream().anyMatch(r -> r.power() != null && r.power() > 0);
        if (fit == null || !hasPower) {
            result.put("available", false);
            String noPower = activity.isManual() ? ENTERED_BY_HAND : NO_POWER;
            result.put("reason", !hasPower ? noPower
                    : "Not enough hard efforts in that time to work out Critical Power and W′.");
            return result;
        }
        double criticalPower = fit.criticalPower();
        double wPrime = fit.wPrime();

        double[] seconds = RideGraph.secondsFrom(records.get(0).timestamp(), records);
        Double[] balance = new Double[records.size()];
        double current = wPrime;
        double lowest = wPrime;
        double lowestAt = 0;
        double workAbove = 0;
        balance[0] = current / 1000;
        for (int i = 1; i < records.size(); i++) {
            double dt = seconds[i] - seconds[i - 1];
            Integer recorded = records.get(i).power();
            // A pause in the recording (auto-pause, a stop) is rest, whatever the first sample after it
            // says; so is a second without a power reading.
            double power = dt > RideGraph.BRIDGE_SECONDS || recorded == null ? 0 : recorded;
            if (power > criticalPower) {
                double spent = (power - criticalPower) * dt;
                current -= spent;
                workAbove += spent;
            } else {
                // Exact solution of dW/dt = (CP - P) (W′ - W) / W′ over dt, stable for long pauses too.
                current = wPrime - (wPrime - current) * Math.exp(-(criticalPower - power) * dt / wPrime);
            }
            if (current < lowest) {
                lowest = current;
                lowestAt = seconds[i];
            }
            balance[i] = current / 1000;
        }

        result.put("available", true);
        result.put("criticalPowerWatts", Math.round(criticalPower));
        result.put("wPrimeJoules", Math.round(wPrime));
        result.put("lowestBalanceJoules", Math.round(lowest));
        result.put("lowestAtSeconds", lowestAt);
        result.put("deepestDepletionJoules", Math.round(wPrime - lowest));
        result.put("deepestDepletionPercent", (wPrime - lowest) / wPrime * 100);
        result.put("workAboveCpJoules", Math.round(workAbove));
        result.put("graph", balanceGraph(activity, records, seconds, balance, points));
        return result;
    }

    /** The W′ balance (kJ) as graph data in the same shape as {@link RideGraph}'s, for the same drawing code. */
    private static Map<String, Object> balanceGraph(FitActivity activity, List<FitRecord> records, double[] seconds,
                                                    Double[] balance, int points) {
        double total = Math.max(seconds[seconds.length - 1], 1);
        int count = RideGraph.pointCount(points, records.size());
        int[] bucket = RideGraph.buckets(seconds, 0, total, count);
        List<Double> values = RideGraph.bucketAverages(balance, seconds, bucket, count, 2);
        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;
        double sum = 0;
        for (Double value : balance) {
            min = Math.min(min, value);
            max = Math.max(max, value);
            sum += value;
        }
        Map<String, Object> series = new LinkedHashMap<>();
        series.put("key", "wbal");
        series.put("unit", "kJ");
        series.put("digits", 1);
        series.put("average", sum / balance.length);
        series.put("max", max);
        series.put("min", min);
        series.put("shownMin", min);
        series.put("shownMax", max);
        series.put("values", values);
        return RideGraph.graph(total, 0, total, RideGraph.pointTimes(0, total, count),
                RideGraph.lapStarts(activity, records.get(0).timestamp(), 0, total), List.of(series));
    }

    // ---------- Best power per lap ----------

    /**
     * The best average power for each of {@link #BEST_POWER_SECONDS} in the whole ride and in each
     * lap (a duration longer than the lap is left out): {@code {"durations": [...], "columns":
     * [{"label", "lap", "watts": {"5": 812, ...}}, ...]}}.
     */
    private static Map<String, Object> bestPowerPerLap(FitActivity activity, RideSummary ride) {
        List<Map<String, Object>> columns = new ArrayList<>();
        columns.add(column("Whole ride", null, ride.bestPower()));
        List<RideLaps.LapPart> laps = RideLaps.parts(activity);
        if (laps.size() > 1) { // with one lap it is the same as the whole ride
            for (RideLaps.LapPart lap : laps) {
                columns.add(column("Lap " + lap.number(), lap.number(), BestPowerNumbers.bestPowerCurve(lap.part())));
            }
        }
        List<Integer> durations = new ArrayList<>();
        for (int seconds : BEST_POWER_SECONDS) {
            if (ride.bestPower().containsKey(seconds)) {
                durations.add(seconds);
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("durations", durations);
        result.put("columns", columns);
        return result;
    }

    private static Map<String, Object> column(String label, Integer lap, Map<Integer, Double> curve) {
        Map<String, Object> watts = new TreeMap<>();
        for (int seconds : BEST_POWER_SECONDS) {
            Double value = curve.get(seconds);
            if (value != null) {
                watts.put(String.valueOf(seconds), value);
            }
        }
        Map<String, Object> column = new LinkedHashMap<>();
        column.put("label", label);
        column.put("lap", lap);
        column.put("watts", watts);
        return column;
    }
}
