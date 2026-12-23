package Equipment;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One of the athlete's sets of tyres (front and rear together). It belongs to one bike; at most one set of a bike
 * is in use at a time. See {@link BikePart} for the km and when it was in use.
 */
public record Tyre(String id, String bike, String name, double km, long kmSince, List<Period> periods)
        implements BikePart<Tyre> {

    public Tyre {
        periods = List.copyOf(periods);
    }

    @Override
    public Tyre withKm(double newKm, long now) {
        return new Tyre(id, bike, name, newKm, now, periods);
    }

    @Override
    public Tyre withInUse(boolean nowInUse, long now) {
        return new Tyre(id, bike, name, km, kmSince, Period.changed(periods, nowInUse, now));
    }

    @Override
    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", id);
        map.put("bike", bike);
        map.put("name", name);
        map.put("km", km);
        map.put("kmSince", kmSince);
        map.put("inUse", inUse());
        map.put("periods", Period.toMaps(periods));
        return map;
    }

    static Tyre fromMap(Map<?, ?> map) {
        return new Tyre((String) map.get("id"), (String) map.get("bike"), (String) map.get("name"),
                (Double) map.get("km"), ((Double) map.get("kmSince")).longValue(),
                Period.fromMaps((List<?>) map.get("periods")));
    }
}
