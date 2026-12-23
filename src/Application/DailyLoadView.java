package Application;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The home page's training load graph: CTL, ATL and TSB of every day of the last months, and an estimate
 * for the days to come (see {@link TrainingLoad#projected}).
 */
public final class DailyLoadView {
    /** Months shown before today. */
    public static final int MONTHS_BEFORE = 3;
    /** Days estimated after today. */
    public static final int DAYS_AFTER = 14;

    private DailyLoadView() {
    }

    /**
     * Every day from {@value #MONTHS_BEFORE} months before today up to {@value #DAYS_AFTER} days after it:
     * {@code {"today", "hasLoad", "projection": {"days", "basisDays", "dailyTss"}, "days": [{"date", "tss",
     * "ctl", "atl", "tsb", "projected"}]}}. {@code projected} is true for the estimated days after today, and
     * {@code hasLoad} is false when there is no training load to show on any of the days.
     *
     * @param rides all rides of the athlete, as the loads build on the days before the first one shown
     */
    public static Map<String, Object> build(List<RideSummary> rides, ZoneId zone, Instant now) {
        LocalDate today = LocalDate.ofInstant(now, zone);
        LocalDate lastDay = today.plusDays(DAYS_AFTER);
        TrainingLoad load = TrainingLoad.projected(rides, zone, today, lastDay);

        boolean hasLoad = false;
        List<Map<String, Object>> days = new ArrayList<>();
        for (LocalDate day = today.minusMonths(MONTHS_BEFORE); !day.isAfter(lastDay); day = day.plusDays(1)) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("date", day.toString());
            map.put("tss", load.tss(day));
            map.put("ctl", load.ctl(day));
            map.put("atl", load.atl(day));
            map.put("tsb", load.tsb(day));
            map.put("projected", load.isProjected(day));
            days.add(map);
            hasLoad |= load.ctl(day) > 0;
        }

        Map<String, Object> projection = new LinkedHashMap<>();
        projection.put("days", DAYS_AFTER);
        projection.put("basisDays", TrainingLoad.PROJECTION_BASIS_DAYS);
        projection.put("dailyTss", load.projectedDailyTss());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("today", today.toString());
        result.put("hasLoad", hasLoad);
        result.put("projection", projection);
        result.put("days", days);
        return result;
    }
}
