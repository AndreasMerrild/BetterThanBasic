package Athlete;

import Application.RideSummary;
import Application.RideThreshold;
import Fit.FitActivity;
import Fit.FitDatabase;
import Fit.FitRecord;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** One athlete: where their data lives, their settings, and their rides (loaded once, then kept). */
public final class Athlete {
    /** Longest accepted upload file name. */
    private static final int MAX_FILE_NAME_LENGTH = 200;

    /** What happened to an uploaded file: "added", "exists" or "failed" (with the reason). */
    public record UploadResult(String status, String error) {
        static UploadResult added() {
            return new UploadResult("added", null);
        }

        static UploadResult exists() {
            return new UploadResult("exists", null);
        }

        static UploadResult failed(String reason) {
            return new UploadResult("failed", reason);
        }

        public boolean isFailed() {
            return status.equals("failed");
        }
    }

    private final String id;
    private String name;
    private final Path databaseFile;
    private final FitDatabase database;
    private final Path uploads;
    private final Path settingsFile;
    private AthleteSettings settings;
    /** Start time (epoch ms, the id the web app uses) → database id, for opening one ride. */
    private Map<Long, Long> databaseIdByStart = Map.of();
    /** Every ride's summary, oldest first (rides without a start time are left out). */
    private List<RideSummary> rides = List.of();
    private boolean loaded;

