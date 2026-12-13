package Application;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The calendar's training load chart: one bar per week with its TSS, coloured by the TSB at the end of
 * the week, and the CTL line. Weeks after today are modelled (see {@link TrainingLoad#projected}).
 */
public final class LoadChartView {
    /** Weeks shown before the reference week. */
    public static final int WEEKS_BEFORE = 24;
    /** Weeks shown after the reference week. */
    public static final int WEEKS_AFTER = 8;

    private LoadChartView() {
    }

    /**
     * {@value #WEEKS_BEFORE} weeks before the week containing {@code reference}, that week and the
     * {@value #WEEKS_AFTER} after it. Each week: {@code {"monday", "isoWeek", "tss", "projectedTss",
     * "durationSeconds", "rides", "ctl", "atl", "tsb", "tsbBand", "projected"}}, where tss is what was
     * ridden, projectedTss the modelled TSS of its days after today, and CTL, ATL and TSB are those of its
     * Sunday (modelled for Sundays after today). {@code projected} is true when any day of it is modelled.
     *
     * @param rides all rides of the athlete
     */
    public static Map<String, Object> build(List<RideSummary> rides, LocalDate reference, ZoneId zone, Instant now) {
        LocalDate today = LocalDate.ofInstant(now, zone);
        LocalDate firstMonday = CalendarView.mondayOf(reference).minusWeeks(WEEKS_BEFORE);
        int count = WEEKS_BEFORE + 1 + WEEKS_AFTER;
        LocalDate lastDay = firstMonday.plusWeeks(count).minusDays(1);
        TrainingLoad load = TrainingLoad.projected(rides, zone, today, lastDay.isAfter(today) ? lastDay : today);

        Map<LocalDate, List<RideSummary>> ridesByWeek = new HashMap<>();
        for (RideSummary ride : rides) {
            if (ride.start() != null) {
                LocalDate day = LocalDate.ofInstant(Instant.ofEpochMilli(ride.start()), zone);
                ridesByWeek.computeIfAbsent(CalendarView.mondayOf(day), key -> new ArrayList<>()).add(ride);
            }
        }

        List<Map<String, Object>> weeks = new ArrayList<>();
        for (int week = 0; week < count; week++) {
            LocalDate monday = firstMonday.plusWeeks(week);
            weeks.add(week(monday, load, ridesByWeek.getOrDefault(monday, List.of())));
        }

        Map<String, Object> projection = new LinkedHashMap<>();
        projection.put("basisDays", TrainingLoad.PROJECTION_BASIS_DAYS);
        projection.put("dailyTss", load.projectedDailyTss());
        projection.put("weeklyTss", load.projectedDailyTss() * 7);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("today", today.toString());
        result.put("reference", CalendarView.mondayOf(reference).toString());
        result.put("tsbRedBelow", TrainingLoad.TSB_RED_BELOW);
        result.put("projection", projection);
        result.put("weeks", weeks);
        return result;
    }

    private static Map<String, Object> week(LocalDate monday, TrainingLoad load, List<RideSummary> rides) {
        double ridden = 0;
        double projected = 0;
        for (int offset = 0; offset < 7; offset++) {
            LocalDate day = monday.plusDays(offset);
            if (load.isProjected(day)) {
                projected += load.tss(day);
            } else {
                ridden += load.tss(day);
            }
        }
        long seconds = rides.stream().mapToLong(RideSummary::durationSeconds).sum();
        LocalDate sunday = monday.plusDays(6);
        double tsb = load.tsb(sunday);

        Map<String, Object> week = new LinkedHashMap<>();
        week.put("monday", monday.toString());
        week.put("isoWeek", monday.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR));
        week.put("tss", ridden);
        week.put("projectedTss", projected);
        week.put("durationSeconds", seconds);
        week.put("rides", rides.size());
        week.put("ctl", load.ctl(sunday));
        week.put("atl", load.atl(sunday));
        week.put("tsb", tsb);
        week.put("tsbBand", TrainingLoad.tsbBand(tsb));
        week.put("projected", load.isProjected(sunday));
        return week;
    }
}
