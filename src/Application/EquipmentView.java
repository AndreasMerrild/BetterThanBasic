package Application;

import Equipment.Bike;
import Equipment.BikePart;
import Equipment.Chain;
import Equipment.EquipmentStore;
import Equipment.Tyre;
import Equipment.Wheel;

import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The equipment page (the athlete's bikes, each with its chains, wheelsets and tyres, their total km and how far each
 * waxed chain was ridden since its last waxing, and whether rides are indoor or outdoor by default), what is in
 * use now, and the equipment of a single ride.
 */
public final class EquipmentView {
    private EquipmentView() {
    }

    /** Which part of a kind (chain, wheelset, tyres) a ride was ridden with, in some version of the equipment. */
    @FunctionalInterface
    private interface PartOfRide {
        BikePart<?> at(long rideStart) throws IOException;
    }

    /** Whether a ride with a part counts towards a sum, by its start (epoch ms). */
    @FunctionalInterface
    private interface RideFilter {
        boolean counts(long rideStart) throws IOException;
    }

    /**
     * {@code {"bikes": [{id, name, inUse, periods, "chains": [...], "wheels": [...], "tyres": [...]}],
     * "indoorOutdoor": {"standard": "indoor"|"outdoor"}}}: each bike with the parts that belong to it, each with
     * <ul>
     *   <li>{@code ridden}: {@code {"km", "rides"}} of the rides with it that are not in the km the athlete stated:
     *   those since then (kmSince), and older ones chosen for it later, see {@link EquipmentStore#inStatedKm};</li>
     *   <li>{@code totalKm}: the stated km plus those, the distance on it now;</li>
     *   <li>wheelsets and tyres leave out indoor rides, see {@link EquipmentStore#countsForWheels};</li>
     *   <li>for a chain also {@code sinceWax}: {@code {"km", "rides"}} of the rides with it from the day of its
     *   last waxing (that day included), or null for a chain that is not waxed;</li>
     *   <li>for a wheelset also {@code tyre}: the id of the tyres on it, or null;</li>
     *   <li>for tyres also {@code wheel}: the name of the wheelset they are on, or null, and {@code sealantDays}: how
     *   many days ago the sealant was put in (0 = today), or null for tyres that are not tubeless.</li>
     * </ul>
     * A ride counts for the part chosen for it, otherwise for the one in use on the ride's bike when it started.
     *
     * @param rides all rides of the athlete
     * @param today the viewer's date
     * @param zone  the viewer's time zone, which decides when the day of waxing starts
     */
    public static Map<String, Object> of(EquipmentStore equipment, List<RideSummary> rides, LocalDate today,
                                         ZoneId zone) throws IOException {
        List<Map<String, Object>> bikeMaps = new ArrayList<>();
        for (Bike bike : equipment.bikes()) {
            List<Map<String, Object>> chainMaps = new ArrayList<>();
            for (Chain chain : equipment.chainsOf(bike)) {
                Map<String, Object> map = partMap(chain, equipment, equipment::chainOf, rides);
                map.put("sinceWax", sinceWax(chain, equipment, rides, zone));
                chainMaps.add(map);
            }
            List<Map<String, Object>> wheelMaps = new ArrayList<>();
            for (Wheel wheel : equipment.wheelsOf(bike)) {
                wheelMaps.add(partMap(wheel, equipment, equipment::wheelCountedFor, rides)); // not the indoor rides
            }
            List<Map<String, Object>> tyreMaps = new ArrayList<>();
            for (Tyre tyre : equipment.tyresOf(bike)) {
                Map<String, Object> map = partMap(tyre, equipment, equipment::tyreCountedFor, rides);
                map.put("wheel", nameOf(equipment.wheelWith(tyre)));
                map.put("sealantDays", daysSince(tyre.sealantDate(), today));
                tyreMaps.add(map);
            }
            Map<String, Object> map = bike.toMap();
            map.put("chains", chainMaps);
            map.put("wheels", wheelMaps);
            map.put("tyres", tyreMaps);
            bikeMaps.add(map);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("bikes", bikeMaps);
        result.put("indoorOutdoor", Map.of("standard", equipment.indoorOutdoorStandard()));
        return result;
    }

    /**
     * What is in use now, for the card on the home page: {@code {"bike": name, "chain": {"name", "totalKm",
     * "sinceWax": {"km", "rides", "days"}}, "wheel": {"name", "totalKm"}, "tyre": {"name", "totalKm",
     * "sealantDays"}}}, with the chain, wheelset and tyres in use on that bike. Each is null when none is in use, and
     * {@code sinceWax} is null for a chain that is not waxed; {@code days} is how many days ago it was waxed (0 =
     * today). The km are the same as in {@link #of}.
     *
     * @param today the viewer's date
     * @param zone  the viewer's time zone, which decides when the day of waxing starts
     */
    public static Map<String, Object> inUse(EquipmentStore equipment, List<RideSummary> rides, LocalDate today,
                                            ZoneId zone) throws IOException {
        Bike bike = equipment.bikes().stream().filter(Bike::inUse).findFirst().orElse(null);
        Map<String, Object> chainMap = null;
        Map<String, Object> wheelMap = null;
        Map<String, Object> tyreMap = null;
        if (bike != null) {
            Chain chain = equipment.chainsOf(bike).stream().filter(Chain::inUse).findFirst().orElse(null);
            if (chain != null) {
                Map<String, Object> sinceWax = sinceWax(chain, equipment, rides, zone);
                if (sinceWax != null) {
                    sinceWax.put("days", daysSince(chain.lastWaxed(), today));
                }
                chainMap = nameAndKm(chain, equipment, equipment::chainOf, rides);
                chainMap.put("sinceWax", sinceWax);
            }
            Wheel wheel = equipment.wheelsOf(bike).stream().filter(Wheel::inUse).findFirst().orElse(null);
            if (wheel != null) {
                wheelMap = nameAndKm(wheel, equipment, equipment::wheelCountedFor, rides); // not the indoor rides
            }
            Tyre tyre = equipment.tyresOf(bike).stream().filter(Tyre::inUse).findFirst().orElse(null);
            if (tyre != null) {
                tyreMap = nameAndKm(tyre, equipment, equipment::tyreCountedFor, rides);
                tyreMap.put("sealantDays", daysSince(tyre.sealantDate(), today));
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("bike", bike == null ? null : bike.name());
        result.put("chain", chainMap);
        result.put("wheel", wheelMap);
        result.put("tyre", tyreMap);
        return result;
    }

    /** How many days before {@code today} the date was (0 = today); null when there is no date. */
    private static Long daysSince(LocalDate date, LocalDate today) {
        return date == null ? null : Math.max(0, ChronoUnit.DAYS.between(date, today));
    }

    /** The name of a part; null when there is no part. */
    private static String nameOf(BikePart<?> part) {
        return part == null ? null : part.name();
    }

    private static Map<String, Object> nameAndKm(BikePart<?> part, EquipmentStore equipment, PartOfRide partOf,
                                                 List<RideSummary> rides) throws IOException {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("name", part.name());
        map.put("totalKm", partMap(part, equipment, partOf, rides).get("totalKm"));
        return map;
    }

    /** {@code {"km", "rides"}} with the chain from the day of its last waxing on; null when it is not waxed. */
    private static Map<String, Object> sinceWax(Chain chain, EquipmentStore equipment, List<RideSummary> rides,
                                                ZoneId zone) throws IOException {
        if (!chain.waxed()) {
            return null;
        }
        long waxed = chain.lastWaxed().atStartOfDay(zone).toInstant().toEpochMilli();
        return ridden(chain, equipment::chainOf, rides, start -> start >= waxed);
    }

    /** The part with its {@code ridden} and {@code totalKm}. */
    private static Map<String, Object> partMap(BikePart<?> part, EquipmentStore equipment, PartOfRide partOf,
                                               List<RideSummary> rides) throws IOException {
        Map<String, Object> ridden = ridden(part, partOf, rides, start -> !equipment.inStatedKm(part, start));
        Map<String, Object> map = part.toMap();
        map.put("ridden", ridden);
        map.put("totalKm", part.km() + (double) ridden.get("km"));
        return map;
    }

    /**
     * What can be chosen for one ride, and what is:
     * <ul>
     *   <li>{@code bike}: {@code {"choice", "automatic", "name", "bikes": [{id, name}]}}, where {@code choice} is a
     *   bike's id or "auto", {@code automatic} the name of the bike that was in use when the ride started, which
     *   "auto" stands for, and {@code name} that of the ride's bike (both null when there is none);</li>
     *   <li>{@code chain}, {@code wheel} and {@code tyre}: {@code {"choice", "automatic", "chains"|"wheels"|"tyres":
     *   [{id, name}]}}, where {@code choice} is the id of a chain (wheelset, set of tyres), "none" or "auto",
     *   {@code automatic} the name of the one in use on the ride's bike when the ride started (null for none), and
     *   the list only those of the ride's bike;
     *   the wheelset and tyres also have {@code counts}: false for an indoor ride, whose km do not count for them</li>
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

        Map<String, Object> indoorOutdoor = new LinkedHashMap<>();
        indoorOutdoor.put("choice", equipment.rideIndoorOutdoorChoice(ride.id()));
        indoorOutdoor.put("automatic", equipment.automaticIndoorOutdoorOf(ride.id()));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("bike", bike);
        result.put("chain", partChoice("chains", equipment.rideChainChoice(ride.id()),
                equipment.automaticChainOf(ride.id()), ridden == null ? List.of() : equipment.chainsOf(ridden)));
        Map<String, Object> wheel = partChoice("wheels", equipment.rideWheelChoice(ride.id()),
                equipment.automaticWheelOf(ride.id()), ridden == null ? List.of() : equipment.wheelsOf(ridden));
        wheel.put("counts", equipment.countsForWheels(ride.id()));
        result.put("wheel", wheel);
        Map<String, Object> tyre = partChoice("tyres", equipment.rideTyreChoice(ride.id()),
                equipment.automaticTyreOf(ride.id()), ridden == null ? List.of() : equipment.tyresOf(ridden));
        tyre.put("counts", equipment.countsForWheels(ride.id()));
        result.put("tyre", tyre);
        result.put("indoorOutdoor", indoorOutdoor);
        return result;
    }

    private static Map<String, Object> partChoice(String listName, String choice, BikePart<?> automatic,
                                                  List<? extends BikePart<?>> options) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("choice", choice);
        map.put("automatic", nameOf(automatic));
        map.put(listName, options.stream().map(option -> option(option.id(), option.name())).toList());
        return map;
    }

    /**
     * What deleting this bike would do, for the athlete to confirm first: {@code {"kind": "bike", "name", "inUse",
     * "chains": [names], "wheels": [names], "tyres": [names] (its parts, deleted with it), "rides",
     * "afterwards": [{"name", "rides"}]}}, where {@code rides} is how many rides were on it, and {@code afterwards} which bike those rides are on after
     * the deletion ({@code name} null for none), as rides chosen to be on it go back to the bike in use then.
     */
    public static Map<String, Object> bikeDeletion(EquipmentStore equipment, String id, List<RideSummary> rides)
            throws IOException {
        EquipmentStore after = equipment.withoutBike(id);
        Bike bike = equipment.bikes().stream().filter(candidate -> candidate.id().equals(id)).findFirst().orElseThrow();
        Map<String, Integer> afterwards = new LinkedHashMap<>();
        int count = 0;
        for (RideSummary ride : rides) {
            if (ride.start() != null && bike.equals(equipment.bikeOf(ride.start()))) {
                count++;
                Bike other = after.bikeOf(ride.start());
                afterwards.merge(other == null ? null : other.name(), 1, Integer::sum);
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("kind", "bike");
        result.put("name", bike.name());
        result.put("inUse", bike.inUse());
        result.put("chains", equipment.chainsOf(bike).stream().map(Chain::name).toList());
        result.put("wheels", equipment.wheelsOf(bike).stream().map(Wheel::name).toList());
        result.put("tyres", equipment.tyresOf(bike).stream().map(Tyre::name).toList());
        result.put("rides", count);
        result.put("afterwards", counts(afterwards));
        return result;
    }

    /**
     * What deleting this chain would do, for the athlete to confirm first: {@code {"kind": "chain", "name", "bike"
     * (the name of its bike), "inUse", "totalKm", "rides", "afterwards": [{"name", "rides"}]}}, where {@code rides}
     * is how many rides counted for it, and {@code afterwards} which chain those rides count for after the
     * deletion ({@code name} null for none).
     */
    public static Map<String, Object> chainDeletion(EquipmentStore equipment, String id, List<RideSummary> rides)
            throws IOException {
        EquipmentStore after = equipment.withoutChain(id);
        Chain chain = equipment.chains().stream().filter(candidate -> candidate.id().equals(id)).findFirst().orElseThrow();
        return partDeletion("chain", chain, equipment, equipment::chainOf, after::chainOf, rides);
    }

    /**
     * What deleting this wheelset would do, like {@link #chainDeletion}, with {@code "kind": "wheelset"} and
     * {@code "tyre"}: the name of the tyres on it, which stay (null for none); only outdoor rides counted for it.
     */
    public static Map<String, Object> wheelDeletion(EquipmentStore equipment, String id, List<RideSummary> rides)
            throws IOException {
        EquipmentStore after = equipment.withoutWheel(id);
        Wheel wheel = equipment.wheels().stream().filter(candidate -> candidate.id().equals(id)).findFirst().orElseThrow();
        Map<String, Object> result = partDeletion("wheelset", wheel, equipment, equipment::wheelCountedFor,
                after::wheelCountedFor, rides);
        result.put("tyre", equipment.tyres().stream().filter(tyre -> tyre.id().equals(wheel.tyre())).map(Tyre::name)
                .findFirst().orElse(null));
        return result;
    }

    /**
     * What deleting this set of tyres would do, like {@link #chainDeletion}, with {@code "kind": "set of tyres"} and
     * {@code "wheel"}: the name of the wheelset it is on, which stays (null for none); only outdoor rides counted.
     */
    public static Map<String, Object> tyreDeletion(EquipmentStore equipment, String id, List<RideSummary> rides)
            throws IOException {
        EquipmentStore after = equipment.withoutTyre(id);
        Tyre tyre = equipment.tyres().stream().filter(candidate -> candidate.id().equals(id)).findFirst().orElseThrow();
        Map<String, Object> result = partDeletion("set of tyres", tyre, equipment, equipment::tyreCountedFor,
                after::tyreCountedFor, rides);
        result.put("wheel", nameOf(equipment.wheelWith(tyre)));
        return result;
    }

    private static Map<String, Object> partDeletion(String kind, BikePart<?> part, EquipmentStore equipment,
                                                    PartOfRide before, PartOfRide after, List<RideSummary> rides)
            throws IOException {
        Map<String, Integer> afterwards = new LinkedHashMap<>();
        int count = 0;
        for (RideSummary ride : rides) {
            if (ride.start() != null && part.equals(before.at(ride.start()))) {
                count++;
                BikePart<?> other = after.at(ride.start());
                afterwards.merge(other == null ? null : other.name(), 1, Integer::sum);
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("kind", kind);
        result.put("name", part.name());
        result.put("bike", equipment.bikes().stream().filter(bike -> bike.id().equals(part.bike()))
                .map(Bike::name).findFirst().orElse(null));
        result.put("inUse", part.inUse());
        result.put("totalKm", partMap(part, equipment, before, rides).get("totalKm"));
        result.put("rides", count);
        result.put("afterwards", counts(afterwards));
        return result;
    }

    /** [{"name", "rides"}] from name → number of rides. */
    private static List<Map<String, Object>> counts(Map<String, Integer> afterwards) {
        List<Map<String, Object>> list = new ArrayList<>();
        afterwards.forEach((name, count) -> {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("name", name);
            map.put("rides", count);
            list.add(map);
        });
        return list;
    }

    private static Map<String, Object> option(String id, String name) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", id);
        map.put("name", name);
        return map;
    }

    /** {@code {"km", "rides"}} of the rides ridden with the part that {@code filter} lets through. */
    private static Map<String, Object> ridden(BikePart<?> part, PartOfRide partOf, List<RideSummary> rides,
                                              RideFilter filter) throws IOException {
        double km = 0;
        int count = 0;
        for (RideSummary ride : rides) {
            if (ride.start() != null && filter.counts(ride.start()) && part.equals(partOf.at(ride.start()))) {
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