    Athlete(String id, String name, Path databaseFile, Path uploads, Path settingsFile) throws IOException {
        this.id = id;
        this.name = name;
        this.databaseFile = databaseFile;
        this.database = new FitDatabase(databaseFile);
        this.uploads = uploads;
        this.settingsFile = settingsFile;
        this.settings = AthleteSettings.read(settingsFile);
    }

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }

    void setName(String name) {
        this.name = name;
    }

    public Path databaseFile() {
        return databaseFile;
    }

    public Path uploads() {
        return uploads;
    }

    public AthleteSettings settings() {
        return settings;
    }

    /** {@code {"id", "name"}}, as the web app lists athletes. */
    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", id);
        map.put("name", name);
        return map;
    }

    /** Saves new settings for this athlete. */
    public void saveSettings(AthleteSettings newSettings) throws IOException {
        newSettings.save(settingsFile);
        settings = newSettings;
        loaded = false; // the rides' FTP/CP (and so IF and TSS) follow the settings
    }

    /** Every ride's summary, oldest first; loaded the first time (or again after an upload). */
    public List<RideSummary> rides() throws IOException {
        if (!loaded) {
            reloadRides();
        }
        return rides;
    }

    /**
     * Rebuilds the ride list. Each ride's summary (including its best-power curve) is saved in the
     * database the first time it is worked out, so later loads read only those small summaries
     * instead of every recorded second, and rides are read one at a time when a summary is missing.
     * That keeps loading fast and memory low even with a thousand rides.
     */
    public List<RideSummary> reloadRides() throws IOException {
        Map<Long, String> saved = database.summaries(RideSummary.VERSION);
        Map<Long, Long> idByStart = new HashMap<>();
        List<RideSummary> loadedRides = new ArrayList<>();
        int computed = 0;
        for (FitDatabase.StoredActivity stored : database.list()) {
            String json = saved.get(stored.id());
            RideSummary summary = json != null ? RideSummary.fromJson(json) : computeSummary(stored.id());
            if (summary == null) {
                continue;
            }
            if (json == null) {
                computed++;
            }
            if (stored.startTime() != null) {
                loadedRides.add(summary);
                idByStart.put(stored.startTime().toEpochMilli(), stored.id());
            }
        }
        if (computed > 0) {
            System.out.println("Worked out summaries for " + computed + " ride(s) of " + name + ".");
        }
        // IF and TSS are measured against the FTP/CP of the rides in the look-back up to each ride.
        rides = RideThreshold.applyTo(List.copyOf(loadedRides), settings.zonesThreshold(), settings.thresholdDays());
        databaseIdByStart = idByStart;
        loaded = true;
        return rides;
    }

    /** Works out and saves the summary of one stored ride; null when there is no such ride. */
    private RideSummary computeSummary(long databaseId) throws IOException {
        FitActivity activity = database.load(databaseId);
        if (activity == null) {
            return null;
        }
        RideSummary summary = RideSummary.of(activity);
        database.storeSummary(databaseId, RideSummary.VERSION, summary.toJson());
        return summary;
    }

    /** All recorded data of a ride from the list, or null when it is not stored. */
    public FitActivity activity(RideSummary ride) throws IOException {
        Long databaseId = databaseIdByStart.get(ride.id());
        if (databaseId == null) {
            return null;
        }
        addMissingFileData(databaseId);
        return database.load(databaseId);
    }

    /** The rider's notes on a ride from the list ("" when there are none), or null when it is not stored. */
    public String notes(RideSummary ride) throws IOException {
        Long databaseId = databaseIdByStart.get(ride.id());
        return databaseId == null ? null : database.notes(databaseId);
    }

    /** Saves the rider's notes on a ride from the list; false when it is not stored. */
    public boolean saveNotes(RideSummary ride, String notes) throws IOException {
        Long databaseId = databaseIdByStart.get(ride.id());
        if (databaseId == null) {
            return false;
        }
        database.storeNotes(databaseId, notes);
        return true;
    }

    /**
     * Sets the distance of a ride from the list to one the rider typed in (null = back to the recorded
     * distance) and works out its summary again, so the calendar and dashboard totals use it.
     * Returns the new summary, or null when the ride is not stored.
     */
    public RideSummary saveDistance(RideSummary ride, Double kilometers) throws IOException {
        Long databaseId = databaseIdByStart.get(ride.id());
        if (databaseId == null) {
            return null;
        }
        database.storeEditedDistance(databaseId, kilometers);
        computeSummary(databaseId);
        loaded = false; // rebuild the ride list from the saved summaries, with the new one
        List<RideSummary> updated = rides();
        int index = RideSummary.indexOf(updated, ride.id());
        return index < 0 ? null : updated.get(index);
    }

    /**
     * Rides stored before the database kept the left/right balance, or the calories and total
     * ascent/descent, get them once from their file in the uploads folder, when it is there (the file
     * is read once for both). Rides imported from elsewhere stay without them.
     */
    private void addMissingFileData(long databaseId) throws IOException {
        String balanceSource = database.sourceNeedingBalance(databaseId);
        String totalsSource = database.sourceNeedingTotals(databaseId);
        String source = balanceSource != null ? balanceSource : totalsSource;
        if (source == null) {
            return;
        }
        Path file = uploads.resolve(source);
        FitActivity fromFile = null;
        if (Files.isRegularFile(file)) {
            try {
                fromFile = FitDatabase.parseFile(file);
            } catch (IOException | RuntimeException exception) {
                System.err.println("Could not read " + file + " again: " + exception.getMessage());
            }
        }
        if (balanceSource != null) {
            database.storeBalance(databaseId, fromFile == null ? List.<FitRecord>of() : fromFile.records());
        }
        if (totalsSource != null) {
            database.storeTotals(databaseId, fromFile == null ? FitActivity.SessionTotals.NONE : fromFile.totals());
        }
    }

    /** Imports every new training file in a folder; returns how many were added. */
    public int importDirectory(Path directory) throws IOException {
        int added = database.importDirectory(directory);
        loaded = false;
        return added;
    }

    /**
     * Saves an uploaded training file in the uploads folder and imports it. A file that is already
     * stored (by name, or the same ride from another file) is not kept. The ride list is rebuilt on
     * the next {@link #rides()}, so a batch of uploads only pays for that once.
     *
     * @param fileName a name from {@link #uploadFileName}
     */
    public UploadResult importUpload(String fileName, byte[] contents) throws IOException {
        if (database.contains(fileName)) {
            return UploadResult.exists();
        }
        Files.createDirectories(uploads);
        Path file = uploads.resolve(fileName);
        Files.write(file, contents);
        FitDatabase.ImportStatus status;
        try {
            status = database.importNew(file);
        } catch (IOException | RuntimeException exception) {
            Files.deleteIfExists(file);
            return UploadResult.failed(readableReason(exception));
        }
        if (status != FitDatabase.ImportStatus.ADDED) {
            // Same ride already stored from another file (e.g. FIT and JSON of one ride): keep only the first.
            Files.deleteIfExists(file);
            return UploadResult.exists();
        }
        // Work out the new ride's summary now, so the reload after a big batch only reads saved summaries.
        Long databaseId = database.idOf(fileName);
        if (databaseId != null) {
            computeSummary(databaseId);
        }
        loaded = false;
        return UploadResult.added();
    }

    /** Why a file could not be read, without the server-side path. */
    private static String readableReason(Exception exception) {
        String reason = String.valueOf(exception.getMessage());
        reason = reason.substring(reason.lastIndexOf(": ") + 1).trim();
        return reason.isEmpty() ? "Could not read the training file" : reason;
    }

    /** An uploaded file's name reduced to safe characters, or null if it is not a .fit or .json file. */
    public static String uploadFileName(String requested) {
        if (requested == null) {
            return null;
        }
        String base = requested.substring(Math.max(requested.lastIndexOf('/'), requested.lastIndexOf('\\')) + 1);
        String safe = base.replaceAll("[^A-Za-z0-9._() -]", "_");
        boolean ok = FitDatabase.isTrainingFile(Path.of(safe)) && !safe.startsWith(".")
                && safe.length() <= MAX_FILE_NAME_LENGTH;
        return ok ? safe : null;
    }
}
