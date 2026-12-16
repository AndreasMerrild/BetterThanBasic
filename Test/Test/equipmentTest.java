package Test;

import Equipment.Chain;
import Equipment.EquipmentStore;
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
    void setUp() {
        file = folder.resolve("equipment.json");
        store = new EquipmentStore(file);
    }

    @Test
    void startsWithoutChains() throws IOException {
        assertEquals(List.of(), store.chains());
    }

    @Test
    void onlyTheChosenChainIsInUseAndEverythingIsRemembered() throws IOException {
        store.addChain("  Chain   A ", 1250.5, false, null);
        store.addChain("Kæde \"B\"", 0, false, null);
        store.useChain("1", 1000);
        store.useChain("2", 2000);
        List<Chain> expected = List.of(new Chain("1", "Chain A", 1250.5, List.of(new Chain.Period(1000, 2000L)), false, null),
                new Chain("2", "Kæde \"B\"", 0, List.of(new Chain.Period(2000, null)), false, null));
        assertEquals(expected, store.chains());
        assertEquals(expected, new EquipmentStore(file).chains());
    }

    @Test
    void statingTheKmChangesOnlyThatChain() throws IOException {
        store.addChain("Chain A", 100, false, null);
        store.addChain("Chain B", 200, false, null);
        store.useChain("1", 1000);
        store.setChainKm("1", 350);
        List<Chain> expected = List.of(new Chain("1", "Chain A", 350, List.of(new Chain.Period(1000, null)), false, null),
                new Chain("2", "Chain B", 200, List.of(), false, null));
        assertEquals(expected, new EquipmentStore(file).chains());
    }

    @Test
    void refusesADistanceThatMakesNoSense() throws IOException {
        store.addChain("Chain A", 100, false, null);
        assertThrows(IllegalArgumentException.class, () -> store.setChainKm("1", -1));
        assertThrows(IllegalArgumentException.class, () -> store.setChainKm("1", Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> store.setChainKm("7", 5));
        assertThrows(IllegalArgumentException.class, () -> store.addChain("Chain B", 100_001, false, null));
        assertEquals(List.of(new Chain("1", "Chain A", 100, List.of(), false, null)), store.chains());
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
        assertEquals(List.of(new Chain("1", "Chain A", 0, List.of(new Chain.Period(0, null)), false, null)), store.chains());
    }

    @Test
    void aWaxedChainRemembersWhenItWasLastWaxed() throws IOException {
        LocalDate day = LocalDate.of(2026, 12, 1);
        store.addChain("Chain A", 100, true, day);
        store.addChain("Chain B", 200, false, null);
        assertEquals(List.of(new Chain("1", "Chain A", 100, List.of(), true, day),
                new Chain("2", "Chain B", 200, List.of(), false, null)), new EquipmentStore(file).chains());

        store.setChainWax("1", true, day.plusDays(9));
        store.setChainWax("2", true, day);
        store.useChain("2", 1000); // choosing a chain or stating its km keeps the waxing
        store.setChainKm("2", 250);
        assertEquals(List.of(new Chain("1", "Chain A", 100, List.of(), true, day.plusDays(9)),
                new Chain("2", "Chain B", 250, List.of(new Chain.Period(1000, null)), true, day)), new EquipmentStore(file).chains());

        store.setChainWax("1", false, null);
        assertEquals(new Chain("1", "Chain A", 100, List.of(), false, null), new EquipmentStore(file).chains().getFirst());
    }

    @Test
    void aWaxedChainNeedsADateAndOthersHaveNone() throws IOException {
        LocalDate day = LocalDate.of(2026, 12, 1);
        assertThrows(IllegalArgumentException.class, () -> store.addChain("Chain A", 0, true, null));
        assertThrows(IllegalArgumentException.class, () -> store.addChain("Chain A", 0, false, day));
        store.addChain("Chain A", 0, true, day);
        assertThrows(IllegalArgumentException.class, () -> store.setChainWax("1", true, null));
        assertThrows(IllegalArgumentException.class, () -> store.setChainWax("7", true, day));
        assertEquals(List.of(new Chain("1", "Chain A", 0, List.of(), true, day)), store.chains());
    }

    @Test
    void refusesEmptyLongAndTakenNames() throws IOException {
        store.addChain("Chain A", 0, false, null);
        assertThrows(IllegalArgumentException.class, () -> store.addChain(null, 0, false, null));
        assertThrows(IllegalArgumentException.class, () -> store.addChain("   ", 0, false, null));
        assertThrows(IllegalArgumentException.class, () -> store.addChain("x".repeat(61), 0, false, null));
        assertThrows(IllegalArgumentException.class, () -> store.addChain("chain a", 0, false, null));
        assertEquals(1, store.chains().size());
    }

    @Test
    void choosingAnUnknownChainKeepsTheCurrentOne() throws IOException {
        store.addChain("Chain A", 0, false, null);
        store.useChain("1", 1000);
        assertThrows(IllegalArgumentException.class, () -> store.useChain("7", 2000));
        assertThrows(IllegalArgumentException.class, () -> store.useChain(null, 2000));
        assertEquals(List.of(new Chain("1", "Chain A", 0, List.of(new Chain.Period(1000, null)), false, null)), store.chains());
    }

    @Test
    void neverOverwritesAFileItCannotRead() throws IOException {
        Files.writeString(file, "{broken");
        assertThrows(IOException.class, () -> store.addChain("Chain A", 0, false, null));
        assertEquals("{broken", Files.readString(file));
    }
}
