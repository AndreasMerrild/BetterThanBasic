package Athlete;

import Application.RideSummary;
import Application.RideThreshold;
import Equipment.EquipmentStore;
import Fit.FitActivity;
import Fit.TrainingFiles;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * One athlete: their settings and their rides, read straight from the training files in the folder
 * chosen in their settings. Existing files are never changed; uploads are saved into the folder. A small cache
 * ({@link RideCache}) remembers each file's summary so they are not all read on every start.
 */
public final class Athlete {
    /** Files of rides that start this close together and last about as long hold the same ride (e.g. a FIT and a JSON copy). */
    public static final Duration SAME_RIDE_WINDOW = Duration.ofMinutes(2);

    private final String id;
    private String name;
    private final Path settingsFile;
    private final Path cacheFile;
    private final RideCache cache;
    private final EquipmentStore equipment;
    private AthleteSettings settings;
    /** Start time (epoch ms, the id the web app uses) → the training file it was read from. */
    private Map<Long, Path> fileByStart = Map.of();
    /** Every ride's summary, oldest first (rides without a start time are left out). */
    private List<RideSummary> rides = List.of();
    private boolean loaded;

    /**
     * @param legacyDatabase the training database from before rides were read from a folder; its
     *                       notes and typed-in distances are copied once (it is only read), or null
     */
    Athlete(String id, String name, Path settingsFile, Path cacheFile, Path legacyDatabase) throws IOException {
        this.id = id;
        this.name = name;
        this.settingsFile = settingsFile;
        this.cacheFile = cacheFile;
        this.cache = new RideCache(cacheFile);
        this.equipment = new EquipmentStore(cacheFile.resolveSibling("equipment.json"));
        this.settings = AthleteSettings.read(settingsFile);
        int copied = cache.copyEditsFrom(legacyDatabase);
        if (copied > 0) {
            System.out.println("Copied notes/distances of " + copied + " ride(s) of " + name + " from " + legacyDatabase
                    + ". That file and the uploads folder are no longer used.");
        }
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

    /** The cache of ride summaries, notes and typed-in distances. */
    public Path cacheFile() {
        return cacheFile;
    }

    /** The athlete's equipment (chains, for now). */
    public EquipmentStore equipment() {
        return equipment;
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
        loaded = false; // another folder, or other FTP/CP (and so IF and TSS) for the rides
    }

    /** Every ride's summary, oldest first; read the first time (or again after a reload or new settings). */
    public List<RideSummary> rides() throws IOException {
        if (!loaded) {
            reloadRides();
        }
        return rides;
    }

    /**
     * Looks through the athlete's training folder again. A file's summary (including its best-power
     * curve) is remembered in the cache with the file's size and last change, so only new or changed
     * files are read; that keeps loading fast and memory low even with a thousand rides. Files that
     * are gone are forgotten. Without a folder (or when it cannot be found) there are no rides.
     */
    public List<RideSummary> reloadRides() throws IOException {
        Path directory = settings.dataDirectoryPath();
        if (directory == null || !Files.isDirectory(directory)) {
            rides = List.of();
            fileByStart = Map.of();
            loaded = true;
            return rides;
        }
        List<Path> files = TrainingFiles.list(directory);
        Map<String, RideCache.CachedFile> cached = cache.files();
        Map<Long, Double> distances = cache.editedDistances();
        Set<String> seen = new HashSet<>();
        TreeMap<Long, RideSummary> byStart = new TreeMap<>();
        Map<Long, Path> fileOf = new HashMap<>();
        int read = 0;
        for (Path file : files) {
            String key = file.toAbsolutePath().normalize().toString();
            seen.add(key);
            BasicFileAttributes attributes = Files.readAttributes(file, BasicFileAttributes.class);
            long size = attributes.size();
            long modified = attributes.lastModifiedTime().toMillis();
            RideCache.CachedFile entry = cached.get(key);
            if (entry == null || !entry.matches(size, modified, RideSummary.VERSION)) {
                entry = readFile(file, size, modified, distances);
                cache.storeFile(key, entry);
                read++;
            }
            if (entry.summary() == null || entry.startTime() == null || byStart.containsKey(entry.startTime())) {
                continue;
            }
            RideSummary summary = RideSummary.fromJson(entry.summary());
            if (summary != null && !isSameRide(byStart, summary)) {
                byStart.put(entry.startTime(), summary);
                fileOf.put(summary.id(), file);
            }
        }
        cache.keepOnly(seen);
        if (read > 0) {
            System.out.println("Read " + read + " new or changed training file(s) of " + name + ".");
        }
        // IF and TSS are measured against the FTP/CP of the rides in the look-back up to each ride.
        rides = RideThreshold.applyTo(List.copyOf(byStart.values()), settings.zonesThreshold(), settings.thresholdDays());
        fileByStart = fileOf;
        loaded = true;
        return rides;
    }

    /**
     * Whether {@code ride} is already in the list from another file (e.g. a FIT and a JSON copy): a
     * ride starting within {@link #SAME_RIDE_WINDOW} that also lasts about as long. Two head units
     * recording at once, or a few-second false start just before the real ride, are kept apart.
     */
    private static boolean isSameRide(TreeMap<Long, RideSummary> byStart, RideSummary ride) {
        long window = SAME_RIDE_WINDOW.toMillis();
        for (RideSummary other : byStart.subMap(ride.id() - window, true, ride.id() + window, true).values()) {
            long difference = Math.abs(other.durationSeconds() - ride.durationSeconds());
            long allowed = Math.max(SAME_RIDE_WINDOW.toSeconds(), Math.max(other.durationSeconds(), ride.durationSeconds()) / 20);
            if (difference <= allowed) {
                return true;
            }
        }
        return false;
    }

    /** Reads one training file and works out its summary; a file that cannot be read is remembered as such. */
    private RideCache.CachedFile readFile(Path file, long size, long modified, Map<Long, Double> distances) {
        try {
            FitActivity activity = TrainingFiles.parse(file);
            if (activity.startTime() == null) {
                return new RideCache.CachedFile(size, modified, RideSummary.VERSION, null, null);
            }
            long start = activity.startTime().toEpochMilli();
            RideSummary summary = RideSummary.of(activity.withEditedDistance(distances.get(start)));
            return new RideCache.CachedFile(size, modified, RideSummary.VERSION, start, summary.toJson());
        } catch (IOException | RuntimeException exception) {
            System.err.println("Could not read " + file + ": " + exception.getMessage());
            return new RideCache.CachedFile(size, modified, RideSummary.VERSION, null, null);
        }
    }

    /** All recorded data of a ride from the list, read from its file; null when the file is gone. */
    public FitActivity activity(RideSummary ride) throws IOException {
        Path file = fileByStart.get(ride.id());
        if (file == null || !Files.isRegularFile(file)) {
            return null;
        }
        FitActivity activity = TrainingFiles.parse(file);
        return activity.withEditedDistance(cache.editedDistances().get(ride.id()));
    }

    /** The rider's notes on a ride from the list ("" when there are none), or null when it is not in the list. */
    public String notes(RideSummary ride) throws IOException {
        return fileByStart.containsKey(ride.id()) ? cache.notes(ride.id()) : null;
    }

    /** Saves the rider's notes on a ride from the list; false when it is not in the list. */
    public boolean saveNotes(RideSummary ride, String notes) throws IOException {
        if (!fileByStart.containsKey(ride.id())) {
            return false;
        }
        cache.storeNotes(ride.id(), notes);
        return true;
    }

    /**
     * Sets the distance of a ride from the list to one the rider typed in (null = back to the recorded
     * distance) and works out its summary again, so the calendar and dashboard totals use it. The
     * training file itself is not changed. Returns the new summary, or null when the ride's file is gone.
     */
    public RideSummary saveDistance(RideSummary ride, Double kilometers) throws IOException {
        Path file = fileByStart.get(ride.id());
        if (file == null || !Files.isRegularFile(file)) {
            return null;
        }
        cache.storeEditedDistance(ride.id(), kilometers);
        BasicFileAttributes attributes = Files.readAttributes(file, BasicFileAttributes.class);
        cache.storeFile(file.toAbsolutePath().normalize().toString(), readFile(file, attributes.size(),
                attributes.lastModifiedTime().toMillis(), cache.editedDistances()));
        loaded = false; // rebuild the ride list from the saved summaries, with the new one
        List<RideSummary> updated = rides();
        int index = RideSummary.indexOf(updated, ride.id());
        return index < 0 ? null : updated.get(index);
    }

    /** What happened to an uploaded file: "added", "exists" or "failed" (with the reason). */
    public record UploadResult(String status, String error) {
        static UploadResult added() {
            return new UploadResult("added", null);
        }

        static UploadResult exists(String why) {
            return new UploadResult("exists", why);
        }

        static UploadResult failed(String reason) {
            return new UploadResult("failed", reason);
        }

        public boolean isFailed() {
            return status.equals("failed");
        }
    }

    /** Longest accepted upload file name. */
    private static final int MAX_FILE_NAME_LENGTH = 200;

    /**
     * Saves an uploaded training file in the athlete's training folder, so it is shown like every
     * other file there. It goes into the sub-folder named after the ride's year (e.g. {@code 2026/})
     * when the training folder has one, otherwise straight into the training folder. Nothing is ever
     * overwritten: a file with the same name anywhere in the folder, or the same ride in another file
     * (e.g. the FIT of a ride whose JSON is there), is not saved. A file that cannot be read as a ride
     * is not saved either. The ride list is rebuilt on the next {@link #rides()}, so a batch of uploads
     * only pays for that once.
     *
     * @param fileName a name from {@link #uploadFileName}
     */
    public UploadResult importUpload(String fileName, byte[] contents) throws IOException {
        Path directory = settings.dataDirectoryPath();
        if (directory == null || !Files.isDirectory(directory)) {
            return UploadResult.failed(directory == null
                    ? "Choose a training folder in Athlete settings first"
                    : "The training folder was not found");
        }
        for (Path existing : TrainingFiles.list(directory)) {
            if (existing.getFileName().toString().equalsIgnoreCase(fileName)) {
                return UploadResult.exists("A file with this name is already in the training folder");
            }
        }

        // Read the ride before putting anything in the training folder.
        Path temporary = Files.createTempFile("btb-upload-", "-" + fileName);
        try {
            Files.write(temporary, contents);
            FitActivity activity;
            try {
                activity = TrainingFiles.parse(temporary);
            } catch (IOException | RuntimeException exception) {
                return UploadResult.failed(readableReason(exception));
            }
            if (activity.startTime() == null) {
                return UploadResult.failed("The file has no start time, so it is not a ride");
            }
            long start = activity.startTime().toEpochMilli();
            RideSummary summary = RideSummary.of(activity.withEditedDistance(cache.editedDistances().get(start)));
            TreeMap<Long, RideSummary> byStart = new TreeMap<>();
            for (RideSummary ride : rides()) {
                byStart.put(ride.id(), ride);
            }
            if (byStart.containsKey(start) || isSameRide(byStart, summary)) {
                return UploadResult.exists("This ride is already in the training folder");
            }

            Path target = uploadFolder(directory, activity).resolve(fileName);
            try {
                Files.copy(temporary, target); // never replaces: fails when the name is taken
            } catch (java.nio.file.FileAlreadyExistsException exception) {
                return UploadResult.exists("A file with this name is already in the training folder");
            } catch (IOException exception) {
                return UploadResult.failed("Could not save the file in the training folder (is it read-only?)");
            }
            BasicFileAttributes attributes = Files.readAttributes(target, BasicFileAttributes.class);
            cache.storeFile(target.toAbsolutePath().normalize().toString(), new RideCache.CachedFile(
                    attributes.size(), attributes.lastModifiedTime().toMillis(), RideSummary.VERSION, start,
                    summary.toJson()));
            loaded = false;
            return UploadResult.added();
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    /** The year sub-folder of the training folder for this ride (e.g. {@code 2026/}) when there is one, else the folder itself. */
    private static Path uploadFolder(Path directory, FitActivity activity) {
        int year = activity.startTime().atZone(java.time.ZoneId.systemDefault()).getYear();
        Path yearFolder = directory.resolve(String.valueOf(year));
        return Files.isDirectory(yearFolder) ? yearFolder : directory;
    }

    /** Why a file could not be read, without paths on the server. */
    private static String readableReason(Exception exception) {
        String reason = String.valueOf(exception.getMessage());
        reason = reason.substring(reason.lastIndexOf(": ") + 1).trim();
        return reason.isEmpty() || reason.equals("null") ? "Could not read the training file" : reason;
    }

    /** An uploaded file's name reduced to safe characters, or null if it is not a .fit or .json file. */
    public static String uploadFileName(String requested) {
        if (requested == null) {
            return null;
        }
        String base = requested.substring(Math.max(requested.lastIndexOf('/'), requested.lastIndexOf('\\')) + 1);
        String safe = base.replaceAll("[^A-Za-z0-9._() -]", "_").trim();
        boolean ok = TrainingFiles.isTrainingFile(Path.of(safe)) && safe.length() <= MAX_FILE_NAME_LENGTH;
        return ok ? safe : null;
    }
}
