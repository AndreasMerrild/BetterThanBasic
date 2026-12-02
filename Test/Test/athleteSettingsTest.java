package Test;

import Application.Threshold;
import Athlete.AthleteSettings;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class athleteSettingsTest {
    @Test
    void ftpAndCpLookBackDefaultsToNinetyDays() {
        assertEquals(90, AthleteSettings.DEFAULTS.thresholdDays());
    }

    @Test
    void readsTheLookBackChoices() {
        assertEquals(42, AthleteSettings.parseThresholdDays("42"));
        assertEquals(365, AthleteSettings.parseThresholdDays(" 365 "));
        assertEquals(0, AthleteSettings.parseThresholdDays("0"));
        assertEquals(0, AthleteSettings.parseThresholdDays("all"));
    }

    @Test
    void refusesOtherLookBacks() {
        assertThrows(IllegalArgumentException.class, () -> AthleteSettings.parseThresholdDays("30"));
        assertThrows(IllegalArgumentException.class, () -> AthleteSettings.parseThresholdDays("-90"));
        assertThrows(IllegalArgumentException.class, () -> AthleteSettings.parseThresholdDays("ninety"));
        assertThrows(IllegalArgumentException.class,
                () -> new AthleteSettings(null, Threshold.CP, Threshold.CP, 7));
    }

    @Test
    void changingTheLookBackKeepsTheOtherSettings() {
        AthleteSettings settings = new AthleteSettings(72.5, Threshold.CP, Threshold.FTP, 90).withThresholdDays(0);
        assertEquals(0, settings.thresholdDays());
        assertEquals(72.5, settings.weightKg());
        assertEquals(Threshold.CP, settings.dashboardThreshold());
        assertEquals(Threshold.FTP, settings.zonesThreshold());
    }
}
