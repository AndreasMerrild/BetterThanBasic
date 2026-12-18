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
 * The equipment page (the athlete's chains, their total km and how far each waxed one was ridden since its
 * last waxing, and whether rides are indoor or outdoor by default) and the equipment of a single ride.
 */
public final class EquipmentView {
    private EquipmentView() {
    }

    /**
     * {@code {"chains": [...], "indoorOutdoor": {"standard": "indoor"|"outdoor"}}}: each chain with
     * <ul>
     *   <li>{@code ridden}: {@code {"km", "rides"}} of the rides with it since its km were stated (kmSince);</li>
     *   <li>{@code totalKm}: the stated km plus those, the distance on the chain now;</li>
     *   <li>{@code sinceWax}: {@code {"km", "rides"}} of the rides with it from the day of its last waxing (that
     *   day included), or null for a chain that is not waxed.</li>
     * </ul>
     * A ride counts for the chain chosen for it, otherwise for the one in use when it started.
     *
     * @param rides all rides of the athlete
     * @param zone  the viewer's time zone, which decides when the day of waxing starts
     */
    public static Map<String, Object> of(EquipmentStore equipment, List<RideSummary> rides, ZoneId zone)
            throws IOException {
        List<Map<String, Object>> chainMaps = new ArrayList<>();
        for (Chain chain : equipment.chains()) {
            Map<String, Object> ridden = ridden(chain, equipment, rides, chain.kmSince());
            Map<String, Object> map = chain.toMap();
            map.put("ridden", ridden);
            map.put("totalKm", chain.km() + (double) ridden.get("km"));
            map.put("sinceWax", chain.waxed()
                    ? ridden(chain, equipment, rides, chain.lastWaxed().atStartOfDay(zone).toInstant().toEpochMilli())
                    : null);
            chainMaps.add(map);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("chains", chainMaps);
        result.put("indoorOutdoor", Map.of("standard", equipment.indoorOutdoorStandard()));
        return result;
    }

    /**
     * What can be chosen for one ride, and what is:
     * {@code {"choice", "automatic", "chains": [{id, name}], "indoorOutdoor": {"choice", "automatic"}}}.
     * For the chain {@code choice} is a chain's id, "none" or "auto"; {@code automatic} is the name of the
     * chain that was in use when the ride started, which "auto" stands for (null when there was none).
     * For indoor/outdoor {@code choice} is "indoor", "outdoor" or "auto", and {@code automatic} the standard
     * when the ride started.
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
        Map<String, Object> indoorOutdoor = new LinkedHashMap<>();
        indoorOutdoor.put("choice", equipment.rideIndoorOutdoorChoice(ride.id()));
        indoorOutdoor.put("automatic", equipment.automaticIndoorOutdoorOf(ride.id()));
        result.put("indoorOutdoor", indoorOutdoor);
        return result;
    }

    /** {@code {"km", "rides"}} of the rides ridden with the chain that started at or after {@code from} (epoch ms). */
    private static Map<String, Object> ridden(Chain chain, EquipmentStore equipment, List<RideSummary> rides,
                                              long from) throws IOException {
        double km = 0;
        int count = 0;
        for (RideSummary ride : rides) {
            if (ride.start() != null && ride.start() >= from && chain.equals(equipment.chainOf(ride.start()))) {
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
