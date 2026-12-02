package Application;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;

/** A period of rides: the last N days, all time, or custom dates (both days included). */
public record RidePeriod(String kind, int days, LocalDate from, LocalDate to) {
    public static RidePeriod lastDays(int days) {
        return new RidePeriod("days", days, null, null);
    }

    public static RidePeriod allTime() {
        return new RidePeriod("all", 0, null, null);
    }

    public static RidePeriod between(LocalDate from, LocalDate to) {
        return from.isAfter(to) ? new RidePeriod("custom", 0, to, from) : new RidePeriod("custom", 0, from, to);
    }

    /**
     * The period chosen with dates ({@code from} and {@code to}), or else with {@code period}
     * ("all", missing, or a number of days); null when {@code period} is not understood.
     */
    public static RidePeriod choose(String period, LocalDate from, LocalDate to) {
        if (from != null && to != null) {
            return between(from, to);
        }
        if (period == null || period.equals("all")) {
            return allTime();
        }
        if (period.matches("\\d{1,5}") && Integer.parseInt(period) > 0) {
            return lastDays(Integer.parseInt(period));
        }
        return null;
    }

    /**
     * At most the last {@code maxDays} days of this period: the period itself when it is that short,
     * the last {@code maxDays} days for longer "last N days" and all time, and the last {@code maxDays}
     * days up to the end date for longer custom periods. Used for FTP and Critical Power, so old
     * efforts do not keep the threshold high.
     */
    public RidePeriod limitedTo(int maxDays) {
        return switch (kind) {
            case "days" -> days <= maxDays ? this : lastDays(maxDays);
            case "custom" -> from.plusDays(maxDays - 1L).isBefore(to) ? between(to.minusDays(maxDays - 1L), to) : this;
            default -> lastDays(maxDays);
        };
    }

    /** Whether the ride starts in this period. */
    public boolean contains(RideSummary ride, ZoneId zone, Instant now) {
        if (ride.start() == null) {
            return false;
        }
        long start = ride.start();
        return switch (kind) {
            case "days" -> start >= now.minus(Duration.ofDays(days)).toEpochMilli() && start <= now.toEpochMilli();
            case "custom" -> start >= from.atStartOfDay(zone).toInstant().toEpochMilli()
                    && start < to.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
            default -> true;
        };
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("kind", kind);
        if (kind.equals("days")) {
            map.put("days", days);
        }
        if (kind.equals("custom")) {
            map.put("from", from.toString());
            map.put("to", to.toString());
        }
        return map;
    }
}
