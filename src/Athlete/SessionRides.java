package Athlete;

import Application.RideSummary;
import Application.RideThreshold;
import Fit.FitActivity;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The rides of one "this session only" visit: the athlete's browser reads the training files from
 * their own computer and sends them one by one; the server works out each ride's summary and keeps
 * only that, in memory. The files themselves are never saved, and everything here is forgotten when
 * the session ends (see {@link Sessions}).
 *
 * To show one ride in full, the browser sends that ride's file again; it is kept read (parsed) for
 * the few rides opened last ({@link #OPEN_RIDES}).
 */
public final class SessionRides {
    /** Most rides one session may hold, so one visit cannot fill the server's memory. */
    public static final int MAX_RIDES = 10_000;
    /** How many opened rides are kept read, so going back and forth between rides needs no new upload. */
    static final int OPEN_RIDES = 3;

    /** What happened to a file or summary sent in a session: "added", "exists" or "failed" (with the reason). */
    public record AddResult(String status, String error, String summaryJson) {
        public boolean isFailed() {
            return status.equals("failed");
        }
    }

    private final String id;
    private final String athleteId;
    private volatile long lastUsed = System.currentTimeMillis();
    /** Every ride's summary by start time, without IF/TSS against the other rides (see {@link #rides}). */
    private final TreeMap<Long, RideSummary> byStart = new TreeMap<>();
    /** Ride id → the file it was read from, as the browser names it (its path inside the chosen folder). */
    private final Map<Long, String> fileOf = new HashMap<>();
    private final Map<Long, FitActivity> open = new LinkedHashMap<>(OPEN_RIDES, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, FitActivity> eldest) {
            return size() > OPEN_RIDES;
        }
    };
    private List<RideSummary> rides;
    private AthleteSettings ridesSettings;

    SessionRides(String id, String athleteId) {
        this.id = id;
        this.athleteId = athleteId;
    }

    public String id() {
        return id;
    }

    public String athleteId() {
        return athleteId;
    }

    long lastUsed() {
        return lastUsed;
    }

    void touch() {
        lastUsed = System.currentTimeMillis();
    }

    public int size() {
        return byStart.size();
    }

    /**
     * Adds a ride's summary read from the file {@code fileKey}. A ride already in the session (the
     * same start, or e.g. the FIT and the JSON of one ride) is not added twice.
     */
    synchronized AddResult add(String fileKey, RideSummary summary) {
        String json = summary.toJson();
        if (summary.start() == null) {
            return new AddResult("failed", "The file has no start time, so it is not a ride", null);
        }
        if (byStart.containsKey(summary.id()) || Athlete.isSameRide(byStart, summary)) {
            return new AddResult("exists", "This ride is already in the session", json);
        }
        if (byStart.size() >= MAX_RIDES) {
            return new AddResult("failed", "A session can hold at most " + MAX_RIDES + " rides", null);
        }
        byStart.put(summary.id(), summary);
        fileOf.put(summary.id(), fileKey);
        rides = null;
        return new AddResult("added", null, json);
    }

    /** Puts a ride's summary worked out again (e.g. after a typed-in distance) in place of the old one. */
    synchronized void replace(RideSummary summary) {
        if (byStart.containsKey(summary.id())) {
            byStart.put(summary.id(), summary);
            rides = null;
        }
    }

    /**
     * Forgets a ride: its summary, which file it was read from and, when opened, its records. The file itself
     * stays in the athlete's folder. False when the ride is not in the session.
     */
    synchronized boolean remove(long rideId) {
        if (byStart.remove(rideId) == null) {
            return false;
        }
        fileOf.remove(rideId);
        open.remove(rideId);
        rides = null;
        return true;
    }

    public synchronized boolean contains(long rideId) {
        return byStart.containsKey(rideId);
    }

    /** The file the ride was read from (its path inside the folder the athlete chose), or null. */
    public synchronized String fileOf(long rideId) {
        return fileOf.get(rideId);
    }

    /** Keeps a ride's file read so it can be shown in full; only the last {@link #OPEN_RIDES} are kept. */
    synchronized void open(long rideId, FitActivity activity) {
        open.put(rideId, activity);
    }

    /** All recorded data of an opened ride, or null when its file was not sent (or was opened too long ago). */
    synchronized FitActivity activity(long rideId) {
        return open.get(rideId);
    }

    public synchronized boolean isOpen(long rideId) {
        return open.containsKey(rideId);
    }

    /**
     * Every ride's summary, oldest first, with IF and TSS measured against the FTP/CP of the rides in
     * the look-back up to each ride (the same as for saved rides). Worked out again only after rides
     * were added or the settings changed.
     */
    synchronized List<RideSummary> rides(AthleteSettings settings) {
        if (rides == null || !settings.equals(ridesSettings)) {
            rides = RideThreshold.applyTo(List.copyOf(byStart.values()), settings.zonesThreshold(),
                    settings.thresholdDays());
            ridesSettings = settings;
        }
        return rides;
    }
}
