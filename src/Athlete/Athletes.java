package Athlete;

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

/**
 * The athletes the web app knows, each with their own training database and uploads folder.
 *
 * The first athlete ("default") uses the original {@code training.db} and {@code uploads/}, so the
 * console app keeps seeing the same data. Athletes added later live in {@code athletes/<id>/}.
 * The list itself is {@code athletes.txt}: one {@code id<TAB>name} line per athlete.
 * Each athlete's settings (weight, CP or FTP choices) are in {@code athletes/<id>/settings.properties}.
 */
public final class Athletes {
    public static final String DEFAULT_ID = "default";
    private static final String DEFAULT_NAME = "Athlete";
    private static final Path LIST_FILE = Path.of("athletes.txt");
    private static final Path ATHLETES_DIR = Path.of("athletes");
    private static final int MAX_NAME_LENGTH = 60;

    private final Map<String, Athlete> athletes = new LinkedHashMap<>();

    /** Opens every athlete in the list file (and always the default one). */
    public Athletes() throws IOException {
        for (Map.Entry<String, String> entry : readList().entrySet()) {
            athletes.put(entry.getKey(), open(entry.getKey(), entry.getValue()));
        }
    }

    /** The athlete with this id (null or blank means the default one), or null if there is none. */
    public Athlete get(String id) {
        return athletes.get(id == null || id.isBlank() ? DEFAULT_ID : id);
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
    private static Map<String, String> readList() throws IOException {
        Map<String, String> names = new LinkedHashMap<>();
        names.put(DEFAULT_ID, DEFAULT_NAME);
        if (Files.isRegularFile(LIST_FILE)) {
            for (String line : Files.readAllLines(LIST_FILE, StandardCharsets.UTF_8)) {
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
        Files.writeString(LIST_FILE, text, StandardCharsets.UTF_8);
    }

    /** Opens an athlete's data: the default one in the project folder, others in {@code athletes/<id>/}. */
    private static Athlete open(String id, String name) throws IOException {
        Path settings = ATHLETES_DIR.resolve(id).resolve("settings.properties");
        if (id.equals(DEFAULT_ID)) {
            return new Athlete(id, name, FitDatabase.DEFAULT_FILE, Path.of("uploads"), settings);
        }
        Path folder = ATHLETES_DIR.resolve(id);
        Files.createDirectories(folder);
        return new Athlete(id, name, folder.resolve("training.db"), folder.resolve("uploads"), settings);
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
