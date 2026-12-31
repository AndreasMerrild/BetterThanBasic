package Equipment;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One of the athlete's chains. It belongs to one bike; at most one chain of a bike is in use at a time. See
 * {@link BikePart} for the km and when it was in use; a chain can also be waxed.
 *
 * @param bike      the id of the bike it belongs to
 * @param km        the distance on the chain when the athlete stated it: the starting point, to which the
 *                  rides ridden with it since are added (see Application.EquipmentView)
 * @param kmSince   when the km were stated, in epoch ms
 * @param ridesInKm the rides chosen for it by hand before that, see {@link BikePart#ridesInKm()}
 * @param periods   when the chain was the one in use on its bike, oldest first
 * @param waxed     whether the chain is waxed
 * @param lastWaxed the day it was last waxed: always there for a waxed chain, null for any other
 */
public record Chain(String id, String bike, String name, double km, long kmSince, List<Long> ridesInKm,
                    List<Period> periods, boolean waxed, LocalDate lastWaxed) implements BikePart<Chain> {

    public Chain {
        ridesInKm = List.copyOf(ridesInKm);
        periods = List.copyOf(periods);
        BikePart.requireDateWhen(waxed, lastWaxed, "Choose the date the chain was last waxed",
                "Only a waxed chain has a date of last waxing");
    }

    @Override
    public Chain withKm(double newKm, long now, List<Long> newRidesInKm) {
        return new Chain(id, bike, name, newKm, now, newRidesInKm, periods, waxed, lastWaxed);
    }

    @Override
    public Chain withInUse(boolean nowInUse, long now) {
        return new Chain(id, bike, name, km, kmSince, ridesInKm, Period.changed(periods, nowInUse, now),
                waxed, lastWaxed);
    }

    Chain withWax(boolean nowWaxed, LocalDate newLastWaxed) {
        return new Chain(id, bike, name, km, kmSince, ridesInKm, periods, nowWaxed, newLastWaxed);
    }

    @Override
    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", id);
        map.put("bike", bike);
        map.put("name", name);
        map.put("km", km);
        map.put("kmSince", kmSince);
        map.put("ridesInKm", ridesInKm);
        map.put("inUse", inUse());
        map.put("periods", Period.toMaps(periods));
        map.put("waxed", waxed);
        map.put("lastWaxed", lastWaxed == null ? null : lastWaxed.toString());
        return map;
    }

    /**
     * Reads a chain saved by {@link #toMap()}; one saved before these were added has 0 km and is not waxed, and
     * belongs to {@code firstBike}. When its km were stated was not kept at first: then {@code savedAt}, when
     * the file was last saved, as the km cannot have been stated later than that.
     */
    static Chain fromMap(Map<?, ?> map, String firstBike, long savedAt) {
        String bike = map.get("bike") instanceof String saved ? saved : firstBike;
        long kmSince = map.get("kmSince") instanceof Double saved ? saved.longValue() : savedAt;
        double km = map.get("km") instanceof Double saved ? saved : 0;
        boolean waxed = Boolean.TRUE.equals(map.get("waxed"));
        LocalDate lastWaxed = map.get("lastWaxed") instanceof String date ? LocalDate.parse(date) : null;
        return new Chain((String) map.get("id"), bike, (String) map.get("name"), km, kmSince,
                BikePart.ridesInKm(map), periodsFromMap(map), waxed, lastWaxed);
    }

    /**
     * The saved periods. A chain saved before these were kept only says whether it is in use: when it
     * was put on is not known, so it counts as in use all along.
     */
    private static List<Period> periodsFromMap(Map<?, ?> map) {
        if (map.get("periods") instanceof List<?> saved) {
            return Period.fromMaps(saved);
        }
        return Boolean.TRUE.equals(map.get("inUse")) ? List.of(new Period(0, null)) : List.of();
    }
}
