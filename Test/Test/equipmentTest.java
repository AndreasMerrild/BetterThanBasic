package Test;

import Equipment.Chain;
import Equipment.EquipmentStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Adding chains, their km and choosing the one in use, remembered in the athlete's equipment file. */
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
        store.addChain("  Chain   A ", 1250.5);
        store.addChain("Kæde \"B\"", 0);
        store.useChain("1");
        store.useChain("2");
        List<Chain> expected = List.of(new Chain("1", "Chain A", 1250.5, false),
                new Chain("2", "Kæde \"B\"", 0, true));
        assertEquals(expected, store.chains());
        assertEquals(expected, new EquipmentStore(file).chains());
    }

    @Test
    void statingTheKmChangesOnlyThatChain() throws IOException {
        store.addChain("Chain A", 100);
        store.addChain("Chain B", 200);
        store.useChain("1");
        store.setChainKm("1", 350);
        List<Chain> expected = List.of(new Chain("1", "Chain A", 350, true), new Chain("2", "Chain B", 200, false));
        assertEquals(expected, new EquipmentStore(file).chains());
    }

    @Test
    void refusesADistanceThatMakesNoSense() throws IOException {
        store.addChain("Chain A", 100);
        assertThrows(IllegalArgumentException.class, () -> store.setChainKm("1", -1));
        assertThrows(IllegalArgumentException.class, () -> store.setChainKm("1", Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> store.setChainKm("7", 5));
        assertThrows(IllegalArgumentException.class, () -> store.addChain("Chain B", 100_001));
        assertEquals(List.of(new Chain("1", "Chain A", 100, false)), store.chains());
    }

    @Test
    void readsTypedInDistances() {
        assertEquals(0, EquipmentStore.parseKm(""));
        assertEquals(0, EquipmentStore.parseKm(null));
        assertEquals(1250.5, EquipmentStore.parseKm(" 1250,5 "));
        assertThrows(IllegalArgumentException.class, () -> EquipmentStore.parseKm("far"));
    }

    @Test
    void aChainSavedWithoutKmHasNone() throws IOException {
        Files.writeString(file, "{\"chains\":[{\"id\":\"1\",\"name\":\"Chain A\",\"inUse\":true}]}");
        assertEquals(List.of(new Chain("1", "Chain A", 0, true)), store.chains());
    }

    @Test
    void refusesEmptyLongAndTakenNames() throws IOException {
        store.addChain("Chain A", 0);
        assertThrows(IllegalArgumentException.class, () -> store.addChain(null, 0));
        assertThrows(IllegalArgumentException.class, () -> store.addChain("   ", 0));
        assertThrows(IllegalArgumentException.class, () -> store.addChain("x".repeat(61), 0));
        assertThrows(IllegalArgumentException.class, () -> store.addChain("chain a", 0));
        assertEquals(1, store.chains().size());
    }

    @Test
    void choosingAnUnknownChainKeepsTheCurrentOne() throws IOException {
        store.addChain("Chain A", 0);
        store.useChain("1");
        assertThrows(IllegalArgumentException.class, () -> store.useChain("7"));
        assertThrows(IllegalArgumentException.class, () -> store.useChain(null));
        assertEquals(List.of(new Chain("1", "Chain A", 0, true)), store.chains());
    }

    @Test
    void neverOverwritesAFileItCannotRead() throws IOException {
        Files.writeString(file, "{broken");
        assertThrows(IOException.class, () -> store.addChain("Chain A", 0));
        assertEquals("{broken", Files.readString(file));
    }
}
