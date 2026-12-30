package Test;

import Application.EquipmentView;
import Application.RideSummary;
import Equipment.EquipmentStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Choosing the chain of a single ride, instead of the one that was in use when it started. */
public class rideEquipmentTest {
    /** Three rides of 1, 10 and 100 km, so the sum shows which count. */
    private static final List<RideSummary> RIDES = List.of(ride(1000, 1), ride(2000, 10), ride(3000, 100));

    @TempDir
    Path folder;
    private EquipmentStore store;

    /** Chain A (id 1) is in use from the start, chain B (id 2) never. Both were waxed before the rides. */
    @BeforeEach
    void addTwoChains() throws IOException {
        store = new EquipmentStore(folder.resolve("equipment.json"));
        store.addBike("Bike");
        store.addChain("1", "Chain A", 0, true, LocalDate.EPOCH, 500);
        store.addChain("1", "Chain B", 0, true, LocalDate.EPOCH, 500);
        store.useChain("1", 0);
    }

    private static RideSummary ride(long start, double km) {
        return new RideSummary(start, null, start, 3600, km, null, null, null, null, null, null, null, null, null, 0,
                Map.of(), null);
    }

    private double km(int index) throws IOException {
        Map<?, ?> bike = (Map<?, ?>) ((List<?>) EquipmentView.of(store, RIDES, LocalDate.EPOCH, ZoneOffset.UTC).get("bikes")).getFirst();
        List<?> chains = (List<?>) bike.get("chains");
        return (Double) ((Map<?, ?>) ((Map<?, ?>) chains.get(index)).get("sinceWax")).get("km");
    }

    private Map<?, ?> view(int ride) throws IOException {
        return (Map<?, ?>) EquipmentView.ofRide(store, RIDES.get(ride)).get("chain");
    }

    @Test
    void aRideUsesTheChainInUseUntilAnotherIsChosen() throws IOException {
        assertEquals("auto", view(1).get("choice"));
        assertEquals("Chain A", view(1).get("automatic"));
        assertEquals(List.of(Map.of("id", "1", "name", "Chain A"), Map.of("id", "2", "name", "Chain B")),
                view(1).get("chains"));
        assertEquals(111, km(0));
        assertEquals(0, km(1));
    }

    @Test
    void aChosenChainGetsTheKmInsteadOfTheOneInUse() throws IOException {
        store.chooseRideChain(2000, "2");
        assertEquals("2", view(1).get("choice"));
        assertEquals("Chain A", view(1).get("automatic")); // what it would be without the choice
        assertEquals("auto", view(0).get("choice"));       // the other rides are not changed
        assertEquals(101, km(0));
        assertEquals(10, km(1));
    }

    @Test
    void noChainLeavesTheKmOutAndAutomaticPutsThemBack() throws IOException {
        store.chooseRideChain(3000, EquipmentStore.NO_CHAIN);
        assertNull(store.chainOf(3000));
        assertEquals(11, km(0));
        assertEquals(0, km(1));
        store.chooseRideChain(3000, EquipmentStore.AUTOMATIC);
        assertEquals(111, km(0));
    }

    @Test
    void aChoiceStaysWhenAnotherChainIsPutInUse() throws IOException {
        store.chooseRideChain(3000, "1");
        store.useChain("2", 1500);
        assertEquals(101, km(0)); // the ride at 1000 by its time, the one at 3000 by choice
        assertEquals(10, km(1));
    }

    @Test
    void choicesAreRememberedInTheFile() throws IOException {
        store.chooseRideChain(1000, "2");
        store.chooseRideChain(2000, EquipmentStore.NO_CHAIN);
        store.setChainKm("1", 5, 1500); // saving something else keeps them
        store = new EquipmentStore(folder.resolve("equipment.json"));
        assertEquals("2", store.rideChainChoice(1000));
        assertEquals("none", store.rideChainChoice(2000));
        assertEquals("auto", store.rideChainChoice(3000));
        store.setChainKm("1", 6, 1500);
        assertEquals("2", new EquipmentStore(folder.resolve("equipment.json")).rideChainChoice(1000));
    }

    @Test
    void refusesAnUnknownChain() {
        assertThrows(IllegalArgumentException.class, () -> store.chooseRideChain(1000, "7"));
        assertThrows(IllegalArgumentException.class, () -> store.chooseRideChain(1000, null));
    }
}
