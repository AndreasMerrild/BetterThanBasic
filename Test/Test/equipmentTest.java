package Test;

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
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Adding chains, their km and waxing, and choosing the one in use, remembered in the athlete's equipment file. */
public class equipmentTest {
    @TempDir
    Path folder;
    private Path file;
    private EquipmentStore store;

    @BeforeEach
    void setUp() throws IOException {
        file = folder.resolve("equipment.json");
        store = new EquipmentStore(file);
        store.addBike("Bike");
    }

    @Test
    void startsWithoutChains() throws IOException {
        assertEquals(List.of(), store.chains());
    }

    @Test
    void onlyTheChosenChainIsInUseAndEverythingIsRemembered() throws IOException {
        store.addChain("1", "  Chain   A ", 1250.5, false, null, 500);
        store.addChain("1", "Kæde \"B\"", 0, false, null, 500);
        store.useChain("1", 1000);
        store.useChain("2", 2000);
        List<Chain> expected = List.of(new Chain("1", "1", "Chain A", 1250.5, 500, List.of(), List.of(new Period(1000, 2000L)), false, null),
                new Chain("2", "1", "Kæde \"B\"", 0, 500, List.of(), List.of(new Period(2000, null)), false, null));
        assertEquals(expected, store.chains());
        assertEquals(expected, new EquipmentStore(file).chains());
    }

    @Test
    void statingTheKmChangesOnlyThatChain() throws IOException {
        store.addChain("1", "Chain A", 100, false, null, 500);
        store.addChain("1", "Chain B", 200, false, null, 500);
        store.useChain("1", 1000);
        store.setChainKm("1", 350, 1500);
        List<Chain> expected = List.of(new Chain("1", "1", "Chain A", 350, 1500, List.of(), List.of(new Period(1000, null)), false, null),
                new Chain("2", "1", "Chain B", 200, 500, List.of(), List.of(), false, null));
        assertEquals(expected, new EquipmentStore(file).chains());
    }

    @Test
    void refusesADistanceThatMakesNoSense() throws IOException {
        store.addChain("1", "Chain A", 100, false, null, 500);
        assertThrows(IllegalArgumentException.class, () -> store.setChainKm("1", -1, 1500));
        assertThrows(IllegalArgumentException.class, () -> store.setChainKm("1", Double.NaN, 1500));
        assertThrows(IllegalArgumentException.class, () -> store.setChainKm("7", 5, 1500));
        assertThrows(IllegalArgumentException.class, () -> store.addChain("1", "Chain B", 100_001, false, null, 500));
        assertEquals(List.of(new Chain("1", "1", "Chain A", 100, 500, List.of(), List.of(), false, null)), store.chains());
    }

    @Test
    void readsTypedInDistances() {
        assertEquals(0, EquipmentStore.parseKm(""));
        assertEquals(0, EquipmentStore.parseKm(null));
        assertEquals(1250.5, EquipmentStore.parseKm(" 1250,5 "));
        assertThrows(IllegalArgumentException.class, () -> EquipmentStore.parseKm("far"));
    }

    @Test
    void aChainSavedBeforeTheseWereKeptHasNoneAndWasInUseAllAlong() throws IOException {
        Files.writeString(file, "{\"chains\":[{\"id\":\"1\",\"name\":\"Chain A\",\"inUse\":true}]}");
        store = new EquipmentStore(file);
        long savedAt = Files.getLastModifiedTime(file).toMillis(); // the km cannot have been stated later
        assertEquals(List.of(new Chain("1", "1", "Chain A", 0, savedAt, List.of(), List.of(new Period(0, null)), false, null)), store.chains());
    }

    @Test
    void aWaxedChainRemembersWhenItWasLastWaxed() throws IOException {
        LocalDate day = LocalDate.of(2026, 12, 1);
        store.addChain("1", "Chain A", 100, true, day, 500);
        store.addChain("1", "Chain B", 200, false, null, 500);
        assertEquals(List.of(new Chain("1", "1", "Chain A", 100, 500, List.of(), List.of(), true, day),
                new Chain("2", "1", "Chain B", 200, 500, List.of(), List.of(), false, null)), new EquipmentStore(file).chains());

        store.setChainWax("1", true, day.plusDays(9));
        store.setChainWax("2", true, day);
        store.useChain("2", 1000); // choosing a chain or stating its km keeps the waxing
        store.setChainKm("2", 250, 1500);
        assertEquals(List.of(new Chain("1", "1", "Chain A", 100, 500, List.of(), List.of(), true, day.plusDays(9)),
                new Chain("2", "1", "Chain B", 250, 1500, List.of(), List.of(new Period(1000, null)), true, day)), new EquipmentStore(file).chains());

        store.setChainWax("1", false, null);
        assertEquals(new Chain("1", "1", "Chain A", 100, 500, List.of(), List.of(), false, null), new EquipmentStore(file).chains().getFirst());
    }

    @Test
    void aWaxedChainNeedsADateAndOthersHaveNone() throws IOException {
        LocalDate day = LocalDate.of(2026, 12, 1);
        assertThrows(IllegalArgumentException.class, () -> store.addChain("1", "Chain A", 0, true, null, 500));
        assertThrows(IllegalArgumentException.class, () -> store.addChain("1", "Chain A", 0, false, day, 500));
        store.addChain("1", "Chain A", 0, true, day, 500);
        assertThrows(IllegalArgumentException.class, () -> store.setChainWax("1", true, null));
        assertThrows(IllegalArgumentException.class, () -> store.setChainWax("7", true, day));
        assertEquals(List.of(new Chain("1", "1", "Chain A", 0, 500, List.of(), List.of(), true, day)), store.chains());
    }

    @Test
    void refusesEmptyLongAndTakenNames() throws IOException {
        store.addChain("1", "Chain A", 0, false, null, 500);
        assertThrows(IllegalArgumentException.class, () -> store.addChain("1", null, 0, false, null, 500));
        assertThrows(IllegalArgumentException.class, () -> store.addChain("1", "   ", 0, false, null, 500));
        assertThrows(IllegalArgumentException.class, () -> store.addChain("1", "x".repeat(61), 0, false, null, 500));
        assertThrows(IllegalArgumentException.class, () -> store.addChain("1", "chain a", 0, false, null, 500));
        assertEquals(1, store.chains().size());
    }

    @Test
    void choosingAnUnknownChainKeepsTheCurrentOne() throws IOException {
        store.addChain("1", "Chain A", 0, false, null, 500);
        store.useChain("1", 1000);
        assertThrows(IllegalArgumentException.class, () -> store.useChain("7", 2000));
        assertThrows(IllegalArgumentException.class, () -> store.useChain(null, 2000));
        assertEquals(List.of(new Chain("1", "1", "Chain A", 0, 500, List.of(), List.of(new Period(1000, null)), false, null)), store.chains());
    }

    @Test
    void neverOverwritesAFileItCannotRead() throws IOException {
        Files.writeString(file, "{broken");
        store = new EquipmentStore(file);
        assertThrows(IOException.class, () -> store.addChain("1", "Chain A", 0, false, null, 500));
        assertEquals("{broken", Files.readString(file));
    }
}
