package Test;

import Application.EquipmentView;
import Application.RideSummary;
import Equipment.Bike;
import Equipment.Chain;
import Equipment.EquipmentStore;
import Equipment.Period;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Bikes as the main group of the equipment: each has its own chains, and a ride uses those of its bike. */
public class bikeTest {
    /** Three rides of 1, 10 and 100 km, so the sum shows which count. */
    private static final List<RideSummary> RIDES = List.of(ride(1000, 1), ride(2000, 10), ride(3000, 100));

    @TempDir
    Path folder;
    private Path file;
    private EquipmentStore store;

    /** Road (id 1) has the chains 1 and 2, Gravel (id 2) has chain 3. Chains 1 and 3 are in use on their bike. */
    @BeforeEach
    void addTwoBikes() throws IOException {
        file = folder.resolve("equipment.json");
        store = new EquipmentStore(file);
        store.addBike("Road");
        store.addBike("Gravel");
        store.addChain("1", "Chain A", 0, true, LocalDate.EPOCH, 0);
        store.addChain("1", "Chain B", 0, true, LocalDate.EPOCH, 0);
        store.addChain("2", "Chain A", 0, true, LocalDate.EPOCH, 0); // the same name, but on another bike
        store.useChain("1", 0);
        store.useChain("3", 0);
    }

    private static RideSummary ride(long start, double km) {
        return new RideSummary(start, null, start, 3600, km, null, null, null, null, null, null, null, null, null, 0,
                Map.of(), null);
    }

    /** "chain id: total km" of every chain, per bike, as the equipment page shows them. */
    private List<List<String>> page() throws IOException {
        return ((List<?>) EquipmentView.of(store, RIDES, LocalDate.EPOCH, ZoneOffset.UTC).get("bikes")).stream()
                .map(bike -> ((List<?>) ((Map<?, ?>) bike).get("chains")).stream()
                        .map(chain -> ((Map<?, ?>) chain).get("id") + ": " + ((Map<?, ?>) chain).get("totalKm")).toList())
                .toList();
    }

    private Map<?, ?> rideView(int ride, String part) throws IOException {
        return (Map<?, ?>) EquipmentView.ofRide(store, RIDES.get(ride)).get(part);
    }

    @Test
    void theFirstBikeIsInUseAllAlongAndEachBikeShowsOnlyItsOwnChains() throws IOException {
        assertEquals(List.of(new Bike("1", "Road", List.of(new Period(0, null))), new Bike("2", "Gravel", List.of())),
                store.bikes());
        assertEquals(List.of(List.of("1: 111.0", "2: 0.0"), List.of("3: 0.0")), page());
    }

    @Test
    void ridesCountForTheBikeThatWasInUseWhenTheyStarted() throws IOException {
        store.useBike("2", 1500);
        store.useBike("1", 2500);
        assertEquals(List.of(List.of("1: 101.0", "2: 0.0"), List.of("3: 10.0")), page());
    }

    @Test
    void switchingTheChainOfOneBikeLeavesTheOtherBikeAlone() throws IOException {
        store.useChain("2", 1500);
        assertEquals(List.of(false, true, true), store.chains().stream().map(Chain::inUse).toList());
    }

    @Test
    void aRideOnAnotherBikeOffersAndUsesOnlyThatBikesChains() throws IOException {
        store.chooseRideBike(2000, "2");
        assertEquals("2", rideView(1, "bike").get("choice"));
        assertEquals("Road", rideView(1, "bike").get("automatic")); // what it would be without the choice
        assertEquals("Gravel", rideView(1, "bike").get("name"));
        assertEquals(List.of(Map.of("id", "3", "name", "Chain A")), rideView(1, "chain").get("chains"));
        assertEquals(List.of(List.of("1: 101.0", "2: 0.0"), List.of("3: 10.0")), page());
        assertThrows(IllegalArgumentException.class, () -> store.chooseRideChain(2000, "2")); // a chain of the Road bike
    }

