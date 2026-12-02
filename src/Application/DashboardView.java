package Application;

import CP.cp;
import Ftp.ftp;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** The dashboard's numbers for one period: totals, best power per duration and the best ever. */
public final class DashboardView {

    /** The best power for one duration and the ride it came from. */
    private record Best(double watts, RideSummary ride) {
        Map<String, Object> toMap() {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("watts", watts);
            map.put("rideId", ride.id());
            map.put("rideStart", ride.start());
            return map;
        }
    }

    private DashboardView() {
    }

    /**
     * Everything the dashboard shows for {@code period}.
     *
     * @param rides all rides of the athlete
     * @param threshold whether to show Critical Power or estimated FTP (the athlete's setting)
     */
    public static Map<String, Object> build(List<RideSummary> rides, RidePeriod period, ZoneId zone, Instant now,
                                            Threshold threshold) {
        List<RideSummary> inPeriod = rides.stream().filter(ride -> period.contains(ride, zone, now)).toList();
        Map<Integer, Best> periodBests = bests(inPeriod);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("period", period.toMap());
        result.put("totals", RideTotals.of(inPeriod));
        result.put("threshold", threshold == Threshold.CP ? criticalPower(periodBests) : estimatedFtp(periodBests));
        result.put("bests", bestRows(periodBests, bests(rides)));
        result.put("rideCount", rides.size());
        result.put("ridesWithPower", RideTotals.countWithPower(rides));
        return result;
    }

    /** One row per duration any ride is long enough for: the period's best next to the best ever. */
    private static List<Map<String, Object>> bestRows(Map<Integer, Best> periodBests, Map<Integer, Best> everBests) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (int seconds : BestPowerNumbers.intervalsSeconds()) {
            Best ever = everBests.get(seconds);
            if (ever == null) {
                continue; // no ride is long enough for this duration
            }
            Best best = periodBests.get(seconds);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("seconds", seconds);
            row.put("best", best == null ? null : best.toMap());
            row.put("bestEver", ever.toMap());
            row.put("percentOfBestEver", best == null ? null : Math.round(best.watts() / ever.watts() * 100));
            row.put("isBestEver", best != null && best.ride().id() == ever.ride().id());
            rows.add(row);
        }
        return rows;
    }

    /**
     * {@code {"kind": "FTP", "watts", "available", "factor", "fromSeconds"}}: 95% of the best 20 min
     * (see {@link ftp#estimate}). {@code available} is false (and watts null) when no ride in the
     * period has a 20 min effort.
     */
    private static Map<String, Object> estimatedFtp(Map<Integer, Best> bests) {
        Best twenty = bests.get(ftp.TEST_SECONDS);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("kind", "FTP");
        result.put("available", twenty != null);
        result.put("watts", twenty == null ? null : Math.round(ftp.estimate(twenty.watts())));
        result.put("factor", ftp.FTP_FACTOR);
        result.put("fromSeconds", ftp.TEST_SECONDS);
        return result;
    }

    /**
     * {@code {"kind": "CP", "watts", "available", "wPrimeJoules", "fromSeconds": [180, 1200]}}: the
     * two-parameter model fitted to the best 3 and 20 min of the period (see {@link cp#calcCP}).
     */
    private static Map<String, Object> criticalPower(Map<Integer, Best> bests) {
        Best three = bests.get(cp.SHORT_EFFORT_SECONDS);
        Best twenty = bests.get(cp.LONG_EFFORT_SECONDS);
        Long watts = null;
        Long wPrime = null;
        if (three != null && twenty != null && three.watts() > twenty.watts()) {
            cp model = new cp();
            double criticalPower = model.calcCP(twenty.watts(), three.watts(), 0);
            watts = Math.round(criticalPower);
            wPrime = Math.round(model.calcWPrime(criticalPower, three.watts(), cp.SHORT_EFFORT_SECONDS));
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("kind", "CP");
        result.put("available", watts != null);
        result.put("watts", watts);
        result.put("wPrimeJoules", wPrime);
        result.put("fromSeconds", List.of(cp.SHORT_EFFORT_SECONDS, cp.LONG_EFFORT_SECONDS));
        return result;
    }

    /** For every duration, the highest best power among {@code rides} and which ride it is from. */
    private static Map<Integer, Best> bests(List<RideSummary> rides) {
        Map<Integer, Best> bests = new TreeMap<>();
        for (RideSummary ride : rides) {
            for (Map.Entry<Integer, Double> entry : ride.bestPower().entrySet()) {
                Best current = bests.get(entry.getKey());
                if (current == null || entry.getValue() > current.watts()) {
                    bests.put(entry.getKey(), new Best(entry.getValue(), ride));
                }
            }
        }
        return bests;
    }
}
