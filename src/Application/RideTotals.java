package Application;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The totals of some rides, as shown for a calendar week or a dashboard period. */
public final class RideTotals {
    private RideTotals() {
    }

    /** Count, time, distance and TSS of the rides (TSS null when none of them has one). */
    public static Map<String, Object> of(List<RideSummary> rides) {
        long seconds = 0;
        double distance = 0;
        double tss = 0;
        boolean anyTss = false;
        for (RideSummary ride : rides) {
            seconds += ride.durationSeconds();
            distance += ride.distanceKm();
            if (ride.tss() != null) {
                tss += ride.tss();
                anyTss = true;
            }
        }
        Map<String, Object> totals = new LinkedHashMap<>();
        totals.put("rides", rides.size());
        totals.put("ridesWithPower", countWithPower(rides));
        totals.put("durationSeconds", seconds);
        totals.put("distanceKm", distance);
        totals.put("tss", anyTss ? tss : null);
        return totals;
    }

    /** How many of the rides have power data. */
    public static long countWithPower(List<RideSummary> rides) {
        return rides.stream().filter(RideSummary::hasPower).count();
    }
}
