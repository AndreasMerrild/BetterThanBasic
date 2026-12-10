package Application;

import CP.cp;
import Ftp.ftp;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The threshold power a ride's intensity factor and TSS are measured against: the athlete's FTP or
 * Critical Power (their zones setting) worked out from the best efforts of the rides in the
 * {@code days} up to and including that ride, so every ride is measured against the form of its time.
 * When those rides hold no effort to work it out from, the head unit's FTP stored in the ride is used.
 *
 * @param kind   FTP or CP
 * @param watts  rounded to whole watts, as shown
 * @param days   the look-back it was worked out from (0 = all earlier rides); null for the head unit's FTP
 */
public record RideThreshold(Threshold kind, long watts, Integer days) {

    public boolean isFromHeadUnit() {
        return days == null;
    }

    /** {@code {"kind": "FTP"|"CP", "watts", "days", "source": "rides"|"head unit"}} */
    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("kind", kind.name());
        map.put("watts", watts);
        map.put("days", days);
        map.put("source", isFromHeadUnit() ? "head unit" : "rides");
        return map;
    }

    /**
     * The threshold for {@code ride}; null when neither its window's rides nor its head unit give one.
     *
     * @param rides all the athlete's rides
     */
    public static RideThreshold of(RideSummary ride, List<RideSummary> rides, Threshold kind, int days) {
        Double watts = kind == Threshold.CP ? criticalPower(windowBests(ride, rides, days))
                : estimatedFtp(windowBests(ride, rides, days));
        if (watts != null && watts > 0) {
            return new RideThreshold(kind, Math.round(watts), days);
        }
        return ride.ftp() != null && ride.ftp() > 0 ? new RideThreshold(Threshold.FTP, ride.ftp(), null) : null;
    }

    /**
     * Every ride with its threshold, and its intensity factor and TSS measured against it.
     *
     * @param rides all the athlete's rides, oldest first
     */
    public static List<RideSummary> applyTo(List<RideSummary> rides, Threshold kind, int days) {
        return rides.stream().map(ride -> ride.withThreshold(of(ride, rides, kind, days))).toList();
    }

    /**
     * For every duration, the best power among the rides with power that start in the {@code days}
     * before {@code ride} up to its end (the ride itself included; 0 days = every earlier ride).
     */
    static Map<Integer, Double> windowBests(RideSummary ride, List<RideSummary> rides, int days) {
        Map<Integer, Double> bests = new TreeMap<>();
        if (ride.start() == null) {
            return bests;
        }
        long rideEnd = ride.start() + ride.durationSeconds() * 1000;
        long windowStart = days > 0 ? ride.start() - Duration.ofDays(days).toMillis() : Long.MIN_VALUE;
        for (RideSummary other : rides) {
            if (other.start() == null || other.start() < windowStart || other.start() > rideEnd || !other.hasPower()) {
                continue;
            }
            other.bestPower().forEach((seconds, watts) -> bests.merge(seconds, watts, Math::max));
        }
        return bests;
    }

    /** How many rides with power {@link #windowBests} looks at. */
    static int windowRideCount(RideSummary ride, List<RideSummary> rides, int days) {
        if (ride.start() == null) {
            return 0;
        }
        long rideEnd = ride.start() + ride.durationSeconds() * 1000;
        long windowStart = days > 0 ? ride.start() - Duration.ofDays(days).toMillis() : Long.MIN_VALUE;
        return (int) rides.stream().filter(other -> other.start() != null && other.start() >= windowStart
                && other.start() <= rideEnd && other.hasPower()).count();
    }

    /** 95% of the best 20 min (see {@link ftp#estimate}), or null without a 20 min effort. */
    private static Double estimatedFtp(Map<Integer, Double> bests) {
        Double twenty = bests.get(ftp.TEST_SECONDS);
        return twenty == null ? null : ftp.estimate(twenty);
    }

    /** Critical Power fitted to the efforts (see {@link cp#fit}), or null when it cannot be fitted. */
    private static Double criticalPower(Map<Integer, Double> bests) {
        cp.Fit fit = cp.fit(bests);
        return fit == null ? null : fit.criticalPower();
    }
}
