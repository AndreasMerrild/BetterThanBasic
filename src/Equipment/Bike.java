package Equipment;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One of the athlete's bikes, the main group of the equipment: every chain belongs to one bike. At most one
 * bike is in use at a time, which new rides then count for.
 *
 * @param periods when the bike was in use, oldest first
 */
public record Bike(String id, String name, List<Period> periods) {

    public Bike {
        periods = List.copyOf(periods);
    }

    public boolean inUse() {
        return Period.inUse(periods);
    }

    /** Whether the bike was in use at {@code time} (epoch ms). */
    public boolean wasInUse(long time) {
        return Period.wasInUse(periods, time);
    }

    Bike withName(String newName) {
        return new Bike(id, newName, periods);
    }

    /** Put in use, or taken out of use, at {@code now} (epoch ms); unchanged when it already was. */
    Bike withInUse(boolean nowInUse, long now) {
        return new Bike(id, name, Period.changed(periods, nowInUse, now));
    }

    /** The JSON object sent to the browser and saved in the equipment file. */
    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", id);
        map.put("name", name);
        map.put("inUse", inUse());
        map.put("periods", Period.toMaps(periods));
        return map;
    }

    static Bike fromMap(Map<?, ?> map) {
        return new Bike((String) map.get("id"), (String) map.get("name"), Period.fromMaps((List<?>) map.get("periods")));
    }
}
