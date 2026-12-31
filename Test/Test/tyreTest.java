package Test;

import Application.EquipmentView;
import Application.RideSummary;
import Equipment.EquipmentStore;
import Equipment.Period;
import Equipment.Tyre;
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

/** Sets of tyres: like wheelsets they belong to a bike, have a total km, one in use and a choice per ride. */
public class tyreTest {
    /** Rides of 1, 10, 100 and 1000 km at these times. */
    private static final List<RideSummary> RIDES = List.of(ride(1000, 1), ride(2000, 10), ride(3000, 100),
            ride(4000, 1000));

    @TempDir
    Path folder;
    private Path file;
    private EquipmentStore store;

    /**
     * Road (id 1, in use all along) has the sets of tyres Training (id 1, 500 km, in use from 0 to 2500) and Race
     * (id 2, 0 km, in use after); Gravel (id 2) has Gravel tyres (id 3). Its chain A is in use all along too.
     */
    @BeforeEach
    void addBikesAndTyres() throws IOException {
        file = folder.resolve("equipment.json");
        store = new EquipmentStore(file);
        store.addBike("Road");
        store.addBike("Gravel");
        store.addTyre("1", "Training", 500, false, null, 0);
        store.addTyre("1", "Race", 0, false, null, 0);
        store.addTyre("2", "Gravel tyres", 0, false, null, 0);
        store.addChain("1", "Chain A", 0, false, null, 0);
        store.useChain("1", 0);
        store.useTyre("1", 0);
        store.useTyre("2", 2500);
    }

    private static RideSummary ride(long start, double km) {
        return new RideSummary(start, null, start, 3600, km, null, null, null, null, null, null, null, null, null, 0,
                Map.of(), null);
    }

    /** "name: total km" of every set of tyres, per bike, as the equipment page shows them. */
    private List<List<String>> page() throws IOException {
        return ((List<?>) EquipmentView.of(store, RIDES, LocalDate.EPOCH, ZoneOffset.UTC).get("bikes")).stream()
                .map(bike -> ((List<?>) ((Map<?, ?>) bike).get("tyres")).stream()
                        .map(tyre -> ((Map<?, ?>) tyre).get("name") + ": " + ((Map<?, ?>) tyre).get("totalKm")).toList())
                .toList();
    }

    @Test
    void ridesCountForTheTyresInUseOnTheirBike() throws IOException {
        assertEquals(List.of(List.of("Training: 511.0", "Race: 1100.0"), List.of("Gravel tyres: 0.0")), page());
        assertEquals(List.of(new Period(0, 2500L)), store.tyres().getFirst().periods());
        assertEquals("Chain A", store.chainOf(3000).name()); // the chain does not change with the tyres
    }

    @Test
    void aRideCanChooseItsTyresOrNone() throws IOException {
        store.chooseRideTyre(4000, "1");
        store.chooseRideTyre(3000, EquipmentStore.NONE);
        assertEquals(List.of(List.of("Training: 1511.0", "Race: 0.0"), List.of("Gravel tyres: 0.0")), page());
        Map<?, ?> tyre = (Map<?, ?>) EquipmentView.ofRide(store, RIDES.get(3)).get("tyre");
        assertEquals("1", tyre.get("choice"));
        assertEquals("Race", tyre.get("automatic"));
        assertEquals(List.of(Map.of("id", "1", "name", "Training"), Map.of("id", "2", "name", "Race")), tyre.get("tyres"));
        assertThrows(IllegalArgumentException.class, () -> store.chooseRideTyre(4000, "3")); // the Gravel bike's
    }

    @Test
    void anotherBikeMakesTheTyresAutomaticAgain() throws IOException {
        store.chooseRideTyre(4000, "1");
        store.chooseRideChain(4000, "1");
        store.chooseRideBike(4000, "2");
        assertEquals("auto", store.rideTyreChoice(4000));
        assertEquals("auto", store.rideChainChoice(4000));
        assertNull(store.tyreOf(4000)); // no set of tyres was in use on the Gravel bike
    }

    @Test
    void anOlderRideChosenAfterTheKmWereStatedIsAdded() throws IOException {
        store.setTyreKm("2", 50, 3500);
        store.chooseRideTyre(1000, "2");
        assertEquals("Race: 1051.0", page().getFirst().get(1));
    }

    @Test
    void statingTheKmStartsAgainFromThere() throws IOException {
        store.setTyreKm("2", 50, 3500);
        assertEquals(List.of(List.of("Training: 511.0", "Race: 1050.0"), List.of("Gravel tyres: 0.0")), page());
    }

    @Test
    void tyresAreRememberedAndOlderFilesHaveNone() throws IOException {
        store.chooseRideTyre(1000, EquipmentStore.NONE);
        EquipmentStore reread = new EquipmentStore(file);
        assertEquals(store.tyres(), reread.tyres());
        assertEquals("none", reread.rideTyreChoice(1000));
        Path old = Files.writeString(folder.resolve("old.json"), "{\"chains\":[]}");
        assertEquals(List.of(), new EquipmentStore(old).tyres());
    }

    @Test
    void deletingTellsWhatHappensAndTheBikeTakesItsTyresAlong() throws IOException {
        Map<String, Object> training = EquipmentView.tyreDeletion(store, "1", RIDES);
        assertEquals("set of tyres", training.get("kind"));
        assertEquals("Road", training.get("bike"));
        assertEquals(511.0, training.get("totalKm"));
        Map<String, Object> none = new LinkedHashMap<>();
        none.put("name", null);
        none.put("rides", 2);
        assertEquals(List.of(none), training.get("afterwards"));
        assertEquals(List.of("Training", "Race"), EquipmentView.bikeDeletion(store, "1", RIDES).get("tyres"));

        store.deleteTyre("1");
        assertEquals(List.of("Race", "Gravel tyres"), store.tyres().stream().map(Tyre::name).toList());
        store.deleteBike("2");
        assertEquals(List.of("Race"), new EquipmentStore(file).tyres().stream().map(Tyre::name).toList());
    }

