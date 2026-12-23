package Test;

import Application.DailyLoadView;
import Application.RideSummary;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The home page's graph: CTL, ATL and TSB per day, three months back and two weeks ahead. */
public class dailyLoadTest {
    private static final ZoneId ZONE = ZoneId.of("Europe/Copenhagen");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);
    private static final Instant NOW = TODAY.atTime(12, 0).atZone(ZONE).toInstant();

    private static RideSummary ride(LocalDateTime at, double tss) {
        long start = at.atZone(ZONE).toInstant().toEpochMilli();
        return new RideSummary(start, null, start, 3600, 30, null, null, null, null, null, null, null, null, tss, 0,
                Map.of(), null);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> days(Map<String, Object> view) {
        return (List<Map<String, Object>>) view.get("days");
    }

    private static Map<String, Object> day(Map<String, Object> view, LocalDate date) {
        return days(view).stream().filter(day -> day.get("date").equals(date.toString())).findFirst().orElseThrow();
    }

    @Test
    void showsThreeMonthsBackAndTwoWeeksAhead() {
        List<Map<String, Object>> days = days(DailyLoadView.build(List.of(), ZONE, NOW));
        assertEquals("2026-09-23", days.getFirst().get("date"));
        assertEquals("2027-01-06", days.getLast().get("date"));
        assertEquals(14, days.stream().filter(day -> (boolean) day.get("projected")).count());
    }

    @Test
    void onlyDaysAfterTodayAreEstimatedFromTheRecentAverage() {
        // 280 TSS in the last 28 days: 10 a day from tomorrow on.
        Map<String, Object> view = DailyLoadView.build(List.of(ride(TODAY.atTime(8, 0), 280)), ZONE, NOW);
        Map<String, Object> today = day(view, TODAY);
        Map<String, Object> tomorrow = day(view, TODAY.plusDays(1));
        assertEquals(false, today.get("projected"));
        assertEquals(40.0, (double) today.get("atl"), 1e-9);                   // 280 / 7
        assertEquals(280.0 / 42 - 40, (double) today.get("tsb"), 1e-9);
        assertEquals(true, tomorrow.get("projected"));
        assertEquals(10.0, (double) tomorrow.get("tss"), 1e-9);
        assertEquals(40.0 + (10.0 - 40.0) / 7, (double) tomorrow.get("atl"), 1e-9);
    }

    @Test
    void ridesBeforeTheGraphStillCountForItsFirstDay() {
        LocalDate first = TODAY.minusMonths(3);
        Map<String, Object> view = DailyLoadView.build(List.of(ride(first.minusDays(1).atTime(8, 0), 420)), ZONE, NOW);
        assertEquals(10.0 - 10.0 / 42, (double) day(view, first).get("ctl"), 1e-9);
        assertEquals(true, view.get("hasLoad"));
    }

    @Test
    void saysWhenThereIsNothingToShow() {
        assertEquals(false, DailyLoadView.build(List.of(), ZONE, NOW).get("hasLoad"));
    }
}
