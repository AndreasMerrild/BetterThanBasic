package Equipment;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Whether rides are indoor (e.g. on a trainer) or outdoor. The athlete sets a standard that holds from the
 * moment it is set, like a chain put in use, and can choose otherwise for a single ride.
 */
public final class IndoorOutdoor {
    public static final String INDOOR = "indoor";
    public static final String OUTDOOR = "outdoor";
    /** The standard before the athlete ever set one. */
    public static final String FIRST_STANDARD = OUTDOOR;

    private IndoorOutdoor() {
    }

    /** The standard is {@code setting} from {@code from} (epoch ms) until the next switch. */
    public record Switch(long from, String setting) {
        public Switch {
            requireSetting(setting);
        }

        Map<String, Object> toMap() {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("from", from);
            map.put("setting", setting);
            return map;
        }

        static Switch fromMap(Map<?, ?> map) {
            return new Switch(((Double) map.get("from")).longValue(), (String) map.get("setting"));
        }
    }

    /** The standard at {@code time} (epoch ms), from the switches oldest first. */
    static String standardAt(List<Switch> switches, long time) {
        String standard = FIRST_STANDARD;
        for (Switch change : switches) {
            if (change.from() <= time) {
                standard = change.setting();
            }
        }
        return standard;
    }

    static void requireSetting(String setting) {
        if (!INDOOR.equals(setting) && !OUTDOOR.equals(setting)) {
            throw new IllegalArgumentException("Choose indoor or outdoor");
        }
    }
}
