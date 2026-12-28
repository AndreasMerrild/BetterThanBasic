package Athlete;

import Application.RideSummary;
import Application.RideThreshold;
import Equipment.BikePart;
import Equipment.EquipmentStore;
import Fit.FitActivity;
import Fit.ManualActivityFile;
import Fit.TrainingFiles;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * One athlete: their settings and their rides. The saved rides are read straight from the training
 * files in their own rides folder ({@code athletes/<id>/rides/}); rides only get there by being
 * uploaded, fetched from another service ({@link Sync.SyncService}) or entered by hand
 * ({@link #addManualRide}), and are never changed; only deleted when the athlete deletes the ride
 * ({@link #deleteRide}). A small
 * cache ({@link RideCache}) remembers each file's summary so they are not all read on every start.
 *
 * {@link #inSession} gives a view of the same athlete whose rides are those of a "this session only"
 * visit instead ({@link SessionRides}): read from files on the athlete's own computer and kept only
 * in memory. Settings, notes, typed-in distances and equipment are shared by both, as they belong to
 * the athlete, not to where the files are.
 */
public final class Athlete {
    /** Files of rides that start this close together and last about as long hold the same ride (e.g. a FIT and a JSON copy). */
    public static final Duration SAME_RIDE_WINDOW = Duration.ofMinutes(2);

    /** What the athlete and every session view of them share. */
    private static final class State {
        final String id;
        String name;
        final Path settingsFile;
        final Path cacheFile;
        final Path ridesFolder;
        final RideCache cache;
        final EquipmentStore equipment;
        AthleteSettings settings;
        /** Saved rides: start time (epoch ms, the id the web app uses) → the training file it was read from. */
        Map<Long, Path> fileByStart = Map.of();
        /** Every saved ride's summary, oldest first (rides without a start time are left out). */
        List<RideSummary> rides = List.of();
        boolean loaded;

        State(String id, String name, Path settingsFile, Path cacheFile, Path ridesFolder) throws IOException {
            this.id = id;
            this.name = name;
            this.settingsFile = settingsFile;
            this.cacheFile = cacheFile;
            this.ridesFolder = Files.createDirectories(ridesFolder.toAbsolutePath().normalize());
            this.cache = new RideCache(cacheFile);
            this.equipment = new EquipmentStore(cacheFile.resolveSibling("equipment.json"));
            this.settings = AthleteSettings.read(settingsFile);
        }
    }

    private final State state;
    /** The session whose rides this view shows, or null for the saved rides. */
    private final SessionRides session;

    /**
     * @param ridesFolder    the folder the athlete's uploaded training files are kept in (made when missing)
     * @param legacyDatabase the training database from before rides were read from a folder; its
     *                       notes and typed-in distances are copied once (it is only read), or null
     */
    Athlete(String id, String name, Path settingsFile, Path cacheFile, Path ridesFolder, Path legacyDatabase)
            throws IOException {
        this.state = new State(id, name, settingsFile, cacheFile, ridesFolder);
        this.session = null;
        int copied = state.cache.copyEditsFrom(legacyDatabase);
        if (copied > 0) {
            System.out.println("Copied notes/distances of " + copied + " ride(s) of " + name + " from " + legacyDatabase
                    + ". That file and the uploads folder are no longer used.");
        }
        TrainingFolderMove.run(name, settingsFile, state.ridesFolder, state.cache);
    }

    private Athlete(State state, SessionRides session) {
        this.state = state;
        this.session = session;
    }

    /** This athlete with the rides of the session instead of the saved ones (the session must be theirs). */
    public Athlete inSession(SessionRides session) {
        if (!session.athleteId().equals(state.id)) {
            throw new IllegalArgumentException("The session belongs to another athlete");
        }
        return new Athlete(state, session);
    }

    /** The session whose rides this view shows, or null when it shows the saved rides. */
    public SessionRides session() {
        return session;
    }

    public String id() {
        return state.id;
    }

    public String name() {
        return state.name;
    }

    void setName(String name) {
        state.name = name;
    }

    /** The cache of ride summaries, notes and typed-in distances. */
    public Path cacheFile() {
        return state.cacheFile;
    }

    /** The folder the athlete's uploaded training files are kept in. */
    public Path ridesFolder() {
        return state.ridesFolder;
    }

    /** The athlete's equipment: the bikes, with the chains of each. */
    public EquipmentStore equipment() {
        return state.equipment;
    }

    public AthleteSettings settings() {
        return state.settings;
    }

    /** {@code {"id", "name"}}, as the web app lists athletes. */
    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", state.id);
        map.put("name", state.name);
        return map;
    }

    /** Saves new settings for this athlete. */
    public void saveSettings(AthleteSettings newSettings) throws IOException {
        newSettings.save(state.settingsFile);
        state.settings = newSettings;
        state.loaded = false; // other FTP/CP (and so IF and TSS) for the rides; sessions notice the new settings
    }

    /** Every ride's summary, oldest first; read the first time (or again after a reload or new settings). */
    public List<RideSummary> rides() throws IOException {
        if (session != null) {
            return session.rides(state.settings);
        }
        if (!state.loaded) {
            reloadRides();
        }
        return state.rides;
    }

    /**
     * Looks through the athlete's rides folder again. A file's summary (including its best-power
     * curve) is remembered in the cache with the file's size and last change, so only new or changed
     * files are read; that keeps loading fast and memory low even with a thousand rides. Files that
     * are gone are forgotten. In a session there is no folder: the session's rides are returned.
     */
    public List<RideSummary> reloadRides() throws IOException {
        if (session != null) {
            return session.rides(state.settings);
        }
        List<Path> files = TrainingFiles.list(Files.createDirectories(state.ridesFolder));
        Map<String, RideCache.CachedFile> cached = state.cache.files();
        Map<Long, Double> distances = state.cache.editedDistances();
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
                state.cache.storeFile(key, entry);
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
        state.cache.keepOnly(seen);
        if (read > 0) {
            System.out.println("Read " + read + " new or changed training file(s) of " + state.name + ".");
        }
        // IF and TSS are measured against the FTP/CP of the rides in the look-back up to each ride.
        state.rides = RideThreshold.applyTo(List.copyOf(byStart.values()), state.settings.zonesThreshold(),
                state.settings.thresholdDays());
        state.fileByStart = fileOf;
        state.loaded = true;
        return state.rides;
    }

    /**
     * Whether {@code ride} is already in the list from another file (e.g. a FIT and a JSON copy): a
     * ride starting within {@link #SAME_RIDE_WINDOW} that also lasts about as long. Two head units
     * recording at once, or a few-second false start just before the real ride, are kept apart.
     */
    static boolean isSameRide(TreeMap<Long, RideSummary> byStart, RideSummary ride) {
        return isSameRide(byStart, ride.id(), ride.durationSeconds());
    }

    /** The same for a ride of which only the start (epoch ms) and the duration are known. */
    private static boolean isSameRide(TreeMap<Long, RideSummary> byStart, long start, long durationSeconds) {
        long window = SAME_RIDE_WINDOW.toMillis();
        for (RideSummary other : byStart.subMap(start - window, true, start + window, true).values()) {
            long difference = Math.abs(other.durationSeconds() - durationSeconds);
            long allowed = Math.max(SAME_RIDE_WINDOW.toSeconds(), Math.max(other.durationSeconds(), durationSeconds) / 20);
            if (difference <= allowed) {
                return true;
            }
        }
        return false;
    }

    /** Whether a ride that started then (epoch ms) and lasted about this long is in the list, whatever its file. */
    public boolean hasRide(long start, long durationSeconds) throws IOException {
        return isSameRide(ridesByStart(), start, durationSeconds);
    }

    private TreeMap<Long, RideSummary> ridesByStart() throws IOException {
        TreeMap<Long, RideSummary> byStart = new TreeMap<>();
        for (RideSummary ride : rides()) {
            byStart.put(ride.id(), ride);
        }
        return byStart;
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

    /**
     * All recorded data of a ride from the list; null when its file is gone, or in a session when the
     * browser has not sent the ride's file yet (see {@link #openSessionRide}).
     */
    public FitActivity activity(RideSummary ride) throws IOException {
        FitActivity activity;
        if (session != null) {
            activity = session.activity(ride.id());
        } else {
            Path file = state.fileByStart.get(ride.id());
            activity = file == null || !Files.isRegularFile(file) ? null : TrainingFiles.parse(file);
        }
        return activity == null ? null : activity.withEditedDistance(state.cache.editedDistances().get(ride.id()));
    }

    /** Whether the ride is in this athlete's list (the saved rides, or the session's). */
    private boolean hasRide(long rideId) {
        return session != null ? session.contains(rideId) : state.fileByStart.containsKey(rideId);
    }

    /** The rider's notes on a ride from the list ("" when there are none), or null when it is not in the list. */
    public String notes(RideSummary ride) throws IOException {
        return hasRide(ride.id()) ? state.cache.notes(ride.id()) : null;
    }

    /** Saves the rider's notes on a ride from the list; false when it is not in the list. */
    public boolean saveNotes(RideSummary ride, String notes) throws IOException {
        if (!hasRide(ride.id())) {
            return false;
        }
        state.cache.storeNotes(ride.id(), notes);
        return true;
    }

    /**
     * Sets the distance of a ride from the list to one the rider typed in (null = back to the recorded
     * distance) and works out its summary again, so the calendar and dashboard totals use it. The
     * training file itself is not changed. Returns the new summary, or null when the ride's file is gone
     * (in a session: when the browser has not sent the ride's file).
     */
    public RideSummary saveDistance(RideSummary ride, Double kilometers) throws IOException {
        if (session != null) {
            FitActivity activity = session.activity(ride.id());
            if (activity == null) {
                return null;
            }
            state.cache.storeEditedDistance(ride.id(), kilometers);
            session.replace(RideSummary.of(activity.withEditedDistance(kilometers)));
        } else {
            Path file = state.fileByStart.get(ride.id());
            if (file == null || !Files.isRegularFile(file)) {
                return null;
            }
            state.cache.storeEditedDistance(ride.id(), kilometers);
            BasicFileAttributes attributes = Files.readAttributes(file, BasicFileAttributes.class);
            state.cache.storeFile(file.toAbsolutePath().normalize().toString(), readFile(file, attributes.size(),
                    attributes.lastModifiedTime().toMillis(), state.cache.editedDistances()));
            state.loaded = false; // rebuild the ride list from the saved summaries, with the new one
        }
        List<RideSummary> updated = rides();
        int index = RideSummary.indexOf(updated, ride.id());
        return index < 0 ? null : updated.get(index);
    }

    // ---------- Deleting a ride ----------

    /**
     * What deleting a ride from the list does (see {@link #deleteRide}), for the athlete to confirm first.
     *
     * @param inSession whether the ride is one of a session: then the session only forgets it, and its file stays
     *                  in the athlete's own folder
     * @param files     the files the ride is read from, as paths inside the rides folder (in a session: inside the
     *                  folder the athlete chose); more than one when e.g. a FIT and a JSON copy hold the same ride
     * @param notes     whether the rider's notes on the ride are deleted with it (never in a session)
     * @param km        the ride's distance, which no longer counts for its chain, wheelset and tyres
     * @param chain     the name of the chain the ride counts for, or null for none
     * @param wheel     the name of the wheelset the ride counts for, or null for none (e.g. an indoor ride)
     * @param tyre      the name of the set of tyres the ride counts for, or null for none (e.g. an indoor ride)
     */
    public record RideDeletion(boolean inSession, List<String> files, boolean notes, double km, String chain,
                               String wheel, String tyre) {
        public RideDeletion {
            files = List.copyOf(files);
        }

        /** {@code {"inSession", "files", "notes", "km", "chain", "wheel", "tyre"}}, as the web app shows it. */
        public Map<String, Object> toMap() {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("inSession", inSession);
            map.put("files", files);
            map.put("notes", notes);
            map.put("km", km);
            map.put("chain", chain);
            map.put("wheel", wheel);
            map.put("tyre", tyre);
            return map;
        }
    }

    /** What deleting the ride would do (see {@link #deleteRide}), or null when it is not in the list (any more). */
    public RideDeletion rideDeletion(RideSummary ride) throws IOException {
        List<String> files;
        boolean notes;
        if (session != null) {
            String file = session.fileOf(ride.id());
            if (file == null) {
                return null;
            }
            files = List.of(file);
            notes = false;
        } else {
            List<Path> saved = filesOf(ride);
            if (saved.isEmpty()) {
                return null;
            }
            files = saved.stream().map(this::nameInRidesFolder).toList();
            notes = !state.cache.notes(ride.id()).isEmpty();
        }
        EquipmentStore equipment = state.equipment;
        return new RideDeletion(session != null, files, notes, ride.distanceKm(),
                nameOf(equipment.chainOf(ride.id())), nameOf(equipment.wheelCountedFor(ride.id())),
                nameOf(equipment.tyreCountedFor(ride.id())));
    }

    private static String nameOf(BikePart<?> part) {
        return part == null ? null : part.name();
    }

    /**
     * Deletes a ride from the list. A saved ride is deleted from the server: every file in the rides folder that
     * holds it (see {@link #filesOf}), the rider's notes and typed-in distance, and what was chosen for it on the
     * Equipment tab; its km then no longer count for its chain, wheelset and tyres. A ride fetched from another
     * service is not fetched again by later syncs, as the account remembers which rides it handled (see
     * {@link Sync.SyncService}); disconnecting the account forgets that, so connecting it again fetches the ride
     * again. In a session only the session forgets the ride: its file stays in the athlete's own folder, and their
     * notes stay as well, as those belong to the saved ride too.
     *
     * @return false when the ride is not in the list (any more)
     * @throws IOException when a file could not be deleted; the files deleted before stay deleted, and the notes,
     *                     distance and equipment choices are kept
     */
    public boolean deleteRide(RideSummary ride) throws IOException {
        if (session != null) {
            return session.remove(ride.id());
        }
        List<Path> files = filesOf(ride);
        if (files.isEmpty()) {
            return false;
        }
        List<String> names = files.stream().map(this::nameInRidesFolder).toList();
        try {
            for (int index = 0; index < files.size(); index++) {
                try {
                    Files.deleteIfExists(files.get(index));
                } catch (IOException exception) {
                    throw new IOException("Could not delete " + names.get(index), exception);
                }
            }
        } finally {
            state.loaded = false; // the ride list is read again without the deleted files
        }
        state.cache.forgetEdits(ride.id());
        state.equipment.forgetRide(ride.id());
        System.out.println("Deleted the ride of " + state.name + " that started " + Instant.ofEpochMilli(ride.id())
                + ": " + String.join(", ", names));
        return true;
    }

    /**
     * The training files in the rides folder that hold this saved ride: the one it is read from, and every other file
     * of the same ride that is left out of the list for it (see {@link #isSameRide}), e.g. the JSON copy of a ride
     * read from its FIT. Otherwise deleting the ride would only bring that copy into the list in its place. Looks
     * through the folder again first, so a copy put there since the last look is found too. Empty when the ride is
     * not in the list (any more).
     */
    private List<Path> filesOf(RideSummary ride) throws IOException {
        List<RideSummary> rides = reloadRides();
        int index = RideSummary.indexOf(rides, ride.id());
        if (index < 0 || !state.fileByStart.containsKey(ride.id())) {
            return List.of();
        }
        RideSummary listed = rides.get(index);
        TreeMap<Long, RideSummary> onlyThis = new TreeMap<>(Map.of(listed.id(), listed));
        long window = SAME_RIDE_WINDOW.toMillis();
        List<Path> files = new ArrayList<>();
        for (Map.Entry<String, RideCache.CachedFile> entry : new TreeMap<>(state.cache.files()).entrySet()) {
            RideCache.CachedFile cached = entry.getValue();
            Path file = Path.of(entry.getKey());
            if (cached.startTime() == null || cached.summary() == null
                    || Math.abs(cached.startTime() - listed.id()) > window || !file.startsWith(state.ridesFolder)) {
                continue;
            }
            if (cached.startTime() == listed.id() || isSameRide(onlyThis, RideSummary.fromJson(cached.summary()))) {
                files.add(file);
            }
        }
        return files;
    }

    /** A file's path inside the rides folder, e.g. {@code 2026/ride.fit}, without where that folder is on the server. */
    private String nameInRidesFolder(Path file) {
        return state.ridesFolder.relativize(file).toString().replace('\\', '/');
    }

    // ---------- This session only ----------

    /**
     * Reads a training file the browser sent from the athlete's own computer, in memory only, and adds
     * its summary to the session. The file is not kept. {@code fileKey} is the file's path inside the
     * folder the athlete chose, so the browser can find it again to show the ride in full.
     */
    public SessionRides.AddResult addSessionFile(String fileKey, String fileName, byte[] contents) throws IOException {
        SessionRides current = requireSession();
        FitActivity activity;
        try {
            activity = TrainingFiles.parse(fileName, contents);
        } catch (IOException | RuntimeException exception) {
            return new SessionRides.AddResult("failed", readableReason(exception), null);
        }
        if (activity.startTime() == null) {
            return new SessionRides.AddResult("failed", "The file has no start time, so it is not a ride", null);
        }
        long start = activity.startTime().toEpochMilli();
        return current.add(fileKey, RideSummary.of(activity.withEditedDistance(state.cache.editedDistances().get(start))));
    }

    /**
     * Adds summaries the browser kept from an earlier session (worked out by this server then, see
     * {@link #addSessionFile}), so unchanged files need not be sent again. A summary that cannot be
     * read, or of a ride whose distance was typed in (it may have changed since), is not used: its key
     * is returned, and the browser sends that file instead.
     */
    public List<String> addSessionSummaries(Map<String, String> summaryByKey) throws IOException {
        SessionRides current = requireSession();
        Map<Long, Double> distances = state.cache.editedDistances();
        List<String> needFiles = new java.util.ArrayList<>();
        for (Map.Entry<String, String> entry : summaryByKey.entrySet()) {
            RideSummary summary;
            try {
                summary = RideSummary.fromJson(entry.getValue());
            } catch (RuntimeException exception) {
                summary = null;
            }
            if (summary == null || summary.start() == null || distances.containsKey(summary.id())
                    || current.add(entry.getKey(), summary).isFailed()) {
                needFiles.add(entry.getKey());
            }
        }
        return needFiles;
    }

    /**
     * Keeps the file of a ride in the session read, so it can be shown in full (graphs, laps, analysis).
     * False when the file does not hold that ride.
     */
    public boolean openSessionRide(long rideId, String fileName, byte[] contents) throws IOException {
        SessionRides current = requireSession();
        if (!current.contains(rideId)) {
            return false;
        }
        FitActivity activity;
        try {
            activity = TrainingFiles.parse(fileName, contents);
        } catch (IOException | RuntimeException exception) {
            return false;
        }
        if (activity.startTime() == null || activity.startTime().toEpochMilli() != rideId) {
            return false;
        }
        current.open(rideId, activity);
        return true;
    }

    private SessionRides requireSession() {
        if (session == null) {
            throw new IllegalStateException("Not in a session");
        }
        return session;
    }

    // ---------- Uploads (saved rides) ----------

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

    /** Why an upload failed when nothing is wrong with the file itself, so it may work later. */
    public static final String COULD_NOT_SAVE = "Could not save the file on the server";
    /** Why no rides are saved while the rides of a session are shown. */
    public static final String NOT_IN_A_SESSION =
            "Rides are not saved during a session that reads your own files; end it first";
    /** Longest accepted upload file name. */
    private static final int MAX_FILE_NAME_LENGTH = 200;

    /**
     * Saves an uploaded training file in the athlete's rides folder, in the sub-folder named after the
     * ride's year (e.g. {@code 2026/}), so it is shown like every other ride. Nothing is ever
     * overwritten: a file with the same name anywhere in the folder, or the same ride in another file
     * (e.g. the FIT of a ride whose JSON is there), is not saved. A file that cannot be read as a ride
     * is not saved either. The ride list is rebuilt on the next {@link #rides()}, so a batch of uploads
     * only pays for that once. Not in a session: those rides stay on the athlete's computer.
     *
     * @param fileName a name from {@link #uploadFileName}
     */
    public UploadResult importUpload(String fileName, byte[] contents) throws IOException {
        if (session != null) {
            return UploadResult.failed(NOT_IN_A_SESSION);
        }
        for (Path existing : TrainingFiles.list(Files.createDirectories(state.ridesFolder))) {
            if (existing.getFileName().toString().equalsIgnoreCase(fileName)) {
                return UploadResult.exists("A file with this name is already saved");
            }
        }

        // Read the ride before putting anything in the rides folder.
        FitActivity activity;
        try {
            activity = TrainingFiles.parse(fileName, contents);
        } catch (IOException | RuntimeException exception) {
            return UploadResult.failed(readableReason(exception));
        }
        if (activity.startTime() == null) {
            return UploadResult.failed("The file has no start time, so it is not a ride");
        }
        long start = activity.startTime().toEpochMilli();
        RideSummary summary = RideSummary.of(activity.withEditedDistance(state.cache.editedDistances().get(start)));
        TreeMap<Long, RideSummary> byStart = ridesByStart();
        if (byStart.containsKey(start) || isSameRide(byStart, summary)) {
            return UploadResult.exists("This ride is already saved");
        }

        Path target;
        try {
            target = yearFolder(activity).resolve(fileName);
            Files.write(target, contents, java.nio.file.StandardOpenOption.CREATE_NEW); // never replaces
        } catch (java.nio.file.FileAlreadyExistsException exception) {
            return UploadResult.exists("A file with this name is already saved");
        } catch (IOException exception) {
            return UploadResult.failed(COULD_NOT_SAVE);
        }
        BasicFileAttributes attributes = Files.readAttributes(target, BasicFileAttributes.class);
        state.cache.storeFile(target.toAbsolutePath().normalize().toString(), new RideCache.CachedFile(
                attributes.size(), attributes.lastModifiedTime().toMillis(), RideSummary.VERSION, start,
                summary.toJson()));
        state.loaded = false;
        return UploadResult.added();
    }

    /** The sub-folder of the rides folder for this ride's year (e.g. {@code 2026/}), made when missing. */
    private Path yearFolder(FitActivity activity) throws IOException {
        int year = activity.startTime().atZone(java.time.ZoneId.systemDefault()).getYear();
        return Files.createDirectories(state.ridesFolder.resolve(String.valueOf(year)));
    }

    // ---------- Rides entered by hand (saved rides) ----------

    /**
     * Saves a ride entered by hand (see {@link FitActivity#enteredByHand}): one that was not recorded. It is kept
     * in a file of its own ({@link ManualActivityFile}) named after its start, which is saved as an upload of that
     * file ({@link #importUpload}). So it goes in the sub-folder of its year, e.g.
     * {@code 2026/manual-20261228-110000.json}, and is shown, counted and deleted like every other ride; and it is
     * "exists" when a ride at that time is already saved, which is never replaced. Not in a session, as uploads.
     */
    public UploadResult addManualRide(FitActivity activity) throws IOException {
        String contents = ManualActivityFile.write(activity); // refuses a recorded ride
        String fileName = ManualActivityFile.fileName(activity.startTime(), java.time.ZoneId.systemDefault());
        return importUpload(fileName, contents.getBytes(java.nio.charset.StandardCharsets.UTF_8));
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
