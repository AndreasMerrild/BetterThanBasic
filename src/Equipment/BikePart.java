package Equipment;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * A part that belongs to one bike, such as a chain, a wheelset or a set of tyres: one of each kind is in use on
 * the bike at a time, and the km on it are the km the athlete stated plus the rides ridden with it since.
 *
 * @param <T> the kind of part itself, so that changing one gives the same kind back
 */
public interface BikePart<T extends BikePart<T>> {
    String id();

    /** The id of the bike it belongs to. */
    String bike();

    String name();

    /** The distance on it when the athlete stated it: the starting point, to which later rides are added. */
    double km();

    /** When the km were stated, in epoch ms. */
    long kmSince();

    /**
     * The rides (their starts, in epoch ms) chosen for it by hand before its km were stated, which are therefore in
     * the km already; see {@link EquipmentStore#inStatedKm}.
     */
    List<Long> ridesInKm();

    /** When it was the one in use on its bike, oldest first. */
    List<Period> periods();

    default boolean inUse() {
        return Period.inUse(periods());
    }

    /** Whether it was the one in use on its bike at {@code time} (epoch ms). */
    default boolean wasInUse(long time) {
        return Period.wasInUse(periods(), time);
    }

    /** The km stated anew at {@code now} (epoch ms), with these rides in them: the new starting point. */
    T withKm(double km, long now, List<Long> ridesInKm);

    /** Put in use, or taken out of use, at {@code now} (epoch ms); unchanged when it already was. */
    T withInUse(boolean inUse, long now);

    /** The JSON object sent to the browser and saved in the equipment file. */
    Map<String, Object> toMap();

    /** The {@code ridesInKm} of a saved part; none in one saved before these were kept. */
    static List<Long> ridesInKm(Map<?, ?> map) {
        return map.get("ridesInKm") instanceof List<?> saved
                ? saved.stream().map(start -> ((Double) start).longValue()).toList() : List.of();
    }

    /**
     * For a property that goes with a date, such as waxed: refuses it without its date ({@code missing}), and a date
     * without the property ({@code unneeded}).
     */
    static void requireDateWhen(boolean has, LocalDate date, String missing, String unneeded) {
        if (has && date == null) {
            throw new IllegalArgumentException(missing);
        }
        if (!has && date != null) {
            throw new IllegalArgumentException(unneeded);
        }
    }
}
