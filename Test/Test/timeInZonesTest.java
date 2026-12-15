package Test;

import Application.RideAnalysis;
import Application.RideThreshold;
import Application.Threshold;
import Fit.FitRecord;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class timeInZonesTest {
    private static final Instant START = Instant.parse("2026-01-01T10:00:00Z");
    private static final RideThreshold FTP_200 = new RideThreshold(Threshold.FTP, 200, 42);

    /** One record each second from {@code from}, all at {@code watts}. */
    private static void addSeconds(List<FitRecord> records, int from, int count, Integer watts) {
        for (int i = 0; i < count; i++) {
            records.add(new FitRecord(START.plusSeconds(from + i), watts, null, null, null));
        }
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> zones(Map<String, Object> result) {
        return (List<Map<String, Object>>) result.get("zones");
    }

    @Test
    void countsEachSecondInItsZone() {
        List<FitRecord> records = new ArrayList<>();
        addSeconds(records, 0, 31, 100);   // Z1 (below 112 W); the first record has no time before it
        addSeconds(records, 31, 60, 150);  // Z2 (112–150)
        addSeconds(records, 91, 30, 111);  // still Z1: 111 W is under Z2's 112 W
        addSeconds(records, 121, 30, 205); // Z4 (182–210)
        addSeconds(records, 151, 30, 500); // Z7 (302+)

        Map<String, Object> result = RideAnalysis.timeInZones(records, FTP_200);

        assertEquals(true, result.get("available"));
        assertEquals(180.0, (double) result.get("totalSeconds"), 1e-9);
        List<Map<String, Object>> zones = zones(result);
        assertEquals(7, zones.size());
        double[] expected = {60, 60, 0, 30, 0, 0, 30};
        double percentSum = 0;
        for (int i = 0; i < 7; i++) {
            assertEquals(expected[i], (double) zones.get(i).get("seconds"), 1e-9, "zone " + (i + 1));
            assertEquals(expected[i] / 180 * 100, (double) zones.get(i).get("percent"), 1e-9, "zone " + (i + 1));
            percentSum += (double) zones.get(i).get("percent");
        }
        assertEquals(100, percentSum, 1e-9);
    }

    @Test
    void leavesOutPausesAndSecondsWithoutPower() {
        List<FitRecord> records = new ArrayList<>();
        addSeconds(records, 0, 11, 150);    // 10 s in Z2
        addSeconds(records, 300, 11, 150);  // a 290 s pause, then 10 s more in Z2
        addSeconds(records, 311, 20, null); // no power reading

        Map<String, Object> result = RideAnalysis.timeInZones(records, FTP_200);

        assertEquals(20.0, (double) result.get("totalSeconds"), 1e-9);
        assertEquals(100.0, (double) zones(result).get(1).get("percent"), 1e-9);
    }

    @Test
    void notAvailableWithoutThresholdOrPower() {
        List<FitRecord> withPower = new ArrayList<>();
        addSeconds(withPower, 0, 10, 150);
        Map<String, Object> noThreshold = RideAnalysis.timeInZones(withPower, null);
        assertFalse((boolean) noThreshold.get("available"));
        assertTrue(((String) noThreshold.get("reason")).contains("FTP or CP"));

        List<FitRecord> noPower = new ArrayList<>();
        addSeconds(noPower, 0, 10, null);
        Map<String, Object> result = RideAnalysis.timeInZones(noPower, FTP_200);
        assertFalse((boolean) result.get("available"));
        assertEquals("This ride has no power data.", result.get("reason"));
    }
}
