package Test;

import CP.cp;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class cpTest {
    @Test
    void calculatesCriticalPowerFromThreeAndTwentyMinuteEfforts() {
        assertEquals(250.0, new cp().calcCP(280.0, 450.0, 0), 0.000001);
    }

    @Test
    void envelopeFindsTheModelWhenTheEffortsFollowItExactly() {
        // Efforts that follow the model exactly: P(t) = 250 W + 20000 J / t.
        Map<Integer, Double> bests = new HashMap<>();
        for (int seconds : cp.ENVELOPE_SECONDS) {
            bests.put(seconds, 250.0 + 20000.0 / seconds);
        }
        bests.put(5, 2000.0);   // outside both windows, so it is ignored
        bests.put(3600, 100.0); // likewise
        cp.Fit fit = cp.fit(bests);
        assertEquals(250.0, fit.criticalPower(), 0.001);
        assertEquals(20000.0, fit.wPrime(), 0.1);
    }

    @Test
    void envelopeIsACeilingThatTouchesTheBestEffortInEachWindow() {
        Map<Integer, Double> bests = new HashMap<>();
        for (int seconds : cp.ENVELOPE_SECONDS) {
            // A curve with some efforts below it, as from real rides that were not all-out.
            double wobble = (seconds / 10) % 3 == 0 ? 0 : -15;
            bests.put(seconds, 260.0 + 24000.0 / seconds + wobble);
        }
        cp.Fit fit = cp.fit(bests);
        for (Map.Entry<Integer, Double> effort : bests.entrySet()) {
            double model = fit.criticalPower() + fit.wPrime() / effort.getKey();
            assertTrue(model >= effort.getValue() - 0.01, "model must not be below the effort at " + effort.getKey());
        }
        double atCp = fit.criticalPower() + fit.wPrime() / fit.cpSeconds();
        double atWPrime = fit.criticalPower() + fit.wPrime() / fit.wPrimeSeconds();
        assertEquals(bests.get(fit.cpSeconds()), atCp, 0.01);
        assertEquals(bests.get(fit.wPrimeSeconds()), atWPrime, 0.01);
    }

    @Test
    void withOneEffortPerWindowItMatchesTheTwoEffortCalculation() {
        cp.Fit fit = cp.fit(Map.of(180, 450.0, 1200, 280.0));
        assertEquals(250.0, fit.criticalPower(), 0.001); // same as calcCP(280, 450)
        assertEquals(180, fit.wPrimeSeconds());
        assertEquals(1200, fit.cpSeconds());
    }

    @Test
    void cannotFitWithoutAnEffortInBothWindows() {
        assertNull(cp.fit(Map.of(1200, 280.0)));
        assertNull(cp.fit(Map.of(180, 450.0)));
        assertNull(cp.fit(Map.of()));
        assertNull(cp.fit(Map.of(180, 250.0, 1200, 300.0))); // short effort not above the long one
    }

    @Test
    void rejectsInvalidEfforts() {
        assertThrows(IllegalArgumentException.class, () -> new cp().calcCP(0.0, 450.0, 0));
        assertThrows(IllegalArgumentException.class, () -> new cp().calcCP(280.0, 200.0, 0));
    }

    @Test
    void establishesPMaxFromOneSecondPower() {
        assertEquals(900.0, new cp().calcPMax(900.0), 0.000001);
        assertThrows(IllegalArgumentException.class, () -> new cp().calcPMax(0.0));
    }

    @Test
    void calculatesWPrimeFromAnEffortAboveCriticalPower() {
        assertEquals(36000.0, new cp().calcWPrime(250.0, 450.0, 180.0), 0.000001);
        assertThrows(IllegalArgumentException.class,
                () -> new cp().calcWPrime(250.0, 200.0, 180.0));
    }
}
