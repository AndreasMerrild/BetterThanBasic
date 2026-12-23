package Test;

import Application.EquipmentView;
import Application.RideSummary;
import Equipment.Bike;
import Equipment.Chain;
import Equipment.EquipmentStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Deleting a bike (with its chains) or a chain: what it would do is told first, and the rides stay. */
public class deleteEquipmentTest {
    /** Rides of 1, 10, 100 and 1000 km at these times. */
    private static final List<RideSummary> RIDES = List.of(ride(1000, 1), ride(2000, 10), ride(3000, 100),
            ride(4000, 1000));

    @TempDir
    Path folder;
    private Path file;
    private EquipmentStore store;

    /**
     * Road (id 1) is in use all along, with chain A (id 1) in use from 0 to 2500 and chain B (id 2) after;
     * Gravel (id 2) has chain C (id 3), in use from 0. The ride at 3000 is chosen to be on Gravel.
     */
    @BeforeEach
    void addBikesAndChains() throws IOException {
        file = folder.resolve("equipment.json");
        store = new EquipmentStore(file);
        store.addBike("Road");
        store.addBike("Gravel");
        store.addChain("1", "Chain A", 100, false, null, 0);
        store.addChain("1", "Chain B", 0, false, null, 0);
        store.addChain("2", "Chain C", 0, false, null, 0);
        store.useChain("1", 0);
        store.useChain("2", 2500);
        store.useChain("3", 0);
        store.chooseRideBike(3000, "2");
    }

    private static RideSummary ride(long start, double km) {
        return new RideSummary(start, null, start, 3600, km, null, null, null, null, null, null, null, null, null, 0,
                Map.of(), null);
    }

    private static Map<String, Object> rides(String name, int rides) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("name", name);
        map.put("rides", rides);
        return map;
    }

    @Test
    void tellsWhatDeletingABikeWouldDoWithoutChangingAnything() throws IOException {
        String before = Files.readString(file);
        Map<String, Object> road = EquipmentView.bikeDeletion(store, "1", RIDES);
        assertEquals("Road", road.get("name"));
        assertEquals(true, road.get("inUse"));
        assertEquals(List.of("Chain A", "Chain B"), road.get("chains"));
        assertEquals(3, road.get("rides")); // not the ride at 3000, which is on Gravel
        assertEquals(List.of(rides(null, 3)), road.get("afterwards"));

        Map<String, Object> gravel = EquipmentView.bikeDeletion(store, "2", RIDES);
        assertEquals(List.of("Chain C"), gravel.get("chains"));
        assertEquals(1, gravel.get("rides"));
        assertEquals(List.of(rides("Road", 1)), gravel.get("afterwards")); // the bike in use then
        assertEquals(before, Files.readString(file));
        assertEquals(2, store.bikes().size());
    }

    @Test
    void tellsWhatDeletingAChainWouldDo() throws IOException {
        store.chooseRideChain(4000, "1");
        Map<String, Object> chainA = EquipmentView.chainDeletion(store, "1", RIDES);
        assertEquals("Road", chainA.get("bike"));
        assertEquals(false, chainA.get("inUse"));
        assertEquals(1111.0, chainA.get("totalKm"));
        assertEquals(3, chainA.get("rides"));
        assertEquals(List.of(rides(null, 2), rides("Chain B", 1)), chainA.get("afterwards"));
    }

    @Test
    void deletingABikeDeletesItsChainsAndItsRidesGoBackToAutomatic() throws IOException {
        store.chooseRideChain(3000, "3");
        store.deleteBike("2");
        EquipmentStore reread = new EquipmentStore(file);
        assertEquals(List.of("Road"), reread.bikes().stream().map(Bike::name).toList());
        assertEquals(List.of("Chain A", "Chain B"), reread.chains().stream().map(Chain::name).toList());
        assertEquals("auto", reread.rideBikeChoice(3000));
        assertEquals("auto", reread.rideChainChoice(3000));
        assertEquals("Road", reread.bikeOf(3000).name());
        assertEquals("Chain B", reread.chainOf(3000).name());
    }

    @Test
    void afterDeletingTheBikeInUseNewRidesHaveNoBike() throws IOException {
        store.deleteBike("1");
        assertNull(store.bikeOf(5000));
        assertNull(store.bikeOf(1000));
        assertNull(store.chainOf(1000));
    }

    @Test
    void deletingAChainLeavesItsBikeAndTheRidesChosenForItGoBackToAutomatic() throws IOException {
        store.chooseRideChain(4000, "1");
        store.deleteChain("1");
        EquipmentStore reread = new EquipmentStore(file);
        assertEquals(List.of("Chain B", "Chain C"), reread.chains().stream().map(Chain::name).toList());
        assertEquals(2, reread.bikes().size());
        assertEquals("auto", reread.rideChainChoice(4000));
        assertEquals("Chain B", reread.chainOf(4000).name());
        assertNull(reread.chainOf(1000)); // chain A was the one in use then
    }

    @Test
    void refusesUnknownEquipment() {
        assertThrows(IllegalArgumentException.class, () -> store.deleteBike("7"));
        assertThrows(IllegalArgumentException.class, () -> store.deleteBike(null));
        assertThrows(IllegalArgumentException.class, () -> store.deleteChain("7"));
        assertThrows(IllegalArgumentException.class, () -> EquipmentView.bikeDeletion(store, "7", RIDES));
        assertThrows(IllegalArgumentException.class, () -> EquipmentView.chainDeletion(store, null, RIDES));
    }
}
