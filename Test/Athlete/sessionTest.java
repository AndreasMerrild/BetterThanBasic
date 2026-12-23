package Athlete;

import Application.RideSummary;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** "This session only": rides read from files the browser sends, kept in memory and never saved. */
public class sessionTest {
    private static final Path RIDE = Path.of("Test/Test/2026-01-20-125514-ELEMNT ROAM EFB1-17-0.fit");
    private static final String KEY = "2026/" + RIDE.getFileName();
    private static final String NAME = RIDE.getFileName().toString();

    @TempDir
    Path temp;
    private Athlete saved;
    private Sessions sessions;
    private Athlete inSession;
    private byte[] ride;

    @BeforeEach
    void setUp() throws IOException {
        saved = new Athlete("test", "Test", temp.resolve("app/settings.properties"),
                temp.resolve("app/ride-cache.db"), temp.resolve("app/rides"), null);
        sessions = new Sessions();
        inSession = saved.inSession(sessions.start("test"));
        ride = Files.readAllBytes(RIDE);
    }

    @Test
    void showsTheRideOnlyInTheSessionAndSavesNoFile() throws IOException {
        assertEquals("added", inSession.addSessionFile(KEY, NAME, ride).status());
        assertEquals(1, inSession.rides().size());
        assertEquals(0, saved.rides().size());
        assertEquals(0, countFiles(temp)); // only the cache and settings, no training file anywhere
    }

    @Test
    void addsARideOnce() throws IOException {
        inSession.addSessionFile(KEY, NAME, ride);
        assertEquals("exists", inSession.addSessionFile("copy/" + NAME, NAME, ride).status());
        assertEquals(1, inSession.rides().size());
    }

    @Test
    void refusesWhatIsNotARide() throws IOException {
        assertEquals("failed", inSession.addSessionFile("broken.fit", "broken.fit", new byte[] {1, 2, 3}).status());
    }

    @Test
    void showsARideInFullOnlyOnceItsFileIsSentAgain() throws IOException {
        inSession.addSessionFile(KEY, NAME, ride);
        RideSummary summary = inSession.rides().get(0);
        assertNull(inSession.activity(summary));
        assertEquals(KEY, inSession.session().fileOf(summary.id()));
        assertFalse(inSession.openSessionRide(summary.id() + 1, NAME, ride)); // not that ride
        assertTrue(inSession.openSessionRide(summary.id(), NAME, ride));
        assertNotNull(inSession.activity(summary));
    }

    @Test
    void takesBackASummaryKeptByTheBrowser() throws IOException {
        String summary = inSession.addSessionFile(KEY, NAME, ride).summaryJson();
        Athlete next = saved.inSession(sessions.start("test"));
        assertEquals(List.of(), next.addSessionSummaries(Map.of(KEY, summary)));
        assertEquals(1, next.rides().size());
        assertEquals(List.of("bad.fit"), next.addSessionSummaries(Map.of("bad.fit", "not json")));
    }

    @Test
    void asksForTheFileOfARideWhoseDistanceWasTypedIn() throws IOException {
        String summary = inSession.addSessionFile(KEY, NAME, ride).summaryJson();
        RideSummary first = inSession.rides().get(0);
        inSession.openSessionRide(first.id(), NAME, ride);
        assertEquals(42.0, inSession.saveDistance(first, 42.0).distanceKm(), 0.001);
        Athlete next = saved.inSession(sessions.start("test"));
        assertEquals(List.of(KEY), next.addSessionSummaries(Map.of(KEY, summary)));
    }

    @Test
    void forgetsTheRidesWhenTheSessionEnds() {
        String id = inSession.session().id();
        assertNotNull(sessions.get(id));
        sessions.end(id);
        assertNull(sessions.get(id));
    }

    @Test
    void keepsSessionsToTheirAthleteAndSavesNoUploads() throws IOException {
        SessionRides other = sessions.start("someone-else");
        assertThrows(IllegalArgumentException.class, () -> saved.inSession(other));
        assertEquals("failed", inSession.importUpload(NAME, ride).status());
    }

    private static long countFiles(Path folder) throws IOException {
        try (Stream<Path> files = Files.walk(folder)) {
            return files.filter(Files::isRegularFile)
                    .filter(file -> file.toString().endsWith(".fit") || file.toString().endsWith(".json"))
                    .count();
        }
    }
}