    @Test
    void anotherBikeForgetsTheChosenChainButTheSameBikeKeepsIt() throws IOException {
        store.chooseRideChain(2000, "2");
        store.chooseRideBike(2000, "1"); // the bike it was on anyway
        assertEquals("2", store.rideChainChoice(2000));
        store.chooseRideBike(2000, "2");
        assertEquals("auto", store.rideChainChoice(2000));
        store.chooseRideBike(2000, "auto");
        assertEquals("1", store.bikeOf(2000).id());
        assertEquals("1", store.chainOf(2000).id());
    }

    @Test
    void bikesAndChoicesAreRememberedInTheFile() throws IOException {
        store.renameBike("2", " Winter   bike ");
        store.useBike("2", 5000);
        store.chooseRideBike(2000, "2");
        EquipmentStore reread = new EquipmentStore(file);
        assertEquals(store.bikes(), reread.bikes());
        assertEquals("Winter bike", reread.bikes().get(1).name());
        assertEquals(store.chains(), reread.chains());
        assertEquals("2", reread.rideBikeChoice(2000));
    }

    @Test
    void refusesUnknownBikesAndBadNames() throws IOException {
        assertThrows(IllegalArgumentException.class, () -> store.addBike(" "));
        assertThrows(IllegalArgumentException.class, () -> store.addBike("road"));
        assertThrows(IllegalArgumentException.class, () -> store.renameBike("2", "Road"));
        assertThrows(IllegalArgumentException.class, () -> store.renameBike("7", "New"));
        assertThrows(IllegalArgumentException.class, () -> store.useBike("7", 1000));
        assertThrows(IllegalArgumentException.class, () -> store.useBike(null, 1000));
        assertThrows(IllegalArgumentException.class, () -> store.chooseRideBike(1000, "7"));
        assertThrows(IllegalArgumentException.class, () -> store.chooseRideBike(1000, null));
        assertThrows(IllegalArgumentException.class, () -> store.addChain("7", "Chain C", 0, false, null, 0));
        assertThrows(IllegalArgumentException.class, () -> store.addChain(null, "Chain C", 0, false, null, 0));
        assertThrows(IllegalArgumentException.class, () -> store.addChain("1", "chain a", 0, false, null, 0));
        store.renameBike("1", "ROAD"); // its own name in other letters is fine
        assertEquals("ROAD", store.bikes().getFirst().name());
    }

    @Test
    void withoutABikeARideHasNoChains() throws IOException {
        store = new EquipmentStore(folder.resolve("other.json"));
        assertNull(rideView(0, "bike").get("name"));
        assertEquals(List.of(), rideView(0, "chain").get("chains"));
        assertEquals(List.of(), store.bikes());
    }

    @Test
    void chainsFromBeforeThereWereBikesGetAFirstBikeAndKeepTheirRides() throws IOException {
        Path old = Files.writeString(folder.resolve("old.json"), "{\"chains\":["
                + "{\"id\":\"1\",\"name\":\"A\",\"km\":5,\"kmSince\":0,\"inUse\":false,\"periods\":[{\"from\":0,\"to\":1500}],\"waxed\":false,\"lastWaxed\":null},"
                + "{\"id\":\"2\",\"name\":\"B\",\"km\":7,\"kmSince\":0,\"inUse\":true,\"periods\":[{\"from\":1500,\"to\":null}],\"waxed\":false,\"lastWaxed\":null}],"
                + "\"rideChains\":{\"3000\":\"1\"}}");
        store = new EquipmentStore(old);
        assertEquals(List.of(new Bike("1", EquipmentStore.FIRST_BIKE_NAME, List.of(new Period(0, null)))), store.bikes());
        assertEquals(List.of(List.of("1: 106.0", "2: 17.0")), page());
        store.renameBike("1", "Road");
        store = new EquipmentStore(old); // saved with the bike now
        assertEquals("Road", store.bikes().getFirst().name());
        assertEquals(List.of(List.of("1: 106.0", "2: 17.0")), page());
    }
}
