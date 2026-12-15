package Equipment;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One of the athlete's chains; at most one of them is in use (on the bike) at a time.
 *
 * @param km        the distance already on the chain, as the athlete stated it
 * @param waxed     whether the chain is waxed
 * @param lastWaxed the day it was last waxed: always there for a waxed chain, null for any other
 */
public record Chain(String id, String name, double km, boolean inUse, boolean waxed, LocalDate lastWaxed) {

    public Chain {
        if (waxed && lastWaxed == null) {
            throw new IllegalArgumentException("Choose the date the chain was last waxed");
        }
        if (!waxed && lastWaxed != null) {
            throw new IllegalArgumentException("Only a waxed chain has a date of last waxing");
        }
    }

    Chain withKm(double newKm) {
        return new Chain(id, name, newKm, inUse, waxed, lastWaxed);
    }

    Chain withInUse(boolean nowInUse) {
        return new Chain(id, name, km, nowInUse, waxed, lastWaxed);
    }

    Chain withWax(boolean nowWaxed, LocalDate newLastWaxed) {
        return new Chain(id, name, km, inUse, nowWaxed, newLastWaxed);
    }

    /** The JSON object sent to the browser and saved in the equipment file. */
    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", id);
        map.put("name", name);
        map.put("km", km);
        map.put("inUse", inUse);
        map.put("waxed", waxed);
        map.put("lastWaxed", lastWaxed == null ? null : lastWaxed.toString());
        return map;
    }

    /** Reads a chain saved by {@link #toMap()}; one saved before these were added has 0 km and is not waxed. */
    static Chain fromMap(Map<?, ?> map) {
        double km = map.get("km") instanceof Double saved ? saved : 0;
        boolean waxed = Boolean.TRUE.equals(map.get("waxed"));
        LocalDate lastWaxed = map.get("lastWaxed") instanceof String date ? LocalDate.parse(date) : null;
        return new Chain((String) map.get("id"), (String) map.get("name"), km, (Boolean) map.get("inUse"), waxed,
                lastWaxed);
    }
}