    @Test
    void indoorRidesCountForTheChainButNotTheTyres() throws IOException {
        store.chooseRideIndoorOutdoor(2000, "indoor");
        store.setIndoorOutdoorStandard("indoor", 3500); // the ride at 4000 is indoor by the standard
        assertEquals(List.of(List.of("Training: 501.0", "Race: 100.0"), List.of("Gravel tyres: 0.0")), page());
        Map<?, ?> chain = (Map<?, ?>) ((List<?>) ((Map<?, ?>) ((List<?>) EquipmentView.of(store, RIDES, LocalDate.EPOCH, ZoneOffset.UTC)
                .get("bikes")).getFirst()).get("chains")).getFirst();
        assertEquals(1111.0, chain.get("totalKm")); // the chain counts them all
        assertEquals("Race", store.tyreOf(4000).name()); // still ridden with it, only its km do not count
        assertEquals(false, ((Map<?, ?>) EquipmentView.ofRide(store, RIDES.get(3)).get("tyre")).get("counts"));
        assertEquals(true, ((Map<?, ?>) EquipmentView.ofRide(store, RIDES.get(2)).get("tyre")).get("counts"));
        assertEquals(1, EquipmentView.tyreDeletion(store, "1", RIDES).get("rides")); // only the ride at 1000

        store.chooseRideIndoorOutdoor(4000, "outdoor"); // chosen otherwise, it counts again
        assertEquals(List.of(List.of("Training: 501.0", "Race: 1100.0"), List.of("Gravel tyres: 0.0")), page());
    }

    @Test
    void tubelessTyresTellHowLongAgoTheSealantWasPutIn() throws IOException {
        LocalDate sealed = LocalDate.of(2026, 12, 1);
        store.setTyreTubeless("1", true, sealed);
        store.setTyreKm("1", 600, 1500); // changing something else keeps it
        store.useTyre("1", 5000);
        store = new EquipmentStore(file);
        assertEquals(true, store.tyres().getFirst().tubeless());
        assertEquals(sealed, store.tyres().getFirst().sealantDate());
        assertEquals(29L, sealantDays(0, sealed.plusDays(29)));
        assertEquals(0L, sealantDays(0, sealed));
        assertNull(sealantDays(1, sealed)); // the other set is not tubeless

        store.setTyreTubeless("1", true, sealed.plusDays(20)); // new sealant
        assertEquals(9L, sealantDays(0, sealed.plusDays(29)));
        store.setTyreTubeless("1", false, null);
        assertNull(sealantDays(0, sealed));
    }

    private Object sealantDays(int tyre, LocalDate today) throws IOException {
        Map<?, ?> bike = (Map<?, ?>) ((List<?>) EquipmentView.of(store, RIDES, today, ZoneOffset.UTC).get("bikes")).getFirst();
        return ((Map<?, ?>) ((List<?>) bike.get("tyres")).get(tyre)).get("sealantDays");
    }

    @Test
    void tubelessNeedsADateAndOtherTyresHaveNone() throws IOException {
        LocalDate day = LocalDate.of(2026, 12, 1);
        store.addTyre("1", "Tubeless", 0, true, day, 0);
        assertEquals(day, store.tyres().getLast().sealantDate());
        assertThrows(IllegalArgumentException.class, () -> store.addTyre("1", "New", 0, true, null, 0));
        assertThrows(IllegalArgumentException.class, () -> store.addTyre("1", "New", 0, false, day, 0));
        assertThrows(IllegalArgumentException.class, () -> store.setTyreTubeless("1", true, null));
        assertThrows(IllegalArgumentException.class, () -> store.setTyreTubeless("7", true, day));
    }

    @Test
    void tyresSavedBeforeTubelessWasKeptAreNotTubeless() throws IOException {
        Path old = Files.writeString(folder.resolve("old.json"), "{\"bikes\":[],\"chains\":[],\"tyres\":[{\"id\":\"1\","
                + "\"bike\":\"1\",\"name\":\"A\",\"km\":5,\"kmSince\":0,\"inUse\":false,\"periods\":[]}]}");
        assertEquals(List.of(new Tyre("1", "1", "A", 5, 0, List.of(), List.of(), false, null)), new EquipmentStore(old).tyres());
    }

    @Test
    void refusesUnknownTyresAndBadNames() {
        assertThrows(IllegalArgumentException.class, () -> store.addTyre("7", "New", 0, false, null, 0));
        assertThrows(IllegalArgumentException.class, () -> store.addTyre("1", "race", 0, false, null, 0));
        assertThrows(IllegalArgumentException.class, () -> store.addTyre("1", " ", 0, false, null, 0));
        assertThrows(IllegalArgumentException.class, () -> store.addTyre("1", "New", -1, false, null, 0));
        assertThrows(IllegalArgumentException.class, () -> store.useTyre("7", 0));
        assertThrows(IllegalArgumentException.class, () -> store.setTyreKm("7", 5, 0));
        assertThrows(IllegalArgumentException.class, () -> store.deleteTyre("7"));
        assertThrows(IllegalArgumentException.class, () -> store.chooseRideTyre(1000, "7"));
    }
}
