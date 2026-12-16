package Application;

import Equipment.Chain;
import Equipment.EquipmentStore;

import java.io.IOException;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The equipment page (the athlete's chains and how far each waxed one was ridden since its last waxing)
 * and the equipment of a single ride.
 */
public final class EquipmentView {
    private EquipmentView() {
    }

    /**
     * {@code {"chains": [...]}}: each chain with its {@code sinceWax}, see {@link #sinceWax}.
     *
     * @param rides all rides of the athlete
     * @param zone  the viewer's time zone, which decides when the day of waxing starts
     */
    public static Map<String, Object> of(EquipmentStore equipment, List<RideSummary> rides, ZoneId zone)
            throws IOException {
        List<Map<String, Object>> chainMaps = new ArrayList<>();
        for (Chain chain : equipment.chains()) {
            Map<String, Object> map = chain.toMap();
            map.put("sinceWax", sinceWax(chain, equipment, rides, zone));
            chainMaps.add(map);
        }
        return Map.of("chains", chainMaps);
    }

    /**
     * What can be chosen for one ride, and what is: {@code {"choice", "automatic", "chains": [{id, name}]}}.
     * {@code choice} is a chain's id, "none" or "auto"; {@code automatic} is the name of the chain that was
     * in use when the ride started, which "auto" stands for (null when there was none).
     */
    public static Map<String, Object> ofRide(EquipmentStore equipment, RideSummary ride) throws IOException {
        List<Map<String, Object>> chainMaps = new ArrayList<>();
        for (Chain chain : equipment.chains()) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("id", chain.id());
            map.put("name", chain.name());
            chainMaps.add(map);
        }
        Chain automatic = equipment.automaticChainOf(ride.id());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("choice", equipment.rideChainChoice(ride.id()));
        result.put("automatic", automatic == null ? null : automatic.name());
        result.put("chains", chainMaps);
        return result;
    }

    /**
     * {@code {"km", "rides"}} of the rides from the day of last waxing (that day included) until now that
     * were ridden with the chain: the one chosen for the ride, otherwise the one in use when it started.
     * Null for a chain that is not waxed.
     */
    private static Map<String, Object> sinceWax(Chain chain, EquipmentStore equipment, List<RideSummary> rides,
                                                ZoneId zone) throws IOException {
        if (!chain.waxed()) {
            return null;
        }
        long waxed = chain.lastWaxed().atStartOfDay(zone).toInstant().toEpochMilli();
        double km = 0;
        int count = 0;
        for (RideSummary ride : rides) {
            if (ride.start() != null && ride.start() >= waxed && chain.equals(equipment.chainOf(ride.start()))) {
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
