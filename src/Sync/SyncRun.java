package Sync;

import Athlete.Athlete;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One sync: goes through the rides a service lists, latest first, and saves the ones the athlete does not have
 * yet, like uploads. It goes in small steps ({@link #step}), each at most one page of the list or one ride, as the
 * server handles one request at a time and the other pages have to keep working meanwhile.
 *
 * Every ride that is done is remembered at once ({@link SyncAccount#handled}), so a sync that stops halfway goes
 * on where it was. Rides the athlete already has, e.g. from uploading them, are recognised by their start and
 * duration without fetching them.
 */
final class SyncRun {
    /** A ride without a file may still get one, but after this long it is no longer asked for. */
    private static final Duration FILE_MAY_COME = Duration.ofDays(14);
    private static final int MAX_PROBLEMS = 10;

    private final Athlete athlete;
    private final SyncProvider provider;
    private final SyncApp app;
    private final SyncStore accounts;
    /** Whether the sync before this one missed nothing, so this one can stop at the rides it already knows. */
    private final boolean onlyLatest;

    private final Deque<SyncRide> waiting = new ArrayDeque<>();
    private int nextPage = 1;
    private boolean listed;
    private boolean finished;
    private long waitSeconds;
    /** Whether a ride could not be fetched, so the next sync has to look at all of them again. */
    private boolean missed;

    private int added;
    private int exists;
    private int failed;
    private final List<String> problems = new ArrayList<>();
    /** When the last new ride on the pages read so far started. */
    private Instant lastListed;

    SyncRun(Athlete athlete, SyncProvider provider, SyncApp app, SyncStore accounts) throws IOException {
        this.athlete = athlete;
        this.provider = provider;
        this.app = app;
        this.accounts = accounts;
        this.onlyLatest = account().complete();
    }

    /** Does the next bit of the sync. When the service allows no more requests now, nothing changes but the wait. */
    void step() throws IOException, SyncException {
        waitSeconds = 0;
        try {
            if (!waiting.isEmpty()) {
                fetchRide();
            } else if (!listed) {
                listRides();
            }
        } catch (SyncException exception) {
            if (exception.kind() != SyncException.Kind.LIMIT) {
                throw exception;
            }
            waitSeconds = exception.waitSeconds();
            return;
        }
        if (listed && waiting.isEmpty()) {
            save(account().finished(System.currentTimeMillis(), !missed));
            finished = true;
        }
    }

    boolean isFinished() {
        return finished;
    }

    /**
     * {@code {running, waitSeconds, added, exists, failed, problems, reached}}, for the sync page; {@code reached}
     * is when the ride it is at now started, or null before there is one.
     */
    Map<String, Object> toMap() {
        Instant reached = waiting.isEmpty() ? lastListed : waiting.element().start();
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("running", !finished);
        map.put("waitSeconds", waitSeconds);
        map.put("added", added);
        map.put("exists", exists);
        map.put("failed", failed);
        map.put("problems", problems);
        map.put("reached", reached == null ? null : reached.toEpochMilli());
        return map;
    }

    /** Reads the next page of the list and puts its new rides in the queue. */
    private void listRides() throws IOException, SyncException {
        SyncPage page = provider.rides(tokens(), nextPage);
        nextPage++;
        SyncAccount account = account();
        boolean anyKnown = false;
        boolean anyNew = false;
        for (SyncRide ride : page.rides()) {
            if (account.handled().contains(ride.id())) {
                anyKnown = true;
                continue;
            }
            anyNew = true;
            lastListed = ride.start();
            if (athlete.hasRide(ride.start().toEpochMilli(), ride.durationSeconds())) {
                exists++;
                account = account.withHandled(ride.id());
            } else {
                waiting.add(ride);
            }
        }
        listed = page.last() || (onlyLatest && anyKnown && !anyNew);
        save(account);
    }

    /** Fetches and saves the first ride in the queue. */
    private void fetchRide() throws IOException, SyncException {
        SyncRide ride = waiting.element();
        byte[] file;
        try {
            file = provider.download(tokens(), ride);
        } catch (SyncException exception) {
            if (exception.kind() != SyncException.Kind.REFUSED) {
                throw exception; // not about this ride: it stays in the queue
            }
            waiting.remove();
            missed = true;
            addProblem(ride, exception.getMessage());
            return;
        }
        waiting.remove();
        if (file == null) {
            if (ride.start().isBefore(Instant.now().minus(FILE_MAY_COME))) {
                save(account().withHandled(ride.id()));
            }
            return;
        }
        Athlete.UploadResult result = athlete.importUpload(fileName(ride), file);
        if (Athlete.COULD_NOT_SAVE.equals(result.error())) {
            throw new SyncException(SyncException.Kind.UNAVAILABLE, result.error());
        }
        if (result.isFailed()) {
            addProblem(ride, result.error()); // fetching the same file again would not help
        } else if (result.status().equals("added")) {
            added++;
        } else {
            exists++;
        }
        save(account().withHandled(ride.id()));
    }

    /**
     * E.g. {@code 2026-01-20-wahoo-56519.fit}. Not the service's own name for the file: two rides can have the same
     * one there, and then the second would be taken for the first.
     */
    private String fileName(SyncRide ride) {
        return Athlete.uploadFileName(day(ride) + "-" + provider.id() + "-" + ride.id() + ".fit");
    }

    private void addProblem(SyncRide ride, String reason) {
        failed++;
        if (problems.size() < MAX_PROBLEMS) {
            problems.add(day(ride) + ": " + reason);
        }
    }

    private static LocalDate day(SyncRide ride) {
        return LocalDate.ofInstant(ride.start(), ZoneOffset.UTC);
    }

    /** The account's tokens, new ones when they have expired; those are saved at once, as the old ones stop working. */
    private SyncTokens tokens() throws IOException, SyncException {
        SyncAccount account = account();
        if (!account.isConnected()) {
            throw new SyncException(SyncException.Kind.LOGIN, "Not connected to " + provider.name());
        }
        SyncTokens tokens = provider.oauth().valid(app, account.tokens());
        if (tokens != account.tokens()) {
            save(account.withTokens(tokens));
        }
        return tokens;
    }

    private SyncAccount account() throws IOException {
        return accounts.read(provider, SyncAccount::fromMap, SyncAccount.NONE);
    }

    private void save(SyncAccount account) throws IOException {
        accounts.save(provider, account.toMap());
    }
}
