package Test;

import Application.EquipmentView;
import Application.RideSummary;
import Equipment.EquipmentStore;
import Equipment.Period;
import Equipment.Wheel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Wheelsets: like chains they belong to a bike, have a total km, one in use and a choice per ride. */
public class wheelTest {
    /** Rides of 1, 10, 100 and 1000 km at these times. */
    private static final List<RideSummary> RIDES = List.of(ride(1000, 1), ride(2000, 10), ride(3000, 100),
            ride(4000, 1000));

    @TempDir
    Path folder;
    private Path file;
    private EquipmentStore store;

    /**
     * Road (id 1, in use all along) has the wheelsets Training (id 1, 500 km, in use from 0 to 2500) and Race
     * (id 2, 0 km, in use after); Gravel (id 2) has Gravel wheels (id 3). Its chain A is in use all along too.
     */
    @BeforeEach
    void addBikesAndWheels() throws IOException {
        file = folder.resolve("equipment.json");
        store = new EquipmentStore(file);
        store.addBike("Road");
        store.addBike("Gravel");
        store.addWheel("1", "Training", 500, 0);
        store.addWheel("1", "Race", 0, 0);
        store.addWheel("2", "Gravel wheels", 0, 0);
        store.addChain("1", "Chain A", 0, false, null, 0);
        store.useChain("1", 0);
        store.useWheel("1", 0);
        store.useWheel("2", 2500);
    }

    private static RideSummary ride(long start, double km) {
        return new RideSummary(start, null, start, 3600, km, null, null, null, null, null, null, null, null, null, 0,
                Map.of(), null);
    }

    /** "name: total km" of every wheelset, per bike, as the equipment page shows them. */
    private List<List<String>> page() throws IOException {
        return ((List<?>) EquipmentView.of(store, RIDES, LocalDate.EPOCH, ZoneOffset.UTC).get("bikes")).stream()
                .map(bike -> ((List<?>) ((Map<?, ?>) bike).get("wheels")).stream()
                        .map(wheel -> ((Map<?, ?>) wheel).get("name") + ": " + ((Map<?, ?>) wheel).get("totalKm")).toList())
                .toList();
    }

    @Test
    void ridesCountForTheWheelsetInUseOnTheirBike() throws IOException {
        assertEquals(List.of(List.of("Training: 511.0", "Race: 1100.0"), List.of("Gravel wheels: 0.0")), page());
        assertEquals(List.of(new Period(0, 2500L)), store.wheels().getFirst().periods());
        assertEquals("Chain A", store.chainOf(3000).name()); // the chain does not change with the wheels
    }

    @Test
    void aRideCanChooseItsWheelsetOrNone() throws IOException {
        store.chooseRideWheel(4000, "1");
        store.chooseRideWheel(3000, EquipmentStore.NONE);
        assertEquals(List.of(List.of("Training: 1511.0", "Race: 0.0"), List.of("Gravel wheels: 0.0")), page());
        Map<?, ?> wheel = (Map<?, ?>) EquipmentView.ofRide(store, RIDES.get(3)).get("wheel");
        assertEquals("1", wheel.get("choice"));
        assertEquals("Race", wheel.get("automatic"));
        assertEquals(List.of(Map.of("id", "1", "name", "Training"), Map.of("id", "2", "name", "Race")), wheel.get("wheels"));
        assertThrows(IllegalArgumentException.class, () -> store.chooseRideWheel(4000, "3")); // the Gravel bike's
    }

    @Test
    void anotherBikeMakesTheWheelsetAutomaticAgain() throws IOException {
        store.chooseRideWheel(4000, "1");
        store.chooseRideChain(4000, "1");
        store.chooseRideBike(4000, "2");
        assertEquals("auto", store.rideWheelChoice(4000));
        assertEquals("auto", store.rideChainChoice(4000));
        assertNull(store.wheelOf(4000)); // no wheelset was in use on the Gravel bike
    }

    @Test
    void anOlderRideChosenAfterTheKmWereStatedIsAdded() throws IOException {
        store.setWheelKm("2", 50, 3500);
        store.chooseRideWheel(1000, "2");
        assertEquals("Race: 1051.0", page().getFirst().get(1));
    }

