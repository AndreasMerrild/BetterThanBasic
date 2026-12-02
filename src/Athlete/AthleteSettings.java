package Athlete;

import Application.Threshold;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

/**
 * An athlete's own settings, saved in their {@code settings.properties}.
 *
 * @param weightKg body weight for power-to-weight, or null when not set
 * @param dashboardThreshold whether the dashboard shows Critical Power or FTP
 * @param zonesThreshold whether training zones are worked out from Critical Power or FTP
 */
public record AthleteSettings(Double weightKg, Threshold dashboardThreshold, Threshold zonesThreshold) {
    public static final double MIN_WEIGHT_KG = 20;
    public static final double MAX_WEIGHT_KG = 250;
    public static final AthleteSettings DEFAULTS = new AthleteSettings(null, Threshold.FTP, Threshold.FTP);

    public AthleteSettings {
        if (weightKg != null && !isValidWeight(weightKg)) {
            throw new IllegalArgumentException("Weight must be between " + (int) MIN_WEIGHT_KG
                    + " and " + (int) MAX_WEIGHT_KG + " kg");
        }
        dashboardThreshold = dashboardThreshold == null ? Threshold.FTP : dashboardThreshold;
        zonesThreshold = zonesThreshold == null ? Threshold.FTP : zonesThreshold;
    }

    public static boolean isValidWeight(double weightKg) {
        return Double.isFinite(weightKg) && weightKg >= MIN_WEIGHT_KG && weightKg <= MAX_WEIGHT_KG;
    }

    /**
     * Reads a weight typed by a person ("72.5" or "72,5"); null for an empty text.
     *
     * @throws NumberFormatException when it is not a number
     */
    public static Double parseWeight(String text) {
        return text.isBlank() ? null : Double.valueOf(text.trim().replace(',', '.'));
    }

    /** These settings with the given values changed; a null value keeps the current one. */
    public AthleteSettings with(Threshold dashboard, Threshold zones) {
        return new AthleteSettings(weightKg,
                dashboard != null ? dashboard : dashboardThreshold,
                zones != null ? zones : zonesThreshold);
    }

    /** These settings with another weight (null clears it). */
    public AthleteSettings withWeight(Double weight) {
        return new AthleteSettings(weight, dashboardThreshold, zonesThreshold);
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("weightKg", weightKg);
        map.put("dashboardThreshold", dashboardThreshold.name());
        map.put("zonesThreshold", zonesThreshold.name());
        return map;
    }

    /** The saved settings, or the defaults when there is no file; values that do not make sense are ignored. */
    static AthleteSettings read(Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            return DEFAULTS;
        }
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        return new AthleteSettings(readWeight(properties.getProperty("weightKg")),
                Threshold.parse(properties.getProperty("dashboardThreshold")),
                Threshold.parse(properties.getProperty("zonesThreshold")));
    }

    /** The saved weight, or null when it is missing or not a sensible weight. */
    private static Double readWeight(String text) {
        try {
            double value = text == null ? Double.NaN : Double.parseDouble(text);
            return isValidWeight(value) ? value : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    void save(Path file) throws IOException {
        Properties properties = new Properties();
        if (weightKg != null) {
            properties.setProperty("weightKg", String.valueOf(weightKg));
        }
        properties.setProperty("dashboardThreshold", dashboardThreshold.name());
        properties.setProperty("zonesThreshold", zonesThreshold.name());
        Files.createDirectories(file.getParent());
        try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            properties.store(writer, "BetterThanBasic athlete settings");
        }
    }
}
