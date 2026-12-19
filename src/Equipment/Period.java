package Equipment;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A time something (a bike, or a chain on its bike) was in use: from {@code from} up to (not including)
 * {@code to}, in epoch ms; {@code to} null = still in use. The lists of periods here are oldest first, and
 * only the last period can still be going on.
 */
public record Period(long from, Long to) {

    static boolean inUse(List<Period> periods) {
        return !periods.isEmpty() && periods.getLast().to() == null;
    }

    static boolean wasInUse(List<Period> periods, long time) {
        return periods.stream().anyMatch(period -> time >= period.from() && (period.to() == null || time < period.to()));
    }

    /** The periods after being put in use, or taken out of use, at {@code now}; unchanged when it already was. */
    static List<Period> changed(List<Period> periods, boolean nowInUse, long now) {
        if (nowInUse == inUse(periods)) {
            return periods;
        }
        List<Period> changed = new ArrayList<>(periods);
        if (nowInUse) {
            changed.add(new Period(now, null));
        } else {
            changed.set(changed.size() - 1, new Period(changed.getLast().from(), now));
        }
        return changed;
    }

    static List<Map<String, Object>> toMaps(List<Period> periods) {
        List<Map<String, Object>> maps = new ArrayList<>();
        for (Period period : periods) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("from", period.from());
            map.put("to", period.to());
            maps.add(map);
        }
        return maps;
    }

    static List<Period> fromMaps(List<?> maps) {
        List<Period> periods = new ArrayList<>();
        for (Object value : maps) {
            Map<?, ?> map = (Map<?, ?>) value;
            Double to = (Double) map.get("to");
            periods.add(new Period(((Double) map.get("from")).longValue(), to == null ? null : to.longValue()));
        }
        return periods;
    }
}
