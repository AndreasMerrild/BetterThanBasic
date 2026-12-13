package Application;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Training load from the daily TSS: CTL (chronic training load, "fitness"), ATL (acute training load,
 * "fatigue") and TSB (training stress balance, "form"). Used by the calendar's week summaries and the
 * dashboard.
 *
 * <p>Each load starts at 0 the day before the first ride and follows, day by day,
 * Load = Load_yesterday + (TSS_today − Load_yesterday) / days, where TSS_today is the total TSS of that
 * day's rides (0 on days without rides): {@value #CTL_DAYS} days for CTL, {@value #ATL_DAYS} for ATL.
 * TSB = CTL − ATL on the same day.
 */
public final class TrainingLoad {
    /** Days averaged for CTL (chronic training load). */
    public static final int CTL_DAYS = 42;
    /** Days averaged for ATL (acute training load). */
    public static final int ATL_DAYS = 7;
    /** The trend compares a day's load with the load this many days before. */
    public static final int TREND_DAYS = 7;
    /** A change smaller than this (in TSS/day) counts as flat: it would not show after rounding. */
    static final double FLAT_CHANGE = 0.5;

    private final Map<LocalDate, Double> ctl;
    private final Map<LocalDate, Double> atl;

    /** CTL and ATL of every day from the first ride with TSS up to {@code lastDay}. */
    private TrainingLoad(Map<LocalDate, Double> tssByDay, LocalDate lastDay) {
        this.ctl = loadByDay(tssByDay, lastDay, CTL_DAYS);
        this.atl = loadByDay(tssByDay, lastDay, ATL_DAYS);
    }

    /** The training load of {@code rides}, by local date in {@code zone}, up to {@code lastDay}. */
    public static TrainingLoad of(List<RideSummary> rides, ZoneId zone, LocalDate lastDay) {
        return new TrainingLoad(tssByDay(rides, zone), lastDay);
    }

    /** The training load from TSS already summed per day, up to {@code lastDay}. */
    static TrainingLoad ofDailyTss(Map<LocalDate, Double> tssByDay, LocalDate lastDay) {
        return new TrainingLoad(tssByDay, lastDay);
    }

    /** CTL on {@code day}: 0 before the first ride. */
    public double ctl(LocalDate day) {
        return ctl.getOrDefault(day, 0.0);
    }

    /** ATL on {@code day}: 0 before the first ride. */
    public double atl(LocalDate day) {
        return atl.getOrDefault(day, 0.0);
    }

    /** TSB on {@code day}: CTL − ATL of that same day. */
    public double tsb(LocalDate day) {
        return ctl(day) - atl(day);
    }

    /**
     * CTL, ATL and TSB on {@code day}, each with its trend over the week before:
     * {@code {"date", "trendDays", "ctl": {...}, "atl": {...}, "tsb": {...}}} where each value is
     * {@code {"value", "weekAgo", "change", "trend": "up"|"down"|"flat"}} and weekAgo is the value
     * {@value #TREND_DAYS} days earlier.
     */
    public Map<String, Object> dayWithTrend(LocalDate day) {
        LocalDate weekAgo = day.minusDays(TREND_DAYS);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("date", day.toString());
        result.put("trendDays", TREND_DAYS);
        result.put("ctl", withTrend(ctl(day), ctl(weekAgo)));
        result.put("atl", withTrend(atl(day), atl(weekAgo)));
        result.put("tsb", withTrend(tsb(day), tsb(weekAgo)));
        return result;
    }

    /** Today's CTL, ATL and TSB with their trend over the last week (see {@link #dayWithTrend}). */
    public static Map<String, Object> today(List<RideSummary> rides, ZoneId zone, Instant now) {
        LocalDate today = LocalDate.ofInstant(now, zone);
        return of(rides, zone, today).dayWithTrend(today);
    }

    private static Map<String, Object> withTrend(double value, double weekAgo) {
        double change = value - weekAgo;
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("value", value);
        map.put("weekAgo", weekAgo);
        map.put("change", change);
        map.put("trend", trend(change));
        return map;
    }

    /** "up", "down" or "flat" (a change under {@value #FLAT_CHANGE} either way). */
    static String trend(double change) {
        if (change >= FLAT_CHANGE) {
            return "up";
        }
        return change <= -FLAT_CHANGE ? "down" : "flat";
    }

    /** The total TSS of each local day that has rides with TSS. */
    static Map<LocalDate, Double> tssByDay(List<RideSummary> rides, ZoneId zone) {
        Map<LocalDate, Double> tssByDay = new HashMap<>();
        for (RideSummary ride : rides) {
            if (ride.start() != null && ride.tss() != null) {
                tssByDay.merge(LocalDate.ofInstant(Instant.ofEpochMilli(ride.start()), zone), ride.tss(), Double::sum);
            }
        }
        return tssByDay;
    }

    /** One load ({@code days} = {@value #CTL_DAYS} for CTL, {@value #ATL_DAYS} for ATL) of every day up to lastDay. */
    private static Map<LocalDate, Double> loadByDay(Map<LocalDate, Double> tssByDay, LocalDate lastDay, int days) {
        Map<LocalDate, Double> loadByDay = new HashMap<>();
        LocalDate firstDay = tssByDay.keySet().stream().min(LocalDate::compareTo).orElse(null);
        double load = 0;
        for (LocalDate day = firstDay; day != null && !day.isAfter(lastDay); day = day.plusDays(1)) {
            load += (tssByDay.getOrDefault(day, 0.0) - load) / days;
            loadByDay.put(day, load);
        }
        return loadByDay;
    }
}
