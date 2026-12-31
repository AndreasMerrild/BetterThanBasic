package Equipment;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One of the athlete's sets of tyres (front and rear together). It belongs to one bike; at most one set of a bike
 * is in use at a time. See {@link BikePart} for the km and when it was in use; tyres can also be tubeless.
 *
 * @param tubeless    whether the tyres are set up tubeless
 * @param sealantDate the day the sealant was put in: always there for tubeless tyres, null for any other
 */
public record Tyre(String id, String bike, String name, double km, long kmSince, List<Long> ridesInKm,
                    List<Period> periods, boolean tubeless, LocalDate sealantDate) implements BikePart<Tyre> {

    public Tyre {
        ridesInKm = List.copyOf(ridesInKm);
        periods = List.copyOf(periods);
        BikePart.requireDateWhen(tubeless, sealantDate, "Choose the date the sealant was put in",
                "Only tubeless tyres have a date of the sealant");
    }

    @Override
    public Tyre withKm(double newKm, long now, List<Long> newRidesInKm) {
        return new Tyre(id, bike, name, newKm, now, newRidesInKm, periods, tubeless, sealantDate);
    }

    @Override
    public Tyre withInUse(boolean nowInUse, long now) {
        return new Tyre(id, bike, name, km, kmSince, ridesInKm, Period.changed(periods, nowInUse, now),
                tubeless, sealantDate);
    }

    Tyre withTubeless(boolean nowTubeless, LocalDate newSealantDate) {
        return new Tyre(id, bike, name, km, kmSince, ridesInKm, periods, nowTubeless, newSealantDate);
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
        map.put("tubeless", tubeless);
        map.put("sealantDate", sealantDate == null ? null : sealantDate.toString());
        return map;
    }

    /** Reads a set of tyres saved by {@link #toMap()}; one saved before tubeless was kept is not tubeless. */
    static Tyre fromMap(Map<?, ?> map) {
        return new Tyre((String) map.get("id"), (String) map.get("bike"), (String) map.get("name"),
                (Double) map.get("km"), ((Double) map.get("kmSince")).longValue(),
                BikePart.ridesInKm(map), Period.fromMaps((List<?>) map.get("periods")),
                Boolean.TRUE.equals(map.get("tubeless")),
                map.get("sealantDate") instanceof String date ? LocalDate.parse(date) : null);
    }
}
