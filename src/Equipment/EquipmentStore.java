package Equipment;

import Fit.JsonReader;
import Fit.JsonWriter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.UnaryOperator;

/**
 * One athlete's equipment, kept in a small JSON file. Not in the ride cache, because that one may be
 * deleted to rebuild it and the equipment cannot be worked out again from the training files.
 */
public final class EquipmentStore {
    /** The choice for a ride that uses the chain that was in use when it started. */
    public static final String AUTOMATIC = "auto";
    /** The choice for a ride without any of the chains, e.g. on another bike. */
    public static final String NO_CHAIN = "none";

    private static final int MAX_NAME_LENGTH = 60;
    private static final int MAX_KM = 100_000;

    private final Path file;
    /** The chains in the order they were added; null until the file is read. */
    private List<Chain> chains;
    /** Ride start (epoch ms) → a chain's id or {@link #NO_CHAIN}, for the rides where the athlete chose. */
    private Map<Long, String> rideChains;

    public EquipmentStore(Path file) {
        this.file = file;
    }

    public List<Chain> chains() throws IOException {
        if (chains == null) {
            read();
        }
        return chains;
    }

    /**
     * Adds a chain that already has {@code km} on it at {@code now} (epoch ms), not in use yet. The name must be new, so the
     * chains can be told apart. A waxed chain needs the day it was last waxed, see {@link Chain}.
     */
    public void addChain(String name, double km, boolean waxed, LocalDate lastWaxed, long now) throws IOException {
        String clean = name == null ? "" : name.replaceAll("\\p{Cntrl}", " ").trim().replaceAll("\\s+", " ");
        if (clean.isEmpty()) {
            throw new IllegalArgumentException("Please give the chain a name");
        }
        if (clean.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("The name can be at most " + MAX_NAME_LENGTH + " characters");
        }
        if (chains().stream().anyMatch(chain -> chain.name().equalsIgnoreCase(clean))) {
            throw new IllegalArgumentException("There is already a chain with this name");
        }
        requireValidKm(km);
        long highestId = chains().stream().mapToLong(chain -> Long.parseLong(chain.id())).max().orElse(0);
        List<Chain> changed = new ArrayList<>(chains());
        changed.add(new Chain(String.valueOf(highestId + 1), clean, km, now, List.of(), waxed, lastWaxed));
        save(changed, rideChains);
    }

    /** Puts this chain in use instead of the one that was, from {@code now} (epoch ms). */
    public void useChain(String id, long now) throws IOException {
        requireChain(id);
        save(chains().stream().map(chain -> chain.withInUse(chain.id().equals(id), now)).toList(), rideChains);
    }

    /** States the distance on this chain at {@code now} (epoch ms): rides after that are added to it. */
    public void setChainKm(String id, double km, long now) throws IOException {
        requireValidKm(km);
        change(id, chain -> chain.withKm(km, now));
    }

    /** States whether this chain is waxed and, only when it is, the day it was last waxed. */
    public void setChainWax(String id, boolean waxed, LocalDate lastWaxed) throws IOException {
        change(id, chain -> chain.withWax(waxed, lastWaxed));
    }

    // ---- The chain of a ride ----

    /** The chain the ride starting at {@code rideStart} (epoch ms) was ridden with, or null for none. */
    public Chain chainOf(long rideStart) throws IOException {
        String choice = rideChainChoice(rideStart);
        if (choice.equals(AUTOMATIC)) {
            return automaticChainOf(rideStart);
        }
        return chains().stream().filter(chain -> chain.id().equals(choice)).findFirst().orElse(null);
    }

    /** The chain that was in use when the ride started, whatever the athlete chose for it; null for none. */
    public Chain automaticChainOf(long rideStart) throws IOException {
        return chains().stream().filter(chain -> chain.wasInUse(rideStart)).findFirst().orElse(null);
    }

    /** What is chosen for the ride: a chain's id, {@link #NO_CHAIN} or (the default) {@link #AUTOMATIC}. */
    public String rideChainChoice(long rideStart) throws IOException {
        chains(); // reads the file the first time
        return rideChains.getOrDefault(rideStart, AUTOMATIC);
    }

    /** Chooses the chain of one ride: a chain's id, {@link #NO_CHAIN} or {@link #AUTOMATIC}. */
    public void chooseRideChain(long rideStart, String choice) throws IOException {
        List<Chain> current = chains();
        Map<Long, String> changed = new TreeMap<>(rideChains);
        if (AUTOMATIC.equals(choice)) {
            changed.remove(rideStart);
        } else {
            if (!NO_CHAIN.equals(choice)) {
                requireChain(choice);
            }
            changed.put(rideStart, choice);
        }
        save(current, changed);
    }

    /** Saves a changed version of one chain. */
    private void change(String id, UnaryOperator<Chain> change) throws IOException {
        requireChain(id);
        save(chains().stream().map(chain -> chain.id().equals(id) ? change.apply(chain) : chain).toList(), rideChains);
    }

    /** A typed-in distance (with a decimal point or comma); empty means 0. */
    public static double parseKm(String text) {
        if (text == null || text.isBlank()) {
            return 0;
        }
        try {
            return Double.parseDouble(text.trim().replace(',', '.'));
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("The distance must be a number of km");
        }
    }

    private static void requireValidKm(double km) {
        if (!(km >= 0 && km <= MAX_KM)) { // also refuses NaN
            throw new IllegalArgumentException("The distance must be from 0 to " + MAX_KM + " km");
        }
    }

    private void requireChain(String id) throws IOException {
        if (chains().stream().noneMatch(chain -> chain.id().equals(id))) {
            throw new IllegalArgumentException("No such chain");
        }
    }

    /** Writes a new file first and then swaps it in, so a crash halfway never leaves a broken file. */
    private void save(List<Chain> changedChains, Map<Long, String> changedRides) throws IOException {
        Path folder = file.toAbsolutePath().getParent();
        Files.createDirectories(folder);
        Path temporary = folder.resolve(file.getFileName() + ".tmp");
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("chains", changedChains.stream().map(Chain::toMap).toList());
        map.put("rideChains", changedRides);
        Files.writeString(temporary, JsonWriter.write(map), StandardCharsets.UTF_8);
        Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        chains = List.copyOf(changedChains);
        rideChains = changedRides;
    }

    /** Reads the file; one that cannot be read is an error, so it is never overwritten with an empty list. */
    private void read() throws IOException {
        List<Chain> savedChains = List.of();
        Map<Long, String> savedRides = new TreeMap<>();
        if (Files.isRegularFile(file)) {
            try {
                long savedAt = Files.getLastModifiedTime(file).toMillis();
                Map<?, ?> map = (Map<?, ?>) JsonReader.parse(Files.readString(file, StandardCharsets.UTF_8));
                savedChains = ((List<?>) map.get("chains")).stream()
                        .map(chain -> Chain.fromMap((Map<?, ?>) chain, savedAt)).toList();
                if (map.get("rideChains") instanceof Map<?, ?> choices) { // not there in older files
                    choices.forEach((start, choice) -> savedRides.put(Long.parseLong((String) start), (String) choice));
                }
            } catch (RuntimeException exception) {
                throw new IOException("Could not read " + file.getFileName() + ": " + exception.getMessage(), exception);
            }
        }
        chains = savedChains;
        rideChains = savedRides;
    }
}