    @Test
    void statingTheKmStartsAgainFromThere() throws IOException {
        store.setWheelKm("2", 50, 3500);
        assertEquals(List.of(List.of("Training: 511.0", "Race: 1050.0"), List.of("Gravel wheels: 0.0")), page());
    }

    @Test
    void wheelsetsAreRememberedAndOlderFilesHaveNone() throws IOException {
        store.chooseRideWheel(1000, EquipmentStore.NONE);
        EquipmentStore reread = new EquipmentStore(file);
        assertEquals(store.wheels(), reread.wheels());
        assertEquals("none", reread.rideWheelChoice(1000));
        Path old = Files.writeString(folder.resolve("old.json"), "{\"chains\":[]}");
        assertEquals(List.of(), new EquipmentStore(old).wheels());
    }

    @Test
    void deletingTellsWhatHappensAndTheBikeTakesItsWheelsetsAlong() throws IOException {
        Map<String, Object> training = EquipmentView.wheelDeletion(store, "1", RIDES);
        assertEquals("wheelset", training.get("kind"));
        assertEquals("Road", training.get("bike"));
        assertEquals(511.0, training.get("totalKm"));
        Map<String, Object> none = new LinkedHashMap<>();
        none.put("name", null);
        none.put("rides", 2);
        assertEquals(List.of(none), training.get("afterwards"));
        assertEquals(List.of("Training", "Race"), EquipmentView.bikeDeletion(store, "1", RIDES).get("wheels"));

        store.deleteWheel("1");
        assertEquals(List.of("Race", "Gravel wheels"), store.wheels().stream().map(Wheel::name).toList());
        store.deleteBike("2");
        assertEquals(List.of("Race"), new EquipmentStore(file).wheels().stream().map(Wheel::name).toList());
    }

    @Test
    void indoorRidesCountForTheChainButNotTheWheelset() throws IOException {
        store.chooseRideIndoorOutdoor(2000, "indoor");
        store.setIndoorOutdoorStandard("indoor", 3500); // the ride at 4000 is indoor by the standard
        assertEquals(List.of(List.of("Training: 501.0", "Race: 100.0"), List.of("Gravel wheels: 0.0")), page());
        Map<?, ?> chain = (Map<?, ?>) ((List<?>) ((Map<?, ?>) ((List<?>) EquipmentView.of(store, RIDES, LocalDate.EPOCH, ZoneOffset.UTC)
                .get("bikes")).getFirst()).get("chains")).getFirst();
        assertEquals(1111.0, chain.get("totalKm")); // the chain counts them all
        assertEquals("Race", store.wheelOf(4000).name()); // still ridden with it, only its km do not count
        assertEquals(false, ((Map<?, ?>) EquipmentView.ofRide(store, RIDES.get(3)).get("wheel")).get("counts"));
        assertEquals(true, ((Map<?, ?>) EquipmentView.ofRide(store, RIDES.get(2)).get("wheel")).get("counts"));
        assertEquals(1, EquipmentView.wheelDeletion(store, "1", RIDES).get("rides")); // only the ride at 1000

        store.chooseRideIndoorOutdoor(4000, "outdoor"); // chosen otherwise, it counts again
        assertEquals(List.of(List.of("Training: 501.0", "Race: 1100.0"), List.of("Gravel wheels: 0.0")), page());
    }

    @Test
    void refusesUnknownWheelsetsAndBadNames() {
        assertThrows(IllegalArgumentException.class, () -> store.addWheel("7", "New", 0, 0));
        assertThrows(IllegalArgumentException.class, () -> store.addWheel("1", "race", 0, 0));
        assertThrows(IllegalArgumentException.class, () -> store.addWheel("1", " ", 0, 0));
        assertThrows(IllegalArgumentException.class, () -> store.addWheel("1", "New", -1, 0));
        assertThrows(IllegalArgumentException.class, () -> store.useWheel("7", 0));
        assertThrows(IllegalArgumentException.class, () -> store.setWheelKm("7", 5, 0));
        assertThrows(IllegalArgumentException.class, () -> store.deleteWheel("7"));
        assertThrows(IllegalArgumentException.class, () -> store.chooseRideWheel(1000, "7"));
    }
}
