package Server;

import Fit.FitDatabase;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/**
 * The athletes the web app knows, each with their own training database and uploads folder.
 *
 * The first athlete ("default") uses the original {@code training.db} and {@code uploads/}, so the
 * console app keeps seeing the same data. Athletes added later live in {@code athletes/<id>/}.
 * The list itself is {@code athletes.txt}: one {@code id<TAB>name} line per athlete.
 * Each athlete's settings (weight, CP or FTP choices) are in {@code athletes/<id>/settings.properties}.
 */
final class Athletes {
    static final String DEFAULT_ID = "default";
    private static final Path LIST_FILE = Path.of("athletes.txt");
    private static final Path ATHLETES_DIR = Path.of("athletes");
    private static final int MAX_NAME_LENGTH = 60;

    /** Which threshold a feature uses: Critical Power or Functional Threshold Power. */
    enum Threshold { FTP, CP }

    /**
     * An athlete's own settings.
     *
     * @param weightKg body weight for power-to-weight, or null when not set
     * @param dashboardThreshold whether the dashboard shows Critical Power or FTP
     * @param zonesThreshold whether training zones are worked out from Critical Power or FTP
     */
    record Settings(Double weightKg, Threshold dashboardThreshold, Threshold zonesThreshold) {
        static final double MIN_WEIGHT_KG = 20;
        static final double MAX_WEIGHT_KG = 250;
        static final Settings DEFAULTS = new Settings(null, Threshold.FTP, Threshold.FTP);

        Settings {
            if (weightKg != null && (!Double.isFinite(weightKg) || weightKg < MIN_WEIGHT_KG || weightKg > MAX_WEIGHT_KG)) {
                throw new IllegalArgumentException("Weight must be between " + (int) MIN_WEIGHT_KG
                        + " and " + (int) MAX_WEIGHT_KG + " kg");
            }
            dashboardThreshold = dashboardThreshold == null ? Threshold.FTP : dashboardThreshold;
            zonesThreshold = zonesThreshold == null ? Threshold.FTP : zonesThreshold;
        }

        Map<String, Object> toMap() {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("weightKg", weightKg);
            map.put("dashboardThreshold", dashboardThreshold.name());
            map.put("zonesThreshold", zonesThreshold.name());
            return map;
        }

        /** Reads "FTP" or "CP" (any case); null for anything else. */
        static Threshold threshold(String text) {
            if (text == null) {
                return null;
            }
            return switch (text.trim().toUpperCase(Locale.ROOT)) {
                case "FTP" -> Threshold.FTP;
                case "CP" -> Threshold.CP;
                default -> null;
            };
        }
    }

    /** One athlete: where their data lives, plus the cached training list the API serves. */
    static final class Athlete {
        final String id;
        String name;
        final Path databaseFile;
        final FitDatabase database;
        final Path uploads;
        final Path settingsFile;
        Settings settings;
        /** Start time (epoch ms, the id the web app uses) → database id, for opening one ride. */
        Map<Long, Long> databaseIdByStart = Map.of();
        /** Every ride's summary, oldest first (rides without a start time are left out). */
        List<RideSummary> rides = List.of();
        boolean loaded;

        private Athlete(String id, String name, Path databaseFile, Path uploads) throws IOException {
            this.id = id;
            this.name = name;
            this.databaseFile = databaseFile;
            this.database = new FitDatabase(databaseFile);
            this.uploads = uploads;
            this.settingsFile = ATHLETES_DIR.resolve(id).resolve("settings.properties");
            this.settings = readSettings(settingsFile);
        }
    }

    private final Map<String, Athlete> athletes = new LinkedHashMap<>();

    Athletes() throws IOException {
        Map<String, String> names = new LinkedHashMap<>();
        names.put(DEFAULT_ID, "Athlete");
        if (Files.isRegularFile(LIST_FILE)) {
            for (String line : Files.readAllLines(LIST_FILE, StandardCharsets.UTF_8)) {
                int tab = line.indexOf('\t');
                if (tab > 0 && isValidId(line.substring(0, tab))) {
                    names.put(line.substring(0, tab), cleanName(line.substring(tab + 1), "Athlete"));
                }
            }
        }
        for (Map.Entry<String, String> entry : names.entrySet()) {
            athletes.put(entry.getKey(), open(entry.getKey(), entry.getValue()));
        }
    }

