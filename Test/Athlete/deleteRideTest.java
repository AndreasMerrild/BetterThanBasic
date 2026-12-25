package Athlete;

import Application.RideSummary;
import Equipment.EquipmentStore;
import Sync.FakeWahoo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Deleting a ride from the ride page: a saved ride is deleted from the server with every copy of it and what was
 * typed in or chosen for it; in a session only the session forgets it.
 */
public class deleteRideTest {
    private static final Instant START = Instant.parse("2026-03-10T09:00:00Z");
    private static final String NAME = "2026-03-10-ride.fit";

    @TempDir
    Path temp;
    private Path folder;
    private Athlete athlete;
    private byte[] ride;

    @BeforeEach
    void setUp() throws IOException {
        folder = temp.resolve("app/rides");
        athlete = new Athlete("test", "Test", temp.resolve("app/settings.properties"),
                temp.resolve("app/ride-cache.db"), folder, null);
        ride = FakeWahoo.fitFile(START, 60);
    }

    /** The only ride in the list. */
    private RideSummary onlyRide() throws IOException {
        List<RideSummary> rides = athlete.rides();
        assertEquals(1, rides.size());
        return rides.get(0);
    }

    @Test
    void deletesTheFileFromTheServerAndTheRideFromTheList() throws IOException {
        assertEquals("added", athlete.importUpload(NAME, ride).status());
        RideSummary saved = onlyRide();

        assertTrue(athlete.deleteRide(saved));
        assertEquals(0, athlete.rides().size());
        assertEquals(0, countFiles());
        assertFalse(athlete.deleteRide(saved)); // already gone
        assertNull(athlete.rideDeletion(saved));
    }

    @Test
    void keepsTheOtherRides() throws IOException {
        athlete.importUpload(NAME, ride);
        athlete.importUpload("2026-03-11-ride.fit", FakeWahoo.fitFile(START.plusSeconds(86_400), 45));
        // A short false start just before the ride, recorded on its own: another ride, not a copy.
        athlete.importUpload("2026-03-10-false-start.fit", FakeWahoo.fitFile(START.minusSeconds(60), 1));
        List<RideSummary> rides = athlete.rides();
        assertEquals(3, rides.size());
        RideSummary toDelete = rides.get(RideSummary.indexOf(rides, START.toEpochMilli()));

        assertTrue(athlete.deleteRide(toDelete));
        List<RideSummary> left = athlete.rides();
        assertEquals(2, left.size());
        assertEquals(-1, RideSummary.indexOf(left, START.toEpochMilli()));
        assertEquals(2, countFiles());
    }

    @Test
    void deletesEveryCopyOfTheRideSoNoneTakesItsPlace() throws IOException {
        athlete.importUpload(NAME, ride);
        // Copies put in the folder by hand: the same file, and one whose recording starts 30 s later.
        Files.createDirectories(folder.resolve("copies"));
        Files.write(folder.resolve("copies/same ride.fit"), ride);
        Files.write(folder.resolve("copies/started later.fit"), FakeWahoo.fitFile(START.plusSeconds(30), 60));
        RideSummary saved = onlyRide();

        Athlete.RideDeletion deletion = athlete.rideDeletion(saved);
        assertNotNull(deletion);
        assertFalse(deletion.inSession());
        assertEquals(List.of("2026/" + NAME, "copies/same ride.fit", "copies/started later.fit"), deletion.files());

        assertTrue(athlete.deleteRide(saved));
        assertEquals(0, athlete.rides().size());
        assertEquals(0, countFiles());
    }

    @Test
    void tellsWhatTheDeletionDoes() throws IOException {
        athlete.importUpload(NAME, ride);
        RideSummary saved = onlyRide();
        EquipmentStore equipment = athlete.equipment();
        equipment.addBike("Road");
        equipment.addChain("1", "Chain A", 0, false, null, 0);
        equipment.useChain("1", 0);

        Athlete.RideDeletion before = athlete.rideDeletion(saved);
        assertFalse(before.notes());
        assertEquals(List.of("2026/" + NAME), before.files());
        assertEquals(saved.distanceKm(), before.km());
        assertEquals("Chain A", before.chain());
        assertNull(before.wheel());
        assertNull(before.tyre());

        athlete.saveNotes(saved, "Felt good");
        assertTrue(athlete.rideDeletion(saved).notes());
        assertEquals(1, countFiles()); // asking deletes nothing
    }

    @Test
    void forgetsTheNotesDistanceAndEquipmentChosenForTheRide() throws IOException {
        athlete.importUpload(NAME, ride);
        RideSummary saved = onlyRide();
        EquipmentStore equipment = athlete.equipment();
        equipment.addBike("Road");
        equipment.addBike("Gravel");
        athlete.saveNotes(saved, "Felt good");
        athlete.saveDistance(saved, 42.0);
        equipment.chooseRideBike(saved.id(), "2");
        equipment.chooseRideIndoorOutdoor(saved.id(), "indoor");

        assertTrue(athlete.deleteRide(saved));

        // Uploading the same file again gives the ride as recorded, with nothing of before.
        assertEquals("added", athlete.importUpload(NAME, ride).status());
        RideSummary again = onlyRide();
        assertEquals(saved.id(), again.id());
        assertEquals("", athlete.notes(again));
        assertTrue(Math.abs(again.distanceKm() - 42.0) > 1);
        assertEquals(EquipmentStore.AUTOMATIC, equipment.rideBikeChoice(again.id()));
        assertEquals(EquipmentStore.AUTOMATIC, equipment.rideIndoorOutdoorChoice(again.id()));
        assertEquals(2, equipment.bikes().size()); // the equipment itself stays
    }

    @Test
    void leavesTheEquipmentFileAloneWhenNothingWasChosen() throws IOException {
        athlete.importUpload(NAME, ride);
        assertTrue(athlete.deleteRide(onlyRide()));
        assertFalse(Files.exists(temp.resolve("app/equipment.json")));
    }

    @Test
    void inASessionOnlyTheSessionForgetsTheRide() throws IOException {
        Sessions sessions = new Sessions();
        Athlete inSession = athlete.inSession(sessions.start("test"));
        String key = "2026/" + NAME;
        assertEquals("added", inSession.addSessionFile(key, NAME, ride).status());
        RideSummary sessionRide = inSession.rides().get(0);
        assertTrue(inSession.openSessionRide(sessionRide.id(), NAME, ride));
        inSession.saveNotes(sessionRide, "Felt good");

        Athlete.RideDeletion deletion = inSession.rideDeletion(sessionRide);
        assertTrue(deletion.inSession());
        assertEquals(List.of(key), deletion.files());
        assertFalse(deletion.notes());

        assertTrue(inSession.deleteRide(sessionRide));
        assertEquals(0, inSession.rides().size());
        assertNull(inSession.session().fileOf(sessionRide.id()));
        assertNull(inSession.activity(sessionRide));
        assertFalse(inSession.deleteRide(sessionRide));

        // The file is still the athlete's: read again, the ride is back with its notes.
        Athlete next = athlete.inSession(sessions.start("test"));
        assertEquals("added", next.addSessionFile(key, NAME, ride).status());
        assertEquals("Felt good", next.notes(next.rides().get(0)));
    }

    private long countFiles() throws IOException {
        try (Stream<Path> files = Files.walk(folder)) {
            return files.filter(Files::isRegularFile).count();
        }
    }
}
