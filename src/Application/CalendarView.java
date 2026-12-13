package Application;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The calendar's weeks: the rides on each day and each week's totals, in the viewer's time zone. */
public final class CalendarView {
    public static final int MAX_WEEKS = 60;

    private CalendarView() {
    }

    /** Monday of the week containing {@code date}. */
    public static LocalDate mondayOf(LocalDate date) {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    /**
     * {@code weekCount} weeks starting with the week that contains {@code from}.
     *
     * @param rides all rides of the athlete, oldest first
     */
    public static Map<String, Object> weeks(List<RideSummary> rides, LocalDate from, int weekCount, ZoneId zone) {
        LocalDate firstMonday = mondayOf(from);
        int count = Math.max(1, Math.min(weekCount, MAX_WEEKS));
        Map<LocalDate, List<RideSummary>> byDay = ridesByDay(rides, firstMonday, firstMonday.plusWeeks(count), zone);

        LocalDate today = LocalDate.now(zone);
        LocalDate lastLoadDay = firstMonday.plusWeeks(count).minusDays(1);
        if (lastLoadDay.isAfter(today)) {
            lastLoadDay = today;
        }
        TrainingLoad load = TrainingLoad.of(rides, zone, lastLoadDay);
        List<Map<String, Object>> weeks = new ArrayList<>();
        for (int week = 0; week < count; week++) {
            LocalDate monday = firstMonday.plusWeeks(week);
            Map<String, Object> weekMap = week(monday, byDay);
            // CTL, ATL and TSB at the end of the week: on its Sunday, or today for the current week.
            // None for weeks that start after today.
            LocalDate sunday = monday.plusDays(6);
            LocalDate loadDay = monday.isAfter(today) ? null : sunday.isAfter(today) ? today : sunday;
            weekMap.put("ctl", loadDay == null ? null : load.ctl(loadDay));
            weekMap.put("atl", loadDay == null ? null : load.atl(loadDay));
            weekMap.put("tsb", loadDay == null ? null : load.tsb(loadDay));
            weeks.add(weekMap);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("weeks", weeks);
        result.put("rideCount", rides.size());
        result.put("latestRideDate", latestRideDate(rides, zone));
        return result;
    }

    /** The rides that start from {@code firstDay} up to (not including) {@code endDay}, grouped by their local date. */
    private static Map<LocalDate, List<RideSummary>> ridesByDay(List<RideSummary> rides, LocalDate firstDay,
                                                                LocalDate endDay, ZoneId zone) {
        long rangeStart = firstDay.atStartOfDay(zone).toInstant().toEpochMilli();
        long rangeEnd = endDay.atStartOfDay(zone).toInstant().toEpochMilli();
        Map<LocalDate, List<RideSummary>> byDay = new LinkedHashMap<>();
        for (RideSummary ride : rides) {
            if (ride.start() != null && ride.start() >= rangeStart && ride.start() < rangeEnd) {
                byDay.computeIfAbsent(localDate(ride.start(), zone), key -> new ArrayList<>()).add(ride);
            }
        }
        return byDay;
    }

    /** One week: its Monday, ISO week number, totals and the rides of each day. */
    private static Map<String, Object> week(LocalDate monday, Map<LocalDate, List<RideSummary>> byDay) {
        List<Map<String, Object>> days = new ArrayList<>();
        List<RideSummary> weekRides = new ArrayList<>();
        for (int offset = 0; offset < 7; offset++) {
            LocalDate date = monday.plusDays(offset);
            List<RideSummary> dayRides = byDay.getOrDefault(date, List.of());
            weekRides.addAll(dayRides);
            Map<String, Object> day = new LinkedHashMap<>();
            day.put("date", date.toString());
            day.put("rides", RideSummary.toMaps(dayRides));
            days.add(day);
        }
        Map<String, Object> week = new LinkedHashMap<>();
        week.put("monday", monday.toString());
        week.put("isoWeek", monday.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR));
        week.put("totals", RideTotals.of(weekRides));
        week.put("days", days);
        return week;
    }

    /** Local date of the newest ride (the list is oldest first), or null. */
    private static String latestRideDate(List<RideSummary> rides, ZoneId zone) {
        RideSummary latest = rides.isEmpty() ? null : rides.get(rides.size() - 1);
        return latest == null || latest.start() == null ? null : localDate(latest.start(), zone).toString();
    }

    private static LocalDate localDate(long epochMillis, ZoneId zone) {
        return Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate();
    }
}
