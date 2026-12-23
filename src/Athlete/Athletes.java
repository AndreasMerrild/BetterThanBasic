package Athlete;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The athletes the web app knows. Everything of an athlete is kept in {@code athletes/<id>/}:
 * {@code rides/} (the training files they uploaded, in one sub-folder per year),
 * {@code settings.properties} (weight, CP or FTP choices),
 * {@code ride-cache.db} (ride summaries, notes and typed-in distances, see {@link RideCache}),
 * {@code equipment.json} (see {@link Equipment.EquipmentStore}) and
 * {@code sync.json} (the accounts their rides are fetched from, see {@link Sync.SyncService}).
 * The list itself is {@code athletes.txt}: one {@code id<TAB>name} line per athlete.
 *
 * Rides were once read from a training folder chosen in the settings; those are copied into
 * {@code rides/} once (see {@link TrainingFolderMove}).
 * Before that they were copied into {@code training.db} (the first athlete)
 * or {@code athletes/<id>/training.db}, with the files in {@code uploads/}. Notes and typed-in
 * distances are copied from there once; after that those files are no longer used.
 */
public final class Athletes {
    public static final String DEFAULT_ID = "default";
    private static final String DEFAULT_NAME = "Athlete";
    private static final int MAX_NAME_LENGTH = 60;

    private final Path dataFolder;
    private final Path listFile;
    private final Path athletesFolder;
    /** Where the first athlete's rides were stored before they were read from a folder. */
    private final Path legacyDefaultDatabase;
    private final Map<String, Athlete> athletes = new LinkedHashMap<>();
    /** The open "this session only" visits, in memory only (see {@link SessionRides}). */
    private final Sessions sessions = new Sessions();

    /** The athletes kept in the folder the program is started from. */
    public Athletes() throws IOException {
        this(Path.of(""));
    }

    /**
     * Opens every athlete in the list file (and always the default one).
     *
     * @param dataFolder the folder with {@code athletes.txt} and {@code athletes/}
     */
    public Athletes(Path dataFolder) throws IOException {
        this.dataFolder = dataFolder;
        listFile = dataFolder.resolve("athletes.txt");
        athletesFolder = dataFolder.resolve("athletes");
        legacyDefaultDatabase = dataFolder.resolve("training.db");
        for (Map.Entry<String, String> entry : readList().entrySet()) {
            athletes.put(entry.getKey(), open(entry.getKey(), entry.getValue()));
        }
    }

    /** The athlete with this id (null or blank means the default one), or null if there is none. */
    public Athlete get(String id) {
        return athletes.get(id == null || id.isBlank() ? DEFAULT_ID : id);
    }

    public Sessions sessions() {
        return sessions;
    }

    /** The folder everything is kept in: {@code athletes.txt}, {@code athletes/} and what all athletes share. */
    public Path dataFolder() {
        return dataFolder;
    }

    public List<Athlete> all() {
        return new ArrayList<>(athletes.values());
    }

    /** Adds an athlete with an id derived from the name, and saves the list. */
    public Athlete add(String name) throws IOException {
        String clean = requireName(name);
        String id = newId(clean);
        Athlete athlete = open(id, clean);
        athletes.put(id, athlete);
        saveList();
        return athlete;
    }

    public void rename(Athlete athlete, String name) throws IOException {
        athlete.setName(requireName(name));
        saveList();
    }

    /** Id → name of the saved athletes, starting with the default one. */
    private Map<String, String> readList() throws IOException {
        Map<String, String> names = new LinkedHashMap<>();
        names.put(DEFAULT_ID, DEFAULT_NAME);
        if (Files.isRegularFile(listFile)) {
            for (String line : Files.readAllLines(listFile, StandardCharsets.UTF_8)) {
                int tab = line.indexOf('\t');
                if (tab > 0 && isValidId(line.substring(0, tab))) {
                    names.put(line.substring(0, tab), cleanName(line.substring(tab + 1), DEFAULT_NAME));
                }
            }
        }
        return names;
    }

    private void saveList() throws IOException {
        StringBuilder text = new StringBuilder();
        for (Athlete athlete : athletes.values()) {
            text.append(athlete.id()).append('\t').append(athlete.name()).append(System.lineSeparator());
        }
        Files.writeString(listFile, text, StandardCharsets.UTF_8);
    }

    /** Opens an athlete: rides, settings and ride cache in {@code athletes/<id>/}. */
    private Athlete open(String id, String name) throws IOException {
        Path folder = athletesFolder.resolve(id);
        Files.createDirectories(folder);
        Path legacy = id.equals(DEFAULT_ID) ? legacyDefaultDatabase : folder.resolve("training.db");
        return new Athlete(id, name, folder.resolve("settings.properties"), folder.resolve("ride-cache.db"),
                folder.resolve("rides"), legacy);
    }

    /** A free id made from the name: lower-case letters, digits and dashes, numbered when taken. */
    private String newId(String name) {
        String base = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        if (base.isEmpty() || base.equals(DEFAULT_ID)) {
            base = "athlete";
        }
        String id = base;
        for (int number = 2; athletes.containsKey(id); number++) {
            id = base + "-" + number;
        }
        return id;
    }

    private static boolean isValidId(String id) {
        return id.matches("[a-z0-9-]{1,64}");
    }

    /** The cleaned name, or an error when nothing is left of it. */
    private static String requireName(String name) {
        String clean = cleanName(name, null);
        if (clean == null) {
            throw new IllegalArgumentException("Please give the athlete a name");
        }
        return clean;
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
