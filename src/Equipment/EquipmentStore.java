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
    /** The choice for a ride that goes by what was in use (or the standard) when it started. */
    public static final String AUTOMATIC = "auto";
    /** The choice for a ride without any of the chains, e.g. on another bike. */
    public static final String NO_CHAIN = "none";

    private static final int MAX_NAME_LENGTH = 60;
    private static final int MAX_KM = 100_000;

    /**
     * Everything in the file.
     *
     * @param chains             the chains in the order they were added
     * @param rideChains         ride start (epoch ms) → a chain's id or {@link #NO_CHAIN}, where the athlete chose
     * @param indoorOutdoor      every change of the indoor/outdoor standard, oldest first
     * @param rideIndoorOutdoor  ride start (epoch ms) → indoor or outdoor, where the athlete chose
     */
    private record State(List<Chain> chains, Map<Long, String> rideChains, List<IndoorOutdoor.Switch> indoorOutdoor,
                         Map<Long, String> rideIndoorOutdoor) {
        State withChains(List<Chain> changed) {
            return new State(changed, rideChains, indoorOutdoor, rideIndoorOutdoor);
        }
    }

    private final Path file;
    /** Null until the file is read. */
    private State state;

    public EquipmentStore(Path file) {
        this.file = file;
    }

    private State state() throws IOException {
        if (state == null) {
            state = read();
        }
        return state;
    }

    public List<Chain> chains() throws IOException {
        return state().chains();
    }

    /**
     * Adds a chain that already has {@code km} on it at {@code now} (epoch ms), not in use yet. The name must be
     * new, so the chains can be told apart. A waxed chain needs the day it was last waxed, see {@link Chain}.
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
        save(state().withChains(changed));
    }

    /** Puts this chain in use instead of the one that was, from {@code now} (epoch ms). */
    public void useChain(String id, long now) throws IOException {
        requireChain(id);
        save(state().withChains(chains().stream().map(chain -> chain.withInUse(chain.id().equals(id), now)).toList()));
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
        return state().rideChains().getOrDefault(rideStart, AUTOMATIC);
    }

    /** Chooses the chain of one ride: a chain's id, {@link #NO_CHAIN} or {@link #AUTOMATIC}. */
    public void chooseRideChain(long rideStart, String choice) throws IOException {
        if (!AUTOMATIC.equals(choice) && !NO_CHAIN.equals(choice)) {
            requireChain(choice);
        }
        State current = state();
        save(new State(current.chains(), chosen(current.rideChains(), rideStart, choice), current.indoorOutdoor(),
                current.rideIndoorOutdoor()));
    }

    // ---- Indoor or outdoor ----

    /** The indoor/outdoor standard now: {@link IndoorOutdoor#INDOOR} or {@link IndoorOutdoor#OUTDOOR}. */
    public String indoorOutdoorStandard() throws IOException {
        return IndoorOutdoor.standardAt(state().indoorOutdoor(), Long.MAX_VALUE);
    }

    /** Makes rides indoor or outdoor by default from {@code now} (epoch ms); the rides before keep theirs. */
    public void setIndoorOutdoorStandard(String setting, long now) throws IOException {
        IndoorOutdoor.requireSetting(setting);
        if (setting.equals(indoorOutdoorStandard())) {
            return;
        }
        State current = state();
        List<IndoorOutdoor.Switch> changed = new ArrayList<>(current.indoorOutdoor());
        changed.add(new IndoorOutdoor.Switch(now, setting));
        save(new State(current.chains(), current.rideChains(), changed, current.rideIndoorOutdoor()));
    }

    /** Whether the ride starting at {@code rideStart} (epoch ms) was indoor or outdoor. */
    public String indoorOutdoorOf(long rideStart) throws IOException {
        String choice = rideIndoorOutdoorChoice(rideStart);
        return choice.equals(AUTOMATIC) ? automaticIndoorOutdoorOf(rideStart) : choice;
    }

    /** The standard when the ride started, whatever the athlete chose for it. */
    public String automaticIndoorOutdoorOf(long rideStart) throws IOException {
        return IndoorOutdoor.standardAt(state().indoorOutdoor(), rideStart);
    }

    /** What is chosen for the ride: indoor, outdoor or (the default) {@link #AUTOMATIC}. */
    public String rideIndoorOutdoorChoice(long rideStart) throws IOException {
        return state().rideIndoorOutdoor().getOrDefault(rideStart, AUTOMATIC);
    }

    /** Chooses whether one ride was indoor or outdoor, or {@link #AUTOMATIC} to go by the standard. */
    public void chooseRideIndoorOutdoor(long rideStart, String choice) throws IOException {
        if (!AUTOMATIC.equals(choice)) {
            IndoorOutdoor.requireSetting(choice);
        }
        State current = state();
        save(new State(current.chains(), current.rideChains(), current.indoorOutdoor(),
                chosen(current.rideIndoorOutdoor(), rideStart, choice)));
    }

    /** A copy of the choices per ride with this ride's choice; {@link #AUTOMATIC} removes it. */
    private static Map<Long, String> chosen(Map<Long, String> choices, long rideStart, String choice) {
        Map<Long, String> changed = new TreeMap<>(choices);
        if (AUTOMATIC.equals(choice)) {
            changed.remove(rideStart);
        } else {
            changed.put(rideStart, choice);
        }
        return changed;
    }

    /** Saves a changed version of one chain. */
    private void change(String id, UnaryOperator<Chain> change) throws IOException {
        requireChain(id);
        save(state().withChains(chains().stream()
                .map(chain -> chain.id().equals(id) ? change.apply(chain) : chain).toList()));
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
    private void save(State changed) throws IOException {
        Path folder = file.toAbsolutePath().getParent();
        Files.createDirectories(folder);
        Path temporary = folder.resolve(file.getFileName() + ".tmp");
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("chains", changed.chains().stream().map(Chain::toMap).toList());
        map.put("rideChains", changed.rideChains());
        map.put("indoorOutdoor", changed.indoorOutdoor().stream().map(IndoorOutdoor.Switch::toMap).toList());
        map.put("rideIndoorOutdoor", changed.rideIndoorOutdoor());
        Files.writeString(temporary, JsonWriter.write(map), StandardCharsets.UTF_8);
        Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        state = new State(List.copyOf(changed.chains()), changed.rideChains(), List.copyOf(changed.indoorOutdoor()),
                changed.rideIndoorOutdoor());
    }

    /** Reads the file; one that cannot be read is an error, so it is never overwritten with an empty list. */
    private State read() throws IOException {
        if (!Files.isRegularFile(file)) {
            return new State(List.of(), new TreeMap<>(), List.of(), new TreeMap<>());
        }
        try {
            long savedAt = Files.getLastModifiedTime(file).toMillis();
            Map<?, ?> map = (Map<?, ?>) JsonReader.parse(Files.readString(file, StandardCharsets.UTF_8));
            List<Chain> chains = ((List<?>) map.get("chains")).stream()
                    .map(chain -> Chain.fromMap((Map<?, ?>) chain, savedAt)).toList();
            // The rest is not there in older files.
            List<IndoorOutdoor.Switch> indoorOutdoor = map.get("indoorOutdoor") instanceof List<?> switches
                    ? switches.stream().map(change -> IndoorOutdoor.Switch.fromMap((Map<?, ?>) change)).toList()
                    : List.of();
            return new State(chains, perRide(map.get("rideChains")), indoorOutdoor, perRide(map.get("rideIndoorOutdoor")));
        } catch (RuntimeException exception) {
            throw new IOException("Could not read " + file.getFileName() + ": " + exception.getMessage(), exception);
        }
    }

    /** Saved choices per ride: ride start (as text in the file) → choice; none when missing. */
    private static Map<Long, String> perRide(Object saved) {
        Map<Long, String> choices = new TreeMap<>();
        if (saved instanceof Map<?, ?> map) {
            map.forEach((start, choice) -> choices.put(Long.parseLong((String) start), (String) choice));
        }
        return choices;
    }
}
