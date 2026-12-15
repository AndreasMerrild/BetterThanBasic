package Equipment;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One of the athlete's chains; at most one of them is in use (on the bike) at a time.
 *
 * @param km the distance already on the chain, as the athlete stated it
 */
public record Chain(String id, String name, double km, boolean inUse) {

    /** The JSON object sent to the browser and saved in the equipment file. */
    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", id);
        map.put("name", name);
        map.put("km", km);
        map.put("inUse", inUse);
        return map;
    }

    /** Reads a chain saved by {@link #toMap()}; one saved before chains had a distance gets 0 km. */
    static Chain fromMap(Map<?, ?> map) {
        double km = map.get("km") instanceof Double saved ? saved : 0;
        return new Chain((String) map.get("id"), (String) map.get("name"), km, (Boolean) map.get("inUse"));
    }
}
