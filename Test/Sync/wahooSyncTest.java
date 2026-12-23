package Sync;

import Athlete.Athlete;
import Athlete.Athletes;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Fetching rides from a Wahoo account: every new ride once, whatever stops it on the way. */
public class wahooSyncTest {
    private static final Instant JANUARY = Instant.parse("2026-01-10T09:00:00Z");
    private static final String REDIRECT = "http://localhost:8080/api/sync/callback";

    @TempDir
    Path data;
    private FakeWahoo wahoo;
    private Athlete athlete;
    private SyncService sync;

    @BeforeEach
    void setUp() throws IOException {
        wahoo = new FakeWahoo();
        restartProgram();
        sync.saveApp("wahoo", new SyncApp(FakeWahoo.CLIENT_ID, null, REDIRECT));
    }

    @AfterEach
    void stop() {
        wahoo.close();
    }

    private void restartProgram() throws IOException {
        Athletes athletes = new Athletes(data);
        athlete = athletes.get(null);
        sync = new SyncService(athletes, List.of(new WahooProvider(wahoo.address())));
    }

    /** Ride {@code number} starts on that day of January (counting on into February and later). */
    private static Instant day(int number) {
        return JANUARY.plus(Duration.ofDays(number - 10));
    }

    // ---- Logging in ----

