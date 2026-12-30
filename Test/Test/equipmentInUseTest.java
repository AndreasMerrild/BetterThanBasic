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
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The card on the home page: the bike, chain and wheelset in use now, with their km. */
public class equipmentInUseTest {
    private static final ZoneId ZONE = ZoneId.of("Europe/Copenhagen");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);
    /** Rides of 1, 10 and 100 km on 14, 15 and 16 December. */
    private static final List<RideSummary> RIDES = List.of(ride(at(14), 1), ride(at(15), 10), ride(at(16), 100));

    @TempDir
    Path folder;
    private EquipmentStore store;

    /** Road is in use, with chain A (1000 km, waxed on 15 December) and the wheelset Race (500 km) in use. */
    @BeforeEach
    void addEquipment() throws IOException {
        store = new EquipmentStore(folder.resolve("equipment.json"));
        store.addBike("Road");
        store.addBike("Gravel");
        store.addChain("1", "Chain A", 1000, true, LocalDate.of(2026, 12, 15), 0);
        store.addChain("1", "Chain B", 0, false, null, 0);
        store.addWheel("1", "Race", 500, 0);
        store.useChain("1", 0);
        store.useWheel("1", 0);
    }

    private static long at(int day) {
        return LocalDateTime.of(2026, 12, day, 10, 0).atZone(ZONE).toInstant().toEpochMilli();
    }

    private static RideSummary ride(long start, double km) {
        return new RideSummary(start, null, start, 3600, km, null, null, null, null, null, null, null, null, null, 0,
                Map.of(), null);
    }

    private Map<String, Object> card() throws IOException {
        return EquipmentView.inUse(store, RIDES, TODAY, ZONE);
    }

    @Test
    void showsWhatIsInUseWithItsKmAndTheTimeSinceWaxing() throws IOException {
        assertEquals("Road", card().get("bike"));
        assertEquals(Map.of("name", "Chain A", "totalKm", 1111.0,
                "sinceWax", Map.of("km", 110.0, "rides", 2, "days", 8L)), card().get("chain"));
        assertEquals(Map.of("name", "Race", "totalKm", 611.0), card().get("wheel"));
    }

    @Test
    void showsTheTyresInUseWithTheKmRiddenOnThem() throws IOException {
        assertNull(card().get("tyre")); // none yet
        store.addTyre("1", "Slicks", 200, true, TODAY.minusDays(12), 0);
        store.useTyre("1", 0);
        store.chooseRideIndoorOutdoor(at(16), "indoor"); // does not count for tyres
        assertEquals(Map.of("name", "Slicks", "totalKm", 211.0, "sealantDays", 12L), card().get("tyre"));
    }

    @Test
    void anIndoorRideCountsForTheChainOnly() throws IOException {
        store.chooseRideIndoorOutdoor(at(16), "indoor");
        assertEquals(1111.0, ((Map<?, ?>) card().get("chain")).get("totalKm"));
        assertEquals(511.0, ((Map<?, ?>) card().get("wheel")).get("totalKm"));
    }

    @Test
    void aChainThatIsNotWaxedHasNoTimeSinceWaxing() throws IOException {
        store.useChain("2", at(16));
        Map<?, ?> chain = (Map<?, ?>) card().get("chain");
        assertEquals("Chain B", chain.get("name"));
        assertEquals(100.0, chain.get("totalKm"));
        assertNull(chain.get("sinceWax"));
    }

    @Test
    void whatIsNotInUseIsLeftOut() throws IOException {
        store.useBike("2", at(20)); // Gravel has no chain or wheelset
        assertEquals("Gravel", card().get("bike"));
        assertNull(card().get("chain"));
        assertNull(card().get("wheel"));
        store.deleteBike("2");
        assertNull(card().get("bike"));
    }

    @Test
    void waxedTodayIsZeroDaysAgo() throws IOException {
        store.setChainWax("1", true, TODAY);
        assertEquals(Map.of("km", 0.0, "rides", 0, "days", 0L), ((Map<?, ?>) card().get("chain")).get("sinceWax"));
    }
}
