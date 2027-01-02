package Equipment;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One of the athlete's wheelsets (front and rear together). It belongs to one bike; at most one wheelset of a
 * bike is in use at a time. See {@link BikePart} for the km and when it was in use.
 *
 * @param tyre the id of the set of tyres on it, which goes in and out of use with it; null when none is saved
 */
public record Wheel(String id, String bike, String name, double km, long kmSince, List<Long> ridesInKm,
                    List<Period> periods, String tyre) implements BikePart<Wheel> {

    public Wheel {
        ridesInKm = List.copyOf(ridesInKm);
        periods = List.copyOf(periods);
    }

    @Override
    public Wheel withKm(double newKm, long now, List<Long> newRidesInKm) {
        return new Wheel(id, bike, name, newKm, now, newRidesInKm, periods, tyre);
    }

    @Override
    public Wheel withInUse(boolean nowInUse, long now) {
        return new Wheel(id, bike, name, km, kmSince, ridesInKm, Period.changed(periods, nowInUse, now), tyre);
    }

    Wheel withTyre(String newTyre) {
        return new Wheel(id, bike, name, km, kmSince, ridesInKm, periods, newTyre);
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
        map.put("tyre", tyre);
        return map;
    }

    /** Reads a wheelset saved by {@link #toMap()}; one saved before its tyres were kept has none. */
    static Wheel fromMap(Map<?, ?> map) {
        return new Wheel((String) map.get("id"), (String) map.get("bike"), (String) map.get("name"),
                (Double) map.get("km"), ((Double) map.get("kmSince")).longValue(),
                BikePart.ridesInKm(map), Period.fromMaps((List<?>) map.get("periods")), (String) map.get("tyre"));
    }
}
