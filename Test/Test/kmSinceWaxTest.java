package Test;

import Application.EquipmentView;
import Application.RideSummary;
import Equipment.EquipmentStore;
import Equipment.Period;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The km since a chain's last waxing: only rides from that day on, and only while the chain was in use. */
public class kmSinceWaxTest {
    private static final ZoneId ZONE = ZoneId.of("Europe/Copenhagen");
    private static final LocalDate WAXED = LocalDate.of(2026, 12, 10);
    /** One ride a day at 10:00, 9 to 13 December, of 1, 10, 100, 1000 and 10000 km, so the sum shows which count. */
    private static final List<RideSummary> RIDES = List.of(ride(at(9, 10), 1), ride(at(10, 10), 10),
            ride(at(11, 10), 100), ride(at(12, 10), 1000), ride(at(13, 10), 10000));

    @TempDir
    Path folder;
    private EquipmentStore store;

    @BeforeEach
    void addTwoWaxedChains() throws IOException {
        store = new EquipmentStore(folder.resolve("equipment.json"));
        store.addBike("Bike");
        store.addChain("1", "Chain A", 3882, true, WAXED, 500);
        store.addChain("1", "Chain B", 3815, true, WAXED, 500);
    }

    private static long at(int day, int hour) {
        return LocalDateTime.of(2026, 12, day, hour, 0).atZone(ZONE).toInstant().toEpochMilli();
    }

    private static RideSummary ride(long start, double km) {
        return new RideSummary(start, null, start, 3600, km, null, null, null, null, null, null, null, null, null, 0,
                Map.of(), null);
    }

    private static Map<String, Object> result(double km, int rides) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("km", km);
        map.put("rides", rides);
        return map;
    }

    /** What the page shows for the chain at this place in the list. */
    private Object sinceWax(int index) throws IOException {
        Map<?, ?> bike = (Map<?, ?>) ((List<?>) EquipmentView.of(store, RIDES, WAXED, ZONE).get("bikes")).getFirst();
        List<?> chains = (List<?>) bike.get("chains");
        return ((Map<?, ?>) chains.get(index)).get("sinceWax");
    }

    @Test
    void countsFromTheDayOfWaxingOn() throws IOException {
        store.useChain("1", at(1, 0));
        assertEquals(result(11110, 4), sinceWax(0)); // the ride on the day of waxing counts, the one before it does not
        assertEquals(result(0, 0), sinceWax(1));     // never on the bike
    }

    @Test
    void eachRideCountsForTheChainThatWasInUseWhenItStarted() throws IOException {
        store.useChain("1", at(1, 0));
        store.useChain("2", at(11, 9));  // just before the ride of the 11th
        store.useChain("1", at(12, 12)); // just after the ride of the 12th
        assertEquals(result(10010, 2), sinceWax(0)); // 10 and 13 December
        assertEquals(result(1100, 2), sinceWax(1));  // 11 and 12 December
    }

    @Test
    void choosingTheChainThatIsAlreadyInUseChangesNothing() throws IOException {
        store.useChain("1", at(1, 0));
        store.useChain("1", at(13, 0));
        assertEquals(List.of(new Period(at(1, 0), null)), store.chains().getFirst().periods());
    }

    @Test
    void aNewWaxingStartsTheCountAgain() throws IOException {
        store.useChain("1", at(1, 0));
        store.setChainWax("1", true, LocalDate.of(2026, 12, 13));
        assertEquals(result(10000, 1), sinceWax(0));
        store.setChainWax("1", false, null);
        assertNull(sinceWax(0)); // not waxed: nothing to count from
    }

    @Test
    void aChainInUseBeforePeriodsWereKeptCountsAllRidesSinceWaxing() throws IOException {
        Path old = Files.writeString(folder.resolve("old.json"), "{\"chains\":["
                + "{\"id\":\"1\",\"name\":\"A\",\"km\":1,\"inUse\":true,\"waxed\":true,\"lastWaxed\":\"2026-12-10\"},"
                + "{\"id\":\"2\",\"name\":\"B\",\"km\":1,\"inUse\":false,\"waxed\":true,\"lastWaxed\":\"2026-12-10\"}]}");
        store = new EquipmentStore(old);
        assertEquals(result(11110, 4), sinceWax(0));
        assertEquals(result(0, 0), sinceWax(1));
        store.useChain("2", at(12, 0));
        store = new EquipmentStore(old); // read back from the file, with periods now
        assertEquals(result(110, 2), sinceWax(0));
        assertEquals(result(11000, 2), sinceWax(1));
    }
}
