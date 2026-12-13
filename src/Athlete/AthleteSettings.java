package Athlete;

import Application.Threshold;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/**
 * An athlete's own settings, saved in their {@code settings.properties}.
 *
 * @param weightKg body weight for power-to-weight, or null when not set
 * @param dashboardThreshold whether the dashboard shows Critical Power or FTP
 * @param zonesThreshold whether training zones are worked out from Critical Power or FTP
 * @param thresholdDays how many of the latest days of the chosen period FTP and Critical Power are
 *                      worked out from (one of {@link #THRESHOLD_DAY_CHOICES}); 0 = the whole period
 * @param dataDirectory the folder the athlete's training files are read from (absolute), or null when
 *                      not chosen yet. Existing files there are never changed; uploads are added.
 */
public record AthleteSettings(Double weightKg, Threshold dashboardThreshold, Threshold zonesThreshold,
                              int thresholdDays, String dataDirectory) {
    public static final double MIN_WEIGHT_KG = 20;
    public static final double MAX_WEIGHT_KG = 250;
    /** The look-back choices for FTP and Critical Power, in days; 0 means no limit. */
    public static final List<Integer> THRESHOLD_DAY_CHOICES = List.of(42, 90, 180, 365, 0);
    public static final int DEFAULT_THRESHOLD_DAYS = 90;
    public static final AthleteSettings DEFAULTS =
            new AthleteSettings(null, Threshold.FTP, Threshold.FTP, DEFAULT_THRESHOLD_DAYS, null);

    /** Settings without a training folder. */
    public AthleteSettings(Double weightKg, Threshold dashboardThreshold, Threshold zonesThreshold, int thresholdDays) {
        this(weightKg, dashboardThreshold, zonesThreshold, thresholdDays, null);
    }

    public AthleteSettings {
        if (weightKg != null && !isValidWeight(weightKg)) {
            throw new IllegalArgumentException("Weight must be between " + (int) MIN_WEIGHT_KG
                    + " and " + (int) MAX_WEIGHT_KG + " kg");
        }
        if (!THRESHOLD_DAY_CHOICES.contains(thresholdDays)) {
            throw new IllegalArgumentException("The FTP/CP look-back must be 42, 90, 180 or 365 days, or 0 for no limit");
        }
        dashboardThreshold = dashboardThreshold == null ? Threshold.FTP : dashboardThreshold;
        zonesThreshold = zonesThreshold == null ? Threshold.FTP : zonesThreshold;
        dataDirectory = dataDirectory == null || dataDirectory.isBlank() ? null : dataDirectory.trim();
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

    /**
     * Reads a look-back choice ("90", or "0" / "all" for no limit).
     *
     * @throws IllegalArgumentException when it is not one of {@link #THRESHOLD_DAY_CHOICES}
     */
    public static int parseThresholdDays(String text) {
        String clean = text.trim();
        int days;
        try {
            days = clean.equalsIgnoreCase("all") ? 0 : Integer.parseInt(clean);
        } catch (NumberFormatException exception) {
            days = -1;
        }
        if (!THRESHOLD_DAY_CHOICES.contains(days)) {
            throw new IllegalArgumentException("The FTP/CP look-back must be 42, 90, 180 or 365 days, or 0 for no limit");
        }
        return days;
    }

    /**
     * Reads a training folder typed or picked by a person: surrounding quotes (Windows "Copy as path")
     * are removed and it is made absolute. An empty text means no folder.
     *
     * @throws IllegalArgumentException when it is not an existing folder
     */
    public static String parseDataDirectory(String text) {
        String clean = text == null ? "" : text.trim();
        if (clean.length() >= 2 && clean.startsWith("\"") && clean.endsWith("\"")) {
            clean = clean.substring(1, clean.length() - 1).trim();
        }
        if (clean.isEmpty()) {
            return null;
        }
        Path path;
        try {
            path = Path.of(clean).toAbsolutePath().normalize();
        } catch (InvalidPathException exception) {
            throw new IllegalArgumentException("Not a valid folder: " + clean);
        }
        if (!Files.isDirectory(path)) {
            throw new IllegalArgumentException("Folder not found: " + path);
        }
        return path.toString();
    }

    /** The training folder as a path, or null when none is chosen (or the saved text is not a path). */
    public Path dataDirectoryPath() {
        if (dataDirectory == null) {
            return null;
        }
        try {
            return Path.of(dataDirectory);
        } catch (InvalidPathException exception) {
            return null;
        }
    }

    /** Whether a training folder is chosen and can be found right now (an external drive may be unplugged). */
    public boolean dataDirectoryFound() {
        Path path = dataDirectoryPath();
        return path != null && Files.isDirectory(path);
    }

    /** These settings with the given values changed; a null value keeps the current one. */
    public AthleteSettings with(Threshold dashboard, Threshold zones) {
        return new AthleteSettings(weightKg,
                dashboard != null ? dashboard : dashboardThreshold,
                zones != null ? zones : zonesThreshold,
                thresholdDays, dataDirectory);
    }

    /** These settings with another weight (null clears it). */
    public AthleteSettings withWeight(Double weight) {
        return new AthleteSettings(weight, dashboardThreshold, zonesThreshold, thresholdDays, dataDirectory);
    }

    /** These settings with another FTP/CP look-back (0 = no limit). */
    public AthleteSettings withThresholdDays(int days) {
        return new AthleteSettings(weightKg, dashboardThreshold, zonesThreshold, days, dataDirectory);
    }

    /** These settings with another training folder (null = none; see {@link #parseDataDirectory}). */
    public AthleteSettings withDataDirectory(String directory) {
        return new AthleteSettings(weightKg, dashboardThreshold, zonesThreshold, thresholdDays, directory);
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("weightKg", weightKg);
        map.put("dashboardThreshold", dashboardThreshold.name());
        map.put("zonesThreshold", zonesThreshold.name());
        map.put("thresholdDays", thresholdDays);
        map.put("thresholdDayChoices", THRESHOLD_DAY_CHOICES);
        map.put("dataDirectory", dataDirectory);
        map.put("dataDirectoryFound", dataDirectoryFound());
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
                Threshold.parse(properties.getProperty("zonesThreshold")),
                readThresholdDays(properties.getProperty("thresholdDays")),
                properties.getProperty("dataDirectory"));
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

    /** The saved look-back, or the default (90 days) when it is missing or not one of the choices. */
    private static int readThresholdDays(String text) {
        try {
            return text == null ? DEFAULT_THRESHOLD_DAYS : parseThresholdDays(text);
        } catch (IllegalArgumentException exception) {
            return DEFAULT_THRESHOLD_DAYS;
        }
    }

    void save(Path file) throws IOException {
        Properties properties = new Properties();
        if (weightKg != null) {
            properties.setProperty("weightKg", String.valueOf(weightKg));
        }
        properties.setProperty("dashboardThreshold", dashboardThreshold.name());
        properties.setProperty("zonesThreshold", zonesThreshold.name());
        properties.setProperty("thresholdDays", String.valueOf(thresholdDays));
        if (dataDirectory != null) {
            properties.setProperty("dataDirectory", dataDirectory);
        }
        Files.createDirectories(file.getParent());
        try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            properties.store(writer, "BetterThanBasic athlete settings");
        }
    }
}
