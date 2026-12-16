package Equipment;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One of the athlete's chains; at most one of them is in use (on the bike) at a time.
 *
 * @param km        the distance already on the chain, as the athlete stated it
 * @param periods   when the chain was in use, oldest first; only the last one can still be going on
 * @param waxed     whether the chain is waxed
 * @param lastWaxed the day it was last waxed: always there for a waxed chain, null for any other
 */
public record Chain(String id, String name, double km, List<Period> periods, boolean waxed, LocalDate lastWaxed) {

    /** In use from {@code from} up to (not including) {@code to}, in epoch ms; {@code to} null = still in use. */
    public record Period(long from, Long to) {
        boolean contains(long time) {
            return time >= from && (to == null || time < to);
        }
    }

    public Chain {
        periods = List.copyOf(periods);
        if (waxed && lastWaxed == null) {
            throw new IllegalArgumentException("Choose the date the chain was last waxed");
        }
        if (!waxed && lastWaxed != null) {
            throw new IllegalArgumentException("Only a waxed chain has a date of last waxing");
        }
    }

    public boolean inUse() {
        return !periods.isEmpty() && periods.getLast().to() == null;
    }

    /** Whether the chain was in use at {@code time} (epoch ms). */
    public boolean wasInUse(long time) {
        return periods.stream().anyMatch(period -> period.contains(time));
    }

    Chain withKm(double newKm) {
        return new Chain(id, name, newKm, periods, waxed, lastWaxed);
    }

    /** Put in use, or taken out of use, at {@code now} (epoch ms); unchanged when it already was. */
    Chain withInUse(boolean nowInUse, long now) {
        if (nowInUse == inUse()) {
            return this;
        }
        List<Period> changed = new ArrayList<>(periods);
        if (nowInUse) {
            changed.add(new Period(now, null));
        } else {
            changed.set(changed.size() - 1, new Period(changed.getLast().from(), now));
        }
        return new Chain(id, name, km, changed, waxed, lastWaxed);
    }

    Chain withWax(boolean nowWaxed, LocalDate newLastWaxed) {
        return new Chain(id, name, km, periods, nowWaxed, newLastWaxed);
    }

    /** The JSON object sent to the browser and saved in the equipment file. */
    public Map<String, Object> toMap() {
        List<Map<String, Object>> periodMaps = new ArrayList<>();
        for (Period period : periods) {
            Map<String, Object> periodMap = new LinkedHashMap<>();
            periodMap.put("from", period.from());
            periodMap.put("to", period.to());
            periodMaps.add(periodMap);
        }
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", id);
        map.put("name", name);
        map.put("km", km);
        map.put("inUse", inUse());
        map.put("periods", periodMaps);
        map.put("waxed", waxed);
        map.put("lastWaxed", lastWaxed == null ? null : lastWaxed.toString());
        return map;
    }

    /** Reads a chain saved by {@link #toMap()}; one saved before these were added has 0 km and is not waxed. */
    static Chain fromMap(Map<?, ?> map) {
        double km = map.get("km") instanceof Double saved ? saved : 0;
        boolean waxed = Boolean.TRUE.equals(map.get("waxed"));
        LocalDate lastWaxed = map.get("lastWaxed") instanceof String date ? LocalDate.parse(date) : null;
        return new Chain((String) map.get("id"), (String) map.get("name"), km, periodsFromMap(map), waxed, lastWaxed);
    }

    /**
     * The saved periods. A chain saved before these were kept only says whether it is in use: when it
     * was put on is not known, so it counts as in use all along.
     */
    private static List<Period> periodsFromMap(Map<?, ?> map) {
        if (!(map.get("periods") instanceof List<?> saved)) {
            return Boolean.TRUE.equals(map.get("inUse")) ? List.of(new Period(0, null)) : List.of();
        }
        List<Period> periods = new ArrayList<>();
        for (Object value : saved) {
            Map<?, ?> period = (Map<?, ?>) value;
            Double to = (Double) period.get("to");
            periods.add(new Period(((Double) period.get("from")).longValue(), to == null ? null : to.longValue()));
        }
        return periods;
    }
}