    /** Logs in like a browser: opens the page and returns the address Wahoo sends it to. */
    private String logIn() throws Exception {
        String page = sync.startLogin(athlete, "wahoo");
        return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(page)).build(),
                HttpResponse.BodyHandlers.discarding()).headers().firstValue("Location").orElseThrow();
    }

    private void connect() throws Exception {
        String address = logIn();
        assertTrue(address.startsWith(REDIRECT + "?"));
        Map<String, String> answer = FakeWahoo.fields(address.substring(address.indexOf('?') + 1));
        assertEquals(athlete.id(), sync.finishLogin(answer.get("state"), answer.get("code"), null));
        assertNull(service().get("problem"));
        wahoo.requests.clear();
    }

    private Map<String, Object> service() throws IOException {
        return sync.services(athlete, "localhost:8080/api/sync/callback").get(0);
    }

    @Test
    void connectsTheAccountOfTheAthlete() throws Exception {
        assertEquals(false, service().get("connected"));
        connect();
        assertEquals(true, service().get("connected"));
        assertEquals("Test Rider", service().get("account"));
        restartProgram();
        assertEquals(true, service().get("connected"));
    }

    @Test
    void aLoginWorksOnceAndOnlyWhenItWasStartedHere() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> sync.finishLogin("made-up", "code-1", null));
        assertThrows(IllegalArgumentException.class, () -> sync.finishLogin(null, "code-1", null));
        String address = logIn();
        Map<String, String> answer = FakeWahoo.fields(address.substring(address.indexOf('?') + 1));
        sync.finishLogin(answer.get("state"), answer.get("code"), null);
        assertThrows(IllegalArgumentException.class,
                () -> sync.finishLogin(answer.get("state"), answer.get("code"), null));
    }

    @Test
    void tellsWhyALoginDidNotWork() throws Exception {
        String state = FakeWahoo.fields(sync.startLogin(athlete, "wahoo").replaceFirst("^.*\\?", "")).get("state");
        sync.finishLogin(state, null, "access_denied");
        assertEquals("Could not connect: Wahoo gave no access (access_denied)", service().get("problem"));

        sync.saveApp("wahoo", new SyncApp("wrong-client", null, REDIRECT));
        String address = logIn();
        Map<String, String> answer = FakeWahoo.fields(address.substring(address.indexOf('?') + 1));
        sync.finishLogin(answer.get("state"), answer.get("code"), null);
        assertEquals("Could not connect: Wahoo answered 401: Client authentication failed", service().get("problem"));
        assertEquals(false, service().get("connected"));
    }

    @Test
    void neverShowsTheSecretAndKeepsItWhenOnlyTheAddressChanges() throws Exception {
        sync.saveApp("wahoo", new SyncApp("id", "top-secret", REDIRECT));
        sync.saveApp("wahoo", new SyncApp("id", "", "https://localhost:8080/api/sync/callback"));
        assertFalse(service().toString().contains("top-secret"));
        assertEquals(Map.of("clientId", "id", "hasSecret", true,
                "redirectAddress", "https://localhost:8080/api/sync/callback"), service().get("app"));
        sync.saveApp("wahoo", new SyncApp("another", "", REDIRECT));
        assertEquals(false, ((Map<?, ?>) service().get("app")).get("hasSecret"));
        assertThrows(IllegalArgumentException.class, () -> new SyncApp("", null, REDIRECT));
        assertThrows(IllegalArgumentException.class, () -> new SyncApp("id", null, "localhost"));
    }

    // ---- Fetching rides ----

    private Map<String, Object> syncAll() throws IOException, SyncException {
        Map<String, Object> progress = sync.start(athlete, "wahoo");
        for (int steps = 0; Boolean.TRUE.equals(progress.get("running")); steps++) {
            assertTrue(steps < 500, "the sync never ends");
            progress = sync.step(athlete, "wahoo");
        }
        return progress;
    }

    private static void assertCounts(int added, int exists, int failed, Map<String, Object> progress) {
        assertEquals(List.of(added, exists, failed),
                List.of(progress.get("added"), progress.get("exists"), progress.get("failed")), progress.toString());
    }

    private long savedFiles() throws IOException {
        try (Stream<Path> files = Files.walk(athlete.ridesFolder())) {
            return files.filter(Files::isRegularFile).count();
        }
    }

    @Test
    void savesEveryRideOnceAndThenOnlyTheNewOnes() throws Exception {
        for (int ride = 1; ride <= 65; ride++) { // three pages
            wahoo.addRide(ride, day(ride), 20);
        }
        connect();
        assertCounts(65, 0, 0, syncAll());
        assertEquals(65, athlete.rides().size());
        assertTrue(Files.isRegularFile(athlete.ridesFolder().resolve("2026/2026-01-01-wahoo-1.fit")));
        assertNotNull(service().get("lastSync"));
        assertEquals(3, wahoo.count("GET /v1/"));

        wahoo.requests.clear();
        assertCounts(0, 0, 0, syncAll());
        assertEquals(List.of("GET /v1/workouts?page=1"), wahoo.requests);

        wahoo.requests.clear();
        wahoo.addRide(66, day(66), 20);
        restartProgram();
        assertCounts(1, 0, 0, syncAll());
        assertEquals(2, wahoo.count("GET /v1/")); // up to the first page without anything new
        assertEquals(66, athlete.rides().size());
    }

    @Test
    void doesNotFetchRidesThatWereUploaded() throws Exception {
        byte[] file = wahoo.addRide(1, day(1), 60);
        wahoo.addRide(2, day(2), 60);
        athlete.importUpload("my own name.fit", file);
        connect();
        assertCounts(1, 1, 0, syncAll());
        assertEquals(1, wahoo.count("GET /files/"));
        assertEquals(2, savedFiles());
    }

    @Test
    void leavesOutWhatIsNotAFinishedBikeRide() throws Exception {
        wahoo.addRide(1, day(1), 30);
        wahoo.addWorkout(2, day(2), 30, 1, FakeWahoo.fitFile(day(2), 30)); // running
        wahoo.addWorkout(3, Instant.now().plus(Duration.ofDays(3)), 30, 0, null); // planned
        wahoo.addWorkout(4, day(4), 30, 0, null); // planned, but never ridden
        wahoo.linksInList = false;
        connect();
        assertCounts(1, 0, 0, syncAll());
        wahoo.requests.clear();
        assertCounts(0, 0, 0, syncAll());
        assertEquals(1, wahoo.requests.size()); // number 4 is not asked for again
    }

    @Test
    void waitsForTheFileOfARecentRide() throws Exception {
        Instant yesterday = Instant.now().minus(Duration.ofDays(1)).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        wahoo.addWorkout(1, yesterday, 30, 0, null);
        connect();
        assertCounts(0, 0, 0, syncAll());
        wahoo.addRide(2, yesterday, 30); // the same ride, now with its file
        assertCounts(1, 0, 0, syncAll());
    }

    @Test
    void asksForTheFileWhenTheListDoesNotTell() throws Exception {
        wahoo.addRide(1, day(1), 30);
        wahoo.linksInList = false;
        connect();
        assertCounts(1, 0, 0, syncAll());
        assertEquals(1, wahoo.count("GET /v1/workouts/1"));
    }

    @Test
    void goesOnAfterTheLimitOnRequests() throws Exception {
        for (int ride = 1; ride <= 4; ride++) {
            wahoo.addRide(ride, day(ride), 20);
        }
        wahoo.linksInList = false; // so each ride takes a request
        connect();
        wahoo.requestsLeft = 3;
        Map<String, Object> progress = sync.start(athlete, "wahoo");
        while (progress.get("waitSeconds").equals(0L)) {
            progress = sync.step(athlete, "wahoo");
        }
        assertEquals(120L, progress.get("waitSeconds"));
        assertEquals(true, progress.get("running"));
        assertCounts(2, 0, 0, progress);
        wahoo.requestsLeft = Integer.MAX_VALUE;
        while (Boolean.TRUE.equals(progress.get("running"))) {
            progress = sync.step(athlete, "wahoo");
        }
        assertCounts(4, 0, 0, progress);
    }

    @Test
    void tellsHowFarItIs() throws Exception {
        for (int ride = 1; ride <= 3; ride++) {
            wahoo.addRide(ride, day(ride), 20);
        }
        connect();
        assertNull(sync.start(athlete, "wahoo").get("reached"));
        assertEquals(day(3).toEpochMilli(), sync.step(athlete, "wahoo").get("reached")); // listed, latest first
        assertEquals(day(2).toEpochMilli(), sync.step(athlete, "wahoo").get("reached"));
        assertEquals(day(1).toEpochMilli(), sync.step(athlete, "wahoo").get("reached"));
        assertEquals(false, sync.step(athlete, "wahoo").get("running"));
    }

    @Test
    void missesNoRideWhenASyncStopsHalfway() throws Exception {
        for (int ride = 1; ride <= 35; ride++) {
            wahoo.addRide(ride, day(ride), 20);
        }
        connect();
        syncAll();
        for (int ride = 36; ride <= 75; ride++) { // 40 new ones: more than a page
            wahoo.addRide(ride, day(ride), 20);
        }
        sync.start(athlete, "wahoo");
        for (int step = 0; step < 31; step++) { // the first page and its 30 rides
            sync.step(athlete, "wahoo");
        }
        assertEquals(65, savedFiles());
        restartProgram();
        assertThrows(IllegalArgumentException.class, () -> sync.step(athlete, "wahoo"));
        assertCounts(10, 0, 0, syncAll());
        assertEquals(75, athlete.rides().size());
    }

    @Test
    void triesAMissingFileAgainNextTime() throws Exception {
        wahoo.addRide(1, day(1), 20);
        byte[] file = wahoo.addRide(2, day(2), 20);
        wahoo.addRide(3, day(3), 20);
        wahoo.loseFile(2);
        connect();
        Map<String, Object> progress = syncAll();
        assertCounts(2, 0, 1, progress);
        assertEquals(List.of("2026-01-02: Wahoo answered 404"), progress.get("problems"));
        wahoo.restoreFile(2, file);
        assertCounts(1, 0, 0, syncAll());
    }

    @Test
    void reportsAFileThatIsNoRideOnlyOnce() throws Exception {
        wahoo.addWorkout(1, day(1), 20, 0, new byte[] {1, 2, 3});
        connect();
        assertCounts(0, 0, 1, syncAll());
        assertCounts(0, 0, 0, syncAll());
        assertEquals(0, savedFiles());
    }

    // ---- The login later on ----

    @Test
    void replacesTokensThatHaveExpired() throws Exception {
        wahoo.addRide(1, day(1), 20);
        wahoo.addRide(2, day(2), 20);
        wahoo.linksInList = false;
        wahoo.expiresInSeconds = 1; // within the margin, so before every request
        connect();
        assertCounts(2, 0, 0, syncAll());
        assertEquals(3, wahoo.count("POST /oauth/token"));
        restartProgram();
        assertCounts(0, 0, 0, syncAll()); // the last tokens were saved
    }

    @Test
    void asksToConnectAgainWhenTheAccessIsTakenAway() throws Exception {
        wahoo.addRide(1, day(1), 20);
        connect();
        syncAll();
        wahoo.revoke();
        SyncException refused = assertThrows(SyncException.class, this::syncAll);
        assertTrue(refused.getMessage().startsWith("Wahoo no longer accepts the login."), refused.getMessage());
        assertEquals(false, service().get("connected"));
        wahoo.addRide(2, day(2), 20);
        connect();
        assertCounts(1, 0, 0, syncAll()); // still knows the first ride
    }

    @Test
    void forgetsTheAccountButKeepsTheRidesWhenDisconnected() throws Exception {
        wahoo.addRide(1, day(1), 20);
        connect();
        syncAll();
        sync.disconnect(athlete, "wahoo");
        assertTrue(wahoo.loggedOut);
        assertEquals(false, service().get("connected"));
        assertNull(service().get("problem"));
        assertFalse(Files.readString(data.resolve("athletes/default/sync.json")).contains("access"));
        assertEquals(1, athlete.rides().size());
        connect();
        assertCounts(0, 1, 0, syncAll());
        assertEquals(0, wahoo.count("GET /files/"));
    }

    @Test
    void disconnectsHereEvenWhenWahooCannotBeReached() throws Exception {
        connect();
        wahoo.close();
        sync.disconnect(athlete, "wahoo");
        assertEquals(false, service().get("connected"));
        assertTrue(service().get("problem").toString().startsWith("Disconnected here, but"));
    }

    @Test
    void savesNothingWhileTheRidesOfASessionAreShown() throws Exception {
        connect();
        Athlete inSession = athlete.inSession(new Athletes(data).sessions().start(athlete.id()));
        assertThrows(IllegalArgumentException.class, () -> sync.start(inSession, "wahoo"));
    }
}
