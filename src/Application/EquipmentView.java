package Application;

import Equipment.Bike;
import Equipment.Chain;
import Equipment.EquipmentStore;

import java.io.IOException;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The equipment page (the athlete's bikes, each with its chains, their total km and how far each waxed one was
 * ridden since its last waxing, and whether rides are indoor or outdoor by default) and the equipment of a
 * single ride.
 */
public final class EquipmentView {
    private EquipmentView() {
    }

    /**
     * {@code {"bikes": [{id, name, inUse, periods, "chains": [...]}], "indoorOutdoor": {"standard": "indoor"|"outdoor"}}}:
     * each bike with the chains that belong to it, and each chain with
     * <ul>
     *   <li>{@code ridden}: {@code {"km", "rides"}} of the rides with it since its km were stated (kmSince);</li>
     *   <li>{@code totalKm}: the stated km plus those, the distance on the chain now;</li>
     *   <li>{@code sinceWax}: {@code {"km", "rides"}} of the rides with it from the day of its last waxing (that
     *   day included), or null for a chain that is not waxed.</li>
     * </ul>
     * A ride counts for the chain chosen for it, otherwise for the one in use on the ride's bike when it started.
     *
     * @param rides all rides of the athlete
     * @param zone  the viewer's time zone, which decides when the day of waxing starts
     */
    public static Map<String, Object> of(EquipmentStore equipment, List<RideSummary> rides, ZoneId zone)
            throws IOException {
        List<Map<String, Object>> bikeMaps = new ArrayList<>();
        for (Bike bike : equipment.bikes()) {
            List<Map<String, Object>> chainMaps = new ArrayList<>();
            for (Chain chain : equipment.chainsOf(bike)) {
                chainMaps.add(chainMap(chain, equipment, rides, zone));
            }
            Map<String, Object> map = bike.toMap();
            map.put("chains", chainMaps);
            bikeMaps.add(map);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("bikes", bikeMaps);
        result.put("indoorOutdoor", Map.of("standard", equipment.indoorOutdoorStandard()));
        return result;
    }

    private static Map<String, Object> chainMap(Chain chain, EquipmentStore equipment, List<RideSummary> rides,
                                                ZoneId zone) throws IOException {
        Map<String, Object> ridden = ridden(chain, equipment, rides, chain.kmSince());
        Map<String, Object> map = chain.toMap();
        map.put("ridden", ridden);
        map.put("totalKm", chain.km() + (double) ridden.get("km"));
        map.put("sinceWax", chain.waxed()
                ? ridden(chain, equipment, rides, chain.lastWaxed().atStartOfDay(zone).toInstant().toEpochMilli())
                : null);
        return map;
    }

    /**
     * What can be chosen for one ride, and what is:
     * <ul>
     *   <li>{@code bike}: {@code {"choice", "automatic", "name", "bikes": [{id, name}]}}, where {@code choice} is a
     *   bike's id or "auto", {@code automatic} the name of the bike that was in use when the ride started, which
     *   "auto" stands for, and {@code name} that of the ride's bike (both null when there is none);</li>
     *   <li>{@code chain}: {@code {"choice", "automatic", "chains": [{id, name}]}}, where {@code choice} is a chain's
     *   id, "none" or "auto", {@code automatic} the name of the chain in use on the ride's bike when the ride
     *   started (null for none), and {@code chains} only those of the ride's bike;</li>
     *   <li>{@code indoorOutdoor}: {@code {"choice", "automatic"}}, where {@code choice} is "indoor", "outdoor" or
     *   "auto", and {@code automatic} the standard when the ride started.</li>
     * </ul>
     */
    public static Map<String, Object> ofRide(EquipmentStore equipment, RideSummary ride) throws IOException {
        Bike ridden = equipment.bikeOf(ride.id());
        Bike automaticBike = equipment.automaticBikeOf(ride.id());
        List<Map<String, Object>> bikeOptions = new ArrayList<>();
        for (Bike option : equipment.bikes()) {
            bikeOptions.add(option(option.id(), option.name()));
        }
        Map<String, Object> bike = new LinkedHashMap<>();
        bike.put("choice", equipment.rideBikeChoice(ride.id()));
        bike.put("automatic", automaticBike == null ? null : automaticBike.name());
        bike.put("name", ridden == null ? null : ridden.name());
        bike.put("bikes", bikeOptions);

        Chain automaticChain = equipment.automaticChainOf(ride.id());
        List<Map<String, Object>> chainOptions = new ArrayList<>();
        for (Chain option : ridden == null ? List.<Chain>of() : equipment.chainsOf(ridden)) {
            chainOptions.add(option(option.id(), option.name()));
        }
        Map<String, Object> chain = new LinkedHashMap<>();
        chain.put("choice", equipment.rideChainChoice(ride.id()));
        chain.put("automatic", automaticChain == null ? null : automaticChain.name());
        chain.put("chains", chainOptions);

        Map<String, Object> indoorOutdoor = new LinkedHashMap<>();
        indoorOutdoor.put("choice", equipment.rideIndoorOutdoorChoice(ride.id()));
        indoorOutdoor.put("automatic", equipment.automaticIndoorOutdoorOf(ride.id()));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("bike", bike);
        result.put("chain", chain);
        result.put("indoorOutdoor", indoorOutdoor);
        return result;
    }

    private static Map<String, Object> option(String id, String name) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", id);
        map.put("name", name);
        return map;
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
