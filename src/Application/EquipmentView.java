package Application;

import Equipment.Chain;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The equipment page: the athlete's chains and how far each waxed one was ridden since its last waxing. */
public final class EquipmentView {
    private EquipmentView() {
    }

    /**
     * {@code {"chains": [...]}}: each chain with its {@code sinceWax}, see {@link #sinceWax}.
     *
     * @param rides all rides of the athlete
     * @param zone  the viewer's time zone, which decides when the day of waxing starts
     */
    public static Map<String, Object> of(List<Chain> chains, List<RideSummary> rides, ZoneId zone) {
        List<Map<String, Object>> chainMaps = new ArrayList<>();
        for (Chain chain : chains) {
            Map<String, Object> map = chain.toMap();
            map.put("sinceWax", sinceWax(chain, rides, zone));
            chainMaps.add(map);
        }
        return Map.of("chains", chainMaps);
    }

    /**
     * {@code {"km", "rides"}} of the rides from the day of last waxing (that day included) until now that
     * started while the chain was in use; null for a chain that is not waxed.
     */
    private static Map<String, Object> sinceWax(Chain chain, List<RideSummary> rides, ZoneId zone) {
        if (!chain.waxed()) {
            return null;
        }
        long waxed = chain.lastWaxed().atStartOfDay(zone).toInstant().toEpochMilli();
        double km = 0;
        int count = 0;
        for (RideSummary ride : rides) {
            if (ride.start() != null && ride.start() >= waxed && chain.wasInUse(ride.start())) {
                km += ride.distanceKm();
                count++;
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("km", km);
        result.put("rides", count);
        return result;
    }
}
