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
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

/**
 * One athlete's equipment, kept in a small JSON file: the bikes, and the chains that belong to each. Not in
 * the ride cache, because that one may be deleted to rebuild it and the equipment cannot be worked out again
 * from the training files.
 */
public final class EquipmentStore {
    /** The choice for a ride that goes by what was in use (or the standard) when it started. */
    public static final String AUTOMATIC = "auto";
    /** The choice for a ride that counts for none of the bike's chains. */
    public static final String NO_CHAIN = "none";
    /** The name of the bike that gets the chains saved before there were bikes. */
    public static final String FIRST_BIKE_NAME = "My bike";

    private static final String FIRST_BIKE_ID = "1";
    private static final int MAX_NAME_LENGTH = 60;
    private static final int MAX_KM = 100_000;

    /**
     * Everything in the file.
     *
     * @param bikes              the bikes in the order they were added
     * @param chains             the chains of all bikes in the order they were added
     * @param rideBikes          ride start (epoch ms) → a bike's id, where the athlete chose
     * @param rideChains         ride start (epoch ms) → a chain's id or {@link #NO_CHAIN}, where the athlete chose
     * @param indoorOutdoor      every change of the indoor/outdoor standard, oldest first
     * @param rideIndoorOutdoor  ride start (epoch ms) → indoor or outdoor, where the athlete chose
     */
    private record State(List<Bike> bikes, List<Chain> chains, Map<Long, String> rideBikes,
                         Map<Long, String> rideChains, List<IndoorOutdoor.Switch> indoorOutdoor,
                         Map<Long, String> rideIndoorOutdoor) {
        State {
            bikes = List.copyOf(bikes);
            chains = List.copyOf(chains);
            indoorOutdoor = List.copyOf(indoorOutdoor);
        }

        State withBikes(List<Bike> changed) {
            return new State(changed, chains, rideBikes, rideChains, indoorOutdoor, rideIndoorOutdoor);
        }

        State withChains(List<Chain> changed) {
            return new State(bikes, changed, rideBikes, rideChains, indoorOutdoor, rideIndoorOutdoor);
        }

        State withRideBikes(Map<Long, String> changed) {
            return new State(bikes, chains, changed, rideChains, indoorOutdoor, rideIndoorOutdoor);
        }

        State withRideChains(Map<Long, String> changed) {
            return new State(bikes, chains, rideBikes, changed, indoorOutdoor, rideIndoorOutdoor);
        }

        State withIndoorOutdoor(List<IndoorOutdoor.Switch> changed) {
            return new State(bikes, chains, rideBikes, rideChains, changed, rideIndoorOutdoor);
        }

        State withRideIndoorOutdoor(Map<Long, String> changed) {
            return new State(bikes, chains, rideBikes, rideChains, indoorOutdoor, changed);
        }
    }

    private final Path file;
    /** Null until the file is read. */
    private State state;
    /** A copy that shows what a change would do, see {@link #withoutBike}; it is never saved. */
    private final boolean preview;

    public EquipmentStore(Path file) {
        this(file, null, false);
    }

    private EquipmentStore(Path file, State state, boolean preview) {
        this.file = file;
        this.state = state;
        this.preview = preview;
    }

    private State state() throws IOException {
        if (state == null) {
            state = read();
        }
        return state;
    }

    // ---- Bikes ----

    public List<Bike> bikes() throws IOException {
        return state().bikes();
    }

    /**
     * Adds a bike; its name must be new. The first one is in use all along, as there is no other bike the rides
     * can have been on; any later one is not in use yet.
     */
    public void addBike(String name) throws IOException {
        String clean = cleanName("bike", name, bikes().stream().map(Bike::name));
        List<Period> periods = bikes().isEmpty() ? List.of(new Period(0, null)) : List.of();
        List<Bike> changed = new ArrayList<>(bikes());
        changed.add(new Bike(nextId(bikes().stream().map(Bike::id)), clean, periods));
        save(state().withBikes(changed));
    }

