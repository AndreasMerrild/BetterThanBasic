package Test;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** CTL, ATL and TSB from daily TSS (see {@link Application.TrainingLoad}). */
public class trainingLoadTest {
    private static final LocalDate DAY_ONE = LocalDate.of(2026, 1, 5);

    /** TrainingLoad.ofDailyTss is package-private (tests live in another package), so it is called by reflection. */
    private static Object load(Map<LocalDate, Double> tssByDay, LocalDate lastDay) throws Exception {
        Method of = Application.TrainingLoad.class.getDeclaredMethod("ofDailyTss", Map.class, LocalDate.class);
        of.setAccessible(true);
        return of.invoke(null, tssByDay, lastDay);
    }

    @Test
    void firstDayMovesOneFortySecondAndOneSeventhTowardsTheTss() throws Exception {
        Application.TrainingLoad load = (Application.TrainingLoad) load(Map.of(DAY_ONE, 84.0), DAY_ONE);
        assertEquals(2.0, load.ctl(DAY_ONE), 1e-9);   // 0 + (84 − 0) / 42
        assertEquals(12.0, load.atl(DAY_ONE), 1e-9);  // 0 + (84 − 0) / 7
        assertEquals(-10.0, load.tsb(DAY_ONE), 1e-9); // CTL − ATL
    }

    @Test
    void daysWithoutRidesCountAsZeroTss() throws Exception {
        LocalDate dayTwo = DAY_ONE.plusDays(1);
        Application.TrainingLoad load = (Application.TrainingLoad) load(Map.of(DAY_ONE, 84.0), dayTwo);
        assertEquals(2.0 - 2.0 / 42, load.ctl(dayTwo), 1e-9);  // 2 + (0 − 2) / 42
        assertEquals(12.0 - 12.0 / 7, load.atl(dayTwo), 1e-9); // 12 + (0 − 12) / 7
    }

    @Test
    void tsbBandsAreGreenFromZeroYellowToMinusFifteenRedBelow() {
        assertEquals("green", Application.TrainingLoad.tsbBand(0));
        assertEquals("green", Application.TrainingLoad.tsbBand(12));
        assertEquals("yellow", Application.TrainingLoad.tsbBand(-0.1));
        assertEquals("yellow", Application.TrainingLoad.tsbBand(-15));
        assertEquals("red", Application.TrainingLoad.tsbBand(-15.1));
    }

    @Test
    void daysAfterTodayGetTheAverageDailyTssOfTheLastFourWeeks() throws Exception {
        LocalDate today = DAY_ONE.plusDays(30);
        // 560 TSS within the last 28 days (today included) → 20 TSS a day; the ride before that does not count.
        Map<LocalDate, Double> ridden = Map.of(DAY_ONE, 1000.0, today.minusDays(27), 280.0, today, 280.0);
        Method projected = Application.TrainingLoad.class.getDeclaredMethod("projectedFromDailyTss",
                Map.class, LocalDate.class, LocalDate.class);
        projected.setAccessible(true);
        Application.TrainingLoad load = (Application.TrainingLoad) projected.invoke(null, ridden, today, today.plusDays(10));

        assertEquals(20.0, load.projectedDailyTss(), 1e-9);
        assertEquals(280.0, load.tss(today), 1e-9);
        assertEquals(false, load.isProjected(today));
        assertEquals(true, load.isProjected(today.plusDays(1)));
        assertEquals(20.0, load.tss(today.plusDays(1)), 1e-9);
        // The projected days feed CTL like ridden ones: one day of 20 TSS after today.
        assertEquals(load.ctl(today) + (20.0 - load.ctl(today)) / 42, load.ctl(today.plusDays(1)), 1e-9);
    }

    @Test
    void trendComparesWithAWeekEarlier() throws Exception {
        LocalDate today = DAY_ONE.plusDays(7);
        Application.TrainingLoad load = (Application.TrainingLoad) load(Map.of(DAY_ONE, 100.0, today, 100.0), today);
        Map<String, Object> day = load.dayWithTrend(today);
        @SuppressWarnings("unchecked")
        Map<String, Object> ctl = (Map<String, Object>) day.get("ctl");
        assertEquals(load.ctl(DAY_ONE), (double) ctl.get("weekAgo"), 1e-9);
        assertEquals("up", ctl.get("trend"));
    }
}
