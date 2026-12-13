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
     * @param zonesThreshold whether the training zones are based on Critical Power or FTP (setting)
     * @param thresholdDays FTP, Critical Power and the zones only use the last this many days of the period
     *                      (setting; 0 = the whole period), so they can follow current form instead of old bests
     */
    public static Map<String, Object> build(List<RideSummary> rides, RidePeriod period, ZoneId zone, Instant now,
                                            Threshold threshold, Threshold zonesThreshold, int thresholdDays) {
        List<RideSummary> inPeriod = rides.stream().filter(ride -> period.contains(ride, zone, now)).toList();
        Map<Integer, Best> periodBests = bests(inPeriod);
        RidePeriod thresholdWindow = thresholdDays > 0 ? period.limitedTo(thresholdDays) : period;
        Map<Integer, Best> thresholdBests = thresholdWindow.equals(period) ? periodBests
                : bests(rides.stream().filter(ride -> thresholdWindow.contains(ride, zone, now)).toList());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("period", period.toMap());
        result.put("totals", RideTotals.of(inPeriod));
        // The rides FTP, CP and the zones are worked out from: at most the last 90 days of the period.
        result.put("thresholdWindow", thresholdWindow.toMap());
        result.put("threshold", threshold == Threshold.CP ? criticalPower(thresholdBests) : estimatedFtp(thresholdBests));
        result.put("zones", zones(thresholdBests, zonesThreshold));
        result.put("bests", bestRows(periodBests, bests(rides)));
        // Today's CTL, ATL and TSB with their trend over the last week; not tied to the chosen period.
        result.put("trainingLoad", TrainingLoad.today(rides, zone, now));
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
     * {@code {"kind": "CP", "method": "envelope", "watts", "available", "wPrimeJoules", "anaerobicWindow",
     * "aerobicWindow", "cpSeconds", "wPrimeSeconds"}}: the two-parameter model fitted with
     * GoldenCheetah's envelope method to the best efforts of the period (see {@link cp#fit}). The
     * windows are [from, to] in seconds; cpSeconds / wPrimeSeconds are the efforts the curve touches.
     */
    private static Map<String, Object> criticalPower(Map<Integer, Best> bests) {
        cp.Fit fit = cp.fit(bestPowers(bests));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("kind", "CP");
        result.put("method", "envelope");
        result.put("available", fit != null);
        result.put("watts", fit == null ? null : Math.round(fit.criticalPower()));
        result.put("wPrimeJoules", fit == null ? null : Math.round(fit.wPrime()));
        result.put("anaerobicWindow", List.of(cp.ANAEROBIC_FROM_SECONDS, cp.ANAEROBIC_TO_SECONDS));
        result.put("aerobicWindow", List.of(cp.AEROBIC_FROM_SECONDS, cp.AEROBIC_TO_SECONDS));
        result.put("cpSeconds", fit == null ? null : fit.cpSeconds());
        result.put("wPrimeSeconds", fit == null ? null : fit.wPrimeSeconds());
        return result;
    }

    /** Just the watts of each best, by duration in seconds. */
    private static Map<Integer, Double> bestPowers(Map<Integer, Best> bests) {
        Map<Integer, Double> powers = new TreeMap<>();
        bests.forEach((seconds, best) -> powers.put(seconds, best.watts()));
        return powers;
    }

    /**
     * The training zones and the sweet spot, worked out from the period's FTP or Critical Power:
     * {@code {"basedOn": "FTP"|"CP", "available", "thresholdWatts", "zones": [...], "sweetSpot": {...}}}.
     * Each zone is {@code {"number", "name", "fromPercent", "toPercent", "fromWatts", "toWatts", "openEnded"}}.
     * {@code available} is false (zones empty) when the period has no effort to base the threshold on.
     */
    private static Map<String, Object> zones(Map<Integer, Best> bests, Threshold basedOn) {
        Double threshold = basedOn == Threshold.CP ? criticalPowerWatts(bests) : ftpWatts(bests);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("basedOn", basedOn.name());
        result.put("available", threshold != null);
        result.put("thresholdWatts", threshold == null ? null : Math.round(threshold));
        List<Map<String, Object>> zones = new ArrayList<>();
        if (threshold != null) {
            for (ftp.Zone zone : ftp.zones(threshold)) {
                zones.add(zoneMap(zone));
            }
        }
        result.put("zones", zones);
        result.put("sweetSpot", threshold == null ? null : zoneMap(ftp.sweetSpot(threshold)));
        return result;
    }

    private static Map<String, Object> zoneMap(ftp.Zone zone) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("number", zone.number());
        map.put("name", zone.name());
        map.put("fromPercent", Math.round(zone.fromShare() * 100));
        map.put("toPercent", zone.openEnded() ? null : Math.round(zone.toShare() * 100));
        map.put("fromWatts", Math.round(zone.fromWatts()));
        map.put("toWatts", zone.openEnded() ? null : Math.round(zone.toWatts()));
        map.put("openEnded", zone.openEnded());
        return map;
    }

    /** Estimated FTP (95% of the best 20 min), or null without a 20 min effort. */
    private static Double ftpWatts(Map<Integer, Best> bests) {
        Best twenty = bests.get(ftp.TEST_SECONDS);
        return twenty == null ? null : ftp.estimate(twenty.watts());
    }

    /** Critical Power fitted to the period's efforts (see {@link cp#fit}), or null when it cannot be fitted. */
    private static Double criticalPowerWatts(Map<Integer, Best> bests) {
        cp.Fit fit = cp.fit(bestPowers(bests));
        return fit == null ? null : fit.criticalPower();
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