    public void renameBike(String id, String name) throws IOException {
        requireBike(id);
        String clean = cleanName("bike", name, bikes().stream().filter(bike -> !bike.id().equals(id)).map(Bike::name));
        save(state().withBikes(bikes().stream().map(bike -> bike.id().equals(id) ? bike.withName(clean) : bike).toList()));
    }

    /** Puts this bike in use instead of the one that was, from {@code now} (epoch ms). */
    public void useBike(String id, long now) throws IOException {
        requireBike(id);
        save(state().withBikes(bikes().stream().map(bike -> bike.withInUse(bike.id().equals(id), now)).toList()));
    }

    /**
     * Deletes a bike with all its chains. The rides stay; the ones chosen to be on it, or on one of its chains,
     * go back to automatic. When it was the bike in use, new rides have no bike until another is put in use.
     */
    public void deleteBike(String id) throws IOException {
        save(withoutBike(id).state());
    }

    /** What the equipment would be without this bike (see {@link #deleteBike}), as an unsaved copy. */
    public EquipmentStore withoutBike(String id) throws IOException {
        requireBike(id);
        List<String> itsChains = chains().stream().filter(chain -> chain.bike().equals(id)).map(Chain::id).toList();
        State current = state();
        return new EquipmentStore(file, new State(
                current.bikes().stream().filter(bike -> !bike.id().equals(id)).toList(),
                current.chains().stream().filter(chain -> !chain.bike().equals(id)).toList(),
                withoutChoices(current.rideBikes(), List.of(id)), withoutChoices(current.rideChains(), itsChains),
                current.indoorOutdoor(), current.rideIndoorOutdoor()), true);
    }

    // ---- Chains ----

    /** The chains of all bikes. */
    public List<Chain> chains() throws IOException {
        return state().chains();
    }

    /** The chains that belong to this bike. */
    public List<Chain> chainsOf(Bike bike) throws IOException {
        return chains().stream().filter(chain -> chain.bike().equals(bike.id())).toList();
    }

    /**
     * Adds a chain to a bike, that already has {@code km} on it at {@code now} (epoch ms) and is not in use yet.
     * The name must be new on that bike, so its chains can be told apart. A waxed chain needs the day it was
     * last waxed, see {@link Chain}.
     */
    public void addChain(String bike, String name, double km, boolean waxed, LocalDate lastWaxed, long now)
            throws IOException {
        requireBike(bike);
        String clean = cleanName("chain", name,
                chains().stream().filter(chain -> chain.bike().equals(bike)).map(Chain::name));
        requireValidKm(km);
        List<Chain> changed = new ArrayList<>(chains());
        changed.add(new Chain(nextId(chains().stream().map(Chain::id)), bike, clean, km, now, List.of(), waxed, lastWaxed));
        save(state().withChains(changed));
    }