    private static Athlete open(String id, String name) throws IOException {
        if (id.equals(DEFAULT_ID)) {
            return new Athlete(id, name, FitDatabase.DEFAULT_FILE, Path.of("uploads"));
        }
        Path folder = ATHLETES_DIR.resolve(id);
        Files.createDirectories(folder);
        return new Athlete(id, name, folder.resolve("training.db"), folder.resolve("uploads"));
    }

    /** The athlete with this id (null or blank means the default one), or null if there is none. */
    Athlete get(String id) {
        return athletes.get(id == null || id.isBlank() ? DEFAULT_ID : id);
    }

    List<Athlete> all() {
        return new ArrayList<>(athletes.values());
    }

    /** Adds an athlete with an id derived from the name, and saves the list. */
    Athlete add(String name) throws IOException {
        String clean = cleanName(name, null);
        if (clean == null) {
            throw new IllegalArgumentException("Please give the athlete a name");
        }
        String base = clean.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        if (base.isEmpty() || base.equals(DEFAULT_ID)) {
            base = "athlete";
        }
        String id = base;
        for (int number = 2; athletes.containsKey(id); number++) {
            id = base + "-" + number;
        }
        Athlete athlete = open(id, clean);
        athletes.put(id, athlete);
        save();
        return athlete;
    }

    void rename(Athlete athlete, String name) throws IOException {
        String clean = cleanName(name, null);
        if (clean == null) {
            throw new IllegalArgumentException("Please give the athlete a name");
        }
        athlete.name = clean;
        save();
    }

    /** Saves new settings for this athlete. */
    void updateSettings(Athlete athlete, Settings settings) throws IOException {
        Properties properties = new Properties();
        if (settings.weightKg() != null) {
            properties.setProperty("weightKg", String.valueOf(settings.weightKg()));
        }
        properties.setProperty("dashboardThreshold", settings.dashboardThreshold().name());
        properties.setProperty("zonesThreshold", settings.zonesThreshold().name());
        Files.createDirectories(athlete.settingsFile.getParent());
        try (var writer = Files.newBufferedWriter(athlete.settingsFile, StandardCharsets.UTF_8)) {
            properties.store(writer, "BetterThanBasic athlete settings");
        }
        athlete.settings = settings;
    }

    /** The saved settings, or the defaults when there is no file; values that do not make sense are ignored. */
    private static Settings readSettings(Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            return Settings.DEFAULTS;
        }
        Properties properties = new Properties();
        try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        Double weight = null;
        try {
            String text = properties.getProperty("weightKg");
            double value = text == null ? Double.NaN : Double.parseDouble(text);
            if (value >= Settings.MIN_WEIGHT_KG && value <= Settings.MAX_WEIGHT_KG) {
                weight = value;
            }
        } catch (NumberFormatException ignored) {
            // leave the weight unset
        }
        return new Settings(weight,
                Settings.threshold(properties.getProperty("dashboardThreshold")),
                Settings.threshold(properties.getProperty("zonesThreshold")));
    }

    private void save() throws IOException {
        StringBuilder text = new StringBuilder();
        for (Athlete athlete : athletes.values()) {
            text.append(athlete.id).append('\t').append(athlete.name).append(System.lineSeparator());
        }
        Files.writeString(LIST_FILE, text, StandardCharsets.UTF_8);
    }

    private static boolean isValidId(String id) {
        return id.matches("[a-z0-9-]{1,64}");
    }

    /** Trims the name and removes characters that would break the list file; null/fallback if empty. */
    private static String cleanName(String name, String fallback) {
        if (name == null) {
            return fallback;
        }
        String clean = name.replaceAll("[\\p{Cntrl}]", " ").trim().replaceAll("\\s+", " ");
        if (clean.length() > MAX_NAME_LENGTH) {
            clean = clean.substring(0, MAX_NAME_LENGTH).trim();
        }
        return clean.isEmpty() ? fallback : clean;
    }
}
