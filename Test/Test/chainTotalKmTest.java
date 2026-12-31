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
import java.nio.file.attribute.FileTime;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A chain's total km: the km the athlete stated, plus the rides ridden with it since then. */
public class chainTotalKmTest {
    /** Rides of 1, 10, 100 and 1000 km, so the sum shows which count. */
    private static final List<RideSummary> RIDES = List.of(ride(1000, 1), ride(2000, 10), ride(3000, 100),
            ride(4000, 1000));

    @TempDir
    Path folder;
    private EquipmentStore store;

    /** Chain A (id 1, 3882 km) is in use from the start, chain B (id 2, 3815 km) never; both stated at 1500. */
    @BeforeEach
    void addTwoChains() throws IOException {
        store = new EquipmentStore(folder.resolve("equipment.json"));
        store.addBike("Bike");
        store.addChain("1", "Chain A", 3882, false, null, 1500);
        store.addChain("1", "Chain B", 3815, false, null, 1500);
        store.useChain("1", 0);
    }

    private static RideSummary ride(long start, double km) {
        return new RideSummary(start, null, start, 3600, km, null, null, null, null, null, null, null, null, null, 0,
                Map.of(), null);
    }

    private Map<?, ?> chain(int index) throws IOException {
        return (Map<?, ?>) ((List<?>) ((Map<?, ?>) ((List<?>) EquipmentView.of(store, RIDES, LocalDate.EPOCH, ZoneOffset.UTC).get("bikes")).getFirst()).get("chains")).get(index);
    }

    private static Map<String, Object> ridden(double km, int rides) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("km", km);
        map.put("rides", rides);
        return map;
    }

    @Test
    void ridesAfterTheKmWereStatedAreAdded() throws IOException {
        assertEquals(3882.0, chain(0).get("km"));            // the starting point is kept
        assertEquals(ridden(1110, 3), chain(0).get("ridden")); // not the ride at 1000, before the km were stated
        assertEquals(4992.0, chain(0).get("totalKm"));
        assertEquals(3815.0, chain(1).get("totalKm"));       // never on the bike
    }

    @Test
    void statingTheKmAgainIsTheNewStartingPoint() throws IOException {
        store.setChainKm("1", 4000, 3500);
        assertEquals(4000.0, chain(0).get("km"));
        assertEquals(ridden(1000, 1), chain(0).get("ridden"));
        assertEquals(5000.0, chain(0).get("totalKm"));
    }

    @Test
    void aRideCountsForTheChainChosenForIt() throws IOException {
        store.chooseRideChain(3000, "2");
        store.chooseRideChain(4000, EquipmentStore.NO_CHAIN);
        assertEquals(3892.0, chain(0).get("totalKm"));
        assertEquals(3915.0, chain(1).get("totalKm"));
        store.chooseRideChain(1000, "2"); // older than chain B's km, but only chosen for it now: not in them yet
        assertEquals(3916.0, chain(1).get("totalKm"));
        assertEquals(ridden(101, 2), chain(1).get("ridden"));
    }

    /** The case of a new chain that older rides are chosen for: the total can never be less than since the waxing. */
    @Test
    void olderRidesChosenForANewChainCountInItsTotalAsSinceItsWaxing() throws IOException {
        store.addBike("Trek");
        store.addChain("2", "New", 0, true, LocalDate.EPOCH, 3500);
        store.useChain("3", 3600);
        store.chooseRideBike(4000, "2");
        store.chooseRideBike(2000, "2");
        store.chooseRideChain(2000, "3");
        store.chooseRideBike(3000, "2"); // the chain is not chosen: none was in use on that bike then
        Map<?, ?> trek = (Map<?, ?>) ((List<?>) EquipmentView.of(store, RIDES, LocalDate.EPOCH, ZoneOffset.UTC).get("bikes")).get(1);
        Map<?, ?> chain = (Map<?, ?>) ((List<?>) trek.get("chains")).getFirst();
        assertEquals(1010.0, chain.get("totalKm"));
        assertEquals(ridden(1010, 2), chain.get("sinceWax"));
    }

    @Test
    void ridesChosenBeforeTheKmAreStatedAreInThem() throws IOException {
        store.chooseRideChain(1000, "2");
        store.chooseRideChain(2000, "2");
        store.setChainKm("2", 5000, 2500);
        assertEquals(5000.0, chain(1).get("totalKm"));
        store.chooseRideChain(2000, "auto");
        store.chooseRideChain(2000, "2"); // choosing it again does not add it twice
        assertEquals(5000.0, chain(1).get("totalKm"));
        store = new EquipmentStore(folder.resolve("equipment.json")); // remembered in the file
        assertEquals(5000.0, chain(1).get("totalKm"));
        store.chooseRideChain(3000, "2");
        assertEquals(5100.0, chain(1).get("totalKm"));
    }

    @Test
    void choosingTheChainThatWasOnAnywayAddsNothing() throws IOException {
        assertEquals(4992.0, chain(0).get("totalKm"));
        store.chooseRideChain(1000, "1"); // it was in use then, so the ride is in its stated km
        assertEquals(4992.0, chain(0).get("totalKm"));
    }

    @Test
    void kmSavedBeforeTheirTimeWasKeptCountFromTheLastSave() throws IOException {
        Path old = Files.writeString(folder.resolve("old.json"),
                "{\"chains\":[{\"id\":\"1\",\"name\":\"A\",\"km\":3882,\"inUse\":true}]}");
        Files.setLastModifiedTime(old, FileTime.fromMillis(2500));
        store = new EquipmentStore(old);
        assertEquals(2500L, chain(0).get("kmSince"));
        assertEquals(4982.0, chain(0).get("totalKm")); // the rides at 3000 and 4000
        store.useChain("1", 5000); // saving keeps that time, now written in the file
        assertEquals(2500L, chain(0).get("kmSince"));
        assertEquals(2500L, new EquipmentStore(old).chains().getFirst().kmSince());
    }
}