    /** Puts this chain in use on its bike instead of the one that was, from {@code now} (epoch ms). */
    public void useChain(String id, long now) throws IOException {
        String bike = requireChain(id).bike();
        save(state().withChains(chains().stream()
                .map(chain -> chain.bike().equals(bike) ? chain.withInUse(chain.id().equals(id), now) : chain).toList()));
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

    /** Saves a changed version of one chain. */
    private void change(String id, UnaryOperator<Chain> change) throws IOException {
        requireChain(id);
        save(state().withChains(chains().stream()
                .map(chain -> chain.id().equals(id) ? change.apply(chain) : chain).toList()));
    }

    /**
     * Deletes a chain. The rides stay; the ones chosen to be ridden with it go back to automatic. When it was the
     * chain in use on its bike, new rides there have no chain until another is put in use.
     */
    public void deleteChain(String id) throws IOException {
        save(withoutChain(id).state());
    }

    /** What the equipment would be without this chain (see {@link #deleteChain}), as an unsaved copy. */
    public EquipmentStore withoutChain(String id) throws IOException {
        requireChain(id);
        State current = state();
        return new EquipmentStore(file, current.withChains(current.chains().stream()
                .filter(chain -> !chain.id().equals(id)).toList())
                .withRideChains(withoutChoices(current.rideChains(), List.of(id))), true);
    }

    /** A copy of the choices per ride without those of the deleted {@code ids}; those rides are automatic again. */
    private static Map<Long, String> withoutChoices(Map<Long, String> choices, List<String> ids) {
        Map<Long, String> changed = new TreeMap<>(choices);
        changed.values().removeIf(ids::contains);
        return changed;
    }

    // ---- The bike of a ride ----

    /** The bike the ride starting at {@code rideStart} (epoch ms) was ridden on, or null for none. */
    public Bike bikeOf(long rideStart) throws IOException {
        String choice = rideBikeChoice(rideStart);
        if (choice.equals(AUTOMATIC)) {
            return automaticBikeOf(rideStart);
        }
        return bikes().stream().filter(bike -> bike.id().equals(choice)).findFirst().orElse(null);
    }

    /** The bike that was in use when the ride started, whatever the athlete chose for it; null for none. */
    public Bike automaticBikeOf(long rideStart) throws IOException {
        return bikes().stream().filter(bike -> bike.wasInUse(rideStart)).findFirst().orElse(null);
    }

    /** What is chosen for the ride: a bike's id or (the default) {@link #AUTOMATIC}. */
    public String rideBikeChoice(long rideStart) throws IOException {
        return state().rideBikes().getOrDefault(rideStart, AUTOMATIC);
    }

    /**
     * Chooses the bike of one ride: a bike's id or {@link #AUTOMATIC}. When that is another bike than before,
     * the ride's chain is automatic again, as the chain chosen before belongs to the other bike.
     */
    public void chooseRideBike(long rideStart, String choice) throws IOException {
        if (!AUTOMATIC.equals(choice)) {
            requireBike(choice);
        }
        Bike chosen = AUTOMATIC.equals(choice) ? automaticBikeOf(rideStart)
                : bikes().stream().filter(bike -> bike.id().equals(choice)).findFirst().orElse(null);
        State changed = state().withRideBikes(chosen(state().rideBikes(), rideStart, choice));
        if (!Objects.equals(chosen, bikeOf(rideStart))) {
            changed = changed.withRideChains(chosen(changed.rideChains(), rideStart, AUTOMATIC));
        }
        save(changed);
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

    /** The chain in use on the ride's bike when it started, whatever chain the athlete chose for it; null for none. */
    public Chain automaticChainOf(long rideStart) throws IOException {
        Bike bike = bikeOf(rideStart);
        if (bike == null) {
            return null;
        }
        return chainsOf(bike).stream().filter(chain -> chain.wasInUse(rideStart)).findFirst().orElse(null);
    }

    /** What is chosen for the ride: a chain's id, {@link #NO_CHAIN} or (the default) {@link #AUTOMATIC}. */
    public String rideChainChoice(long rideStart) throws IOException {
        return state().rideChains().getOrDefault(rideStart, AUTOMATIC);
    }

    /** Chooses the chain of one ride: the id of a chain of the ride's bike, {@link #NO_CHAIN} or {@link #AUTOMATIC}. */
    public void chooseRideChain(long rideStart, String choice) throws IOException {
        if (!AUTOMATIC.equals(choice) && !NO_CHAIN.equals(choice)) {
            Bike bike = bikeOf(rideStart);
            if (!requireChain(choice).bike().equals(bike == null ? null : bike.id())) {
                throw new IllegalArgumentException("That chain does not belong to the bike of this ride");
            }
        }
        save(state().withRideChains(chosen(state().rideChains(), rideStart, choice)));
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
        List<IndoorOutdoor.Switch> changed = new ArrayList<>(state().indoorOutdoor());
        changed.add(new IndoorOutdoor.Switch(now, setting));
        save(state().withIndoorOutdoor(changed));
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
        save(state().withRideIndoorOutdoor(chosen(state().rideIndoorOutdoor(), rideStart, choice)));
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

    // ---- Checks ----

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

    /** The typed-in name of a {@code kind} of equipment, tidied; refused when empty, too long or in {@code taken}. */
    private static String cleanName(String kind, String name, Stream<String> taken) {
        String clean = name == null ? "" : name.replaceAll("\\p{Cntrl}", " ").trim().replaceAll("\\s+", " ");
        if (clean.isEmpty()) {
            throw new IllegalArgumentException("Please give the " + kind + " a name");
        }
        if (clean.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("The name can be at most " + MAX_NAME_LENGTH + " characters");
        }
        if (taken.anyMatch(clean::equalsIgnoreCase)) {
            throw new IllegalArgumentException("There is already a " + kind + " with this name");
        }
        return clean;
    }

    private static String nextId(Stream<String> ids) {
        return String.valueOf(ids.mapToLong(Long::parseLong).max().orElse(0) + 1);
    }

    private void requireBike(String id) throws IOException {
        if (bikes().stream().noneMatch(bike -> bike.id().equals(id))) {
            throw new IllegalArgumentException("No such bike");
        }
    }

    private Chain requireChain(String id) throws IOException {
        return chains().stream().filter(chain -> chain.id().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No such chain"));
    }

    // ---- The file ----

    /** Writes a new file first and then swaps it in, so a crash halfway never leaves a broken file. */
    private void save(State changed) throws IOException {
        if (preview) {
            throw new IllegalStateException("A preview of a change is never saved");
        }
        Path folder = file.toAbsolutePath().getParent();
        Files.createDirectories(folder);
        Path temporary = folder.resolve(file.getFileName() + ".tmp");
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("bikes", changed.bikes().stream().map(Bike::toMap).toList());
        map.put("chains", changed.chains().stream().map(Chain::toMap).toList());
        map.put("rideBikes", changed.rideBikes());
        map.put("rideChains", changed.rideChains());
        map.put("indoorOutdoor", changed.indoorOutdoor().stream().map(IndoorOutdoor.Switch::toMap).toList());
        map.put("rideIndoorOutdoor", changed.rideIndoorOutdoor());
        Files.writeString(temporary, JsonWriter.write(map), StandardCharsets.UTF_8);
        Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        state = changed;
    }

    /** Reads the file; one that cannot be read is an error, so it is never overwritten with an empty list. */
    private State read() throws IOException {
        if (!Files.isRegularFile(file)) {
            return new State(List.of(), List.of(), new TreeMap<>(), new TreeMap<>(), List.of(), new TreeMap<>());
        }
        try {
            long savedAt = Files.getLastModifiedTime(file).toMillis();
            Map<?, ?> map = (Map<?, ?>) JsonReader.parse(Files.readString(file, StandardCharsets.UTF_8));
            List<Chain> chains = ((List<?>) map.get("chains")).stream()
                    .map(chain -> Chain.fromMap((Map<?, ?>) chain, FIRST_BIKE_ID, savedAt)).toList();
            // The rest is not there in older files.
            List<IndoorOutdoor.Switch> indoorOutdoor = map.get("indoorOutdoor") instanceof List<?> switches
                    ? switches.stream().map(change -> IndoorOutdoor.Switch.fromMap((Map<?, ?>) change)).toList()
                    : List.of();
            return new State(bikes(map.get("bikes"), chains), chains, perRide(map.get("rideBikes")),
                    perRide(map.get("rideChains")), indoorOutdoor, perRide(map.get("rideIndoorOutdoor")));
        } catch (RuntimeException exception) {
            throw new IOException("Could not read " + file.getFileName() + ": " + exception.getMessage(), exception);
        }
    }

    /**
     * The saved bikes. A file from before there were bikes gets one for the chains it has, in use all along, so
     * every ride keeps the chain it had.
     */
    private static List<Bike> bikes(Object saved, List<Chain> chains) {
        if (saved instanceof List<?> bikes) {
            return bikes.stream().map(bike -> Bike.fromMap((Map<?, ?>) bike)).toList();
        }
        return chains.isEmpty() ? List.of()
                : List.of(new Bike(FIRST_BIKE_ID, FIRST_BIKE_NAME, List.of(new Period(0, null))));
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
