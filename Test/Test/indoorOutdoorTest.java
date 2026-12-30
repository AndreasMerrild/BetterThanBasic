package Test;

import Application.EquipmentView;
import Application.RideSummary;
import Equipment.EquipmentStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** The indoor/outdoor standard, set from a moment on like a chain put in use, and the choice for a single ride. */
public class indoorOutdoorTest {
    @TempDir
    Path folder;
    private Path file;
    private EquipmentStore store;

    @BeforeEach
    void setUp() {
        file = folder.resolve("equipment.json");
        store = new EquipmentStore(file);
    }

    @Test
    void ridesAreOutdoorUntilAnotherStandardIsSet() throws IOException {
        assertEquals("outdoor", store.indoorOutdoorStandard());
        assertEquals("outdoor", store.indoorOutdoorOf(1000));
        assertEquals("auto", store.rideIndoorOutdoorChoice(1000));
    }

    @Test
    void theStandardHoldsFromTheMomentItIsSet() throws IOException {
        store.setIndoorOutdoorStandard("indoor", 2000);
        store.setIndoorOutdoorStandard("indoor", 2500); // already the standard: no new switch
        store.setIndoorOutdoorStandard("outdoor", 3000);
        assertEquals("outdoor", store.indoorOutdoorOf(1999));
        assertEquals("indoor", store.indoorOutdoorOf(2000));
        assertEquals("indoor", store.indoorOutdoorOf(2999));
        assertEquals("outdoor", store.indoorOutdoorOf(3000));
        assertEquals("outdoor", store.indoorOutdoorStandard());
        assertEquals("indoor", new EquipmentStore(file).indoorOutdoorOf(2500)); // remembered in the file
    }

    @Test
    void aRideCanBeChosenOtherwiseAndPutBackToAutomatic() throws IOException {
        store.setIndoorOutdoorStandard("indoor", 2000);
        store.chooseRideIndoorOutdoor(2500, "outdoor");
        store.chooseRideIndoorOutdoor(1000, "indoor");
        store = new EquipmentStore(file);
        assertEquals("outdoor", store.indoorOutdoorOf(2500));
        assertEquals("indoor", store.automaticIndoorOutdoorOf(2500)); // what it would be without the choice
        assertEquals("indoor", store.indoorOutdoorOf(1000));
        store.chooseRideIndoorOutdoor(2500, "auto");
        assertEquals("indoor", store.indoorOutdoorOf(2500));
    }

    @Test
    void choosingForARideKeepsItsChainAndTheChains() throws IOException {
        store.addBike("Bike");
        store.addChain("1", "Chain A", 100, false, null, 0);
        store.chooseRideChain(2500, "1");
        store.chooseRideIndoorOutdoor(2500, "indoor");
        store.setIndoorOutdoorStandard("indoor", 3000);
        store.useChain("1", 3500);
        store = new EquipmentStore(file);
        assertEquals("1", store.rideChainChoice(2500));
        assertEquals("indoor", store.rideIndoorOutdoorChoice(2500));
        assertEquals(1, store.chains().size());
        assertEquals("indoor", store.indoorOutdoorStandard());
    }

    @Test
    void refusesAnythingButIndoorAndOutdoor() {
        assertThrows(IllegalArgumentException.class, () -> store.setIndoorOutdoorStandard("auto", 1000));
        assertThrows(IllegalArgumentException.class, () -> store.setIndoorOutdoorStandard(null, 1000));
        assertThrows(IllegalArgumentException.class, () -> store.chooseRideIndoorOutdoor(1000, "garage"));
        assertThrows(IllegalArgumentException.class, () -> store.chooseRideIndoorOutdoor(1000, null));
    }

    @Test
    void aFileFromBeforeThisIsOutdoorAndKeepsItsChains() throws IOException {
        Files.writeString(file, "{\"chains\":[{\"id\":\"1\",\"name\":\"A\",\"km\":5,\"inUse\":true}],"
                + "\"rideChains\":{\"1000\":\"none\"}}");
        assertEquals("outdoor", store.indoorOutdoorOf(1000));
        assertEquals("none", store.rideChainChoice(1000));
        assertEquals(1, store.chains().size());
    }

    @Test
    void thePagesGetTheStandardAndTheRidesChoice() throws IOException {
        store.setIndoorOutdoorStandard("indoor", 2000);
        store.chooseRideIndoorOutdoor(3000, "outdoor");
        RideSummary ride = new RideSummary(3000L, null, 3000L, 3600, 20, null, null, null, null, null, null, null,
                null, null, 0, Map.of(), null);
        assertEquals(Map.of("standard", "indoor"),
                EquipmentView.of(store, List.of(ride), LocalDate.EPOCH, ZoneOffset.UTC).get("indoorOutdoor"));
        assertEquals(Map.of("choice", "outdoor", "automatic", "indoor"), EquipmentView.ofRide(store, ride).get("indoorOutdoor"));
    }
}
