package Equipment;

import Fit.JsonFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

/**
 * One athlete's equipment, kept in a small JSON file: the bikes, and the parts that belong to each (chains,
 * wheelsets and tyres, see {@link BikePart}). Not in the ride cache, because that one may be deleted to rebuild it and the
 * equipment cannot be worked out again from the training files.
 */
public final class EquipmentStore {
    /** The choice for a ride that goes by what was in use (or the standard) when it started. */
    public static final String AUTOMATIC = "auto";
    /** The choice for a ride that counts for none of the bike's parts of a kind (chains, wheelsets, tyres). */
    public static final String NONE = "none";
    /** The same as {@link #NONE}, for chains. */
    public static final String NO_CHAIN = NONE;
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
     * @param wheels             the wheelsets of all bikes in the order they were added
     * @param tyres              the sets of tyres of all bikes in the order they were added
     * @param rideBikes          ride start (epoch ms) → a bike's id, where the athlete chose
     * @param rideChains         ride start (epoch ms) → a chain's id or {@link #NONE}, where the athlete chose
     * @param rideWheels         ride start (epoch ms) → a wheelset's id or {@link #NONE}, where the athlete chose
     * @param rideTyres          ride start (epoch ms) → a set of tyres' id or {@link #NONE}, where the athlete chose
     * @param indoorOutdoor      every change of the indoor/outdoor standard, oldest first
     * @param rideIndoorOutdoor  ride start (epoch ms) → indoor or outdoor, where the athlete chose
     */
    private record State(List<Bike> bikes, List<Chain> chains, List<Wheel> wheels, List<Tyre> tyres,
                         Map<Long, String> rideBikes, Map<Long, String> rideChains, Map<Long, String> rideWheels,
                         Map<Long, String> rideTyres,
                         List<IndoorOutdoor.Switch> indoorOutdoor, Map<Long, String> rideIndoorOutdoor) {
        State {
            bikes = List.copyOf(bikes);
            chains = List.copyOf(chains);
            wheels = List.copyOf(wheels);
            tyres = List.copyOf(tyres);
            indoorOutdoor = List.copyOf(indoorOutdoor);
        }

        State withBikes(List<Bike> changed) {
            return new State(changed, chains, wheels, tyres, rideBikes, rideChains, rideWheels, rideTyres,
                    indoorOutdoor, rideIndoorOutdoor);
        }

        State withChains(List<Chain> changed) {
            return new State(bikes, changed, wheels, tyres, rideBikes, rideChains, rideWheels, rideTyres,
                    indoorOutdoor, rideIndoorOutdoor);
        }

        State withWheels(List<Wheel> changed) {
            return new State(bikes, chains, changed, tyres, rideBikes, rideChains, rideWheels, rideTyres,
                    indoorOutdoor, rideIndoorOutdoor);
        }

        State withChangedWheel(String id, UnaryOperator<Wheel> change) {
            return withWheels(wheels.stream().map(wheel -> wheel.id().equals(id) ? change.apply(wheel) : wheel).toList());
        }

        State withTyres(List<Tyre> changed) {
            return new State(bikes, chains, wheels, changed, rideBikes, rideChains, rideWheels, rideTyres,
                    indoorOutdoor, rideIndoorOutdoor);
        }

        State withRideBikes(Map<Long, String> changed) {
            return new State(bikes, chains, wheels, tyres, changed, rideChains, rideWheels, rideTyres,
                    indoorOutdoor, rideIndoorOutdoor);
        }

        State withRideChains(Map<Long, String> changed) {
            return new State(bikes, chains, wheels, tyres, rideBikes, changed, rideWheels, rideTyres,
                    indoorOutdoor, rideIndoorOutdoor);
        }

        State withRideWheels(Map<Long, String> changed) {
            return new State(bikes, chains, wheels, tyres, rideBikes, rideChains, changed, rideTyres,
                    indoorOutdoor, rideIndoorOutdoor);
        }

        State withRideTyres(Map<Long, String> changed) {
            return new State(bikes, chains, wheels, tyres, rideBikes, rideChains, rideWheels, changed,
                    indoorOutdoor, rideIndoorOutdoor);
        }

        State withIndoorOutdoor(List<IndoorOutdoor.Switch> changed) {
            return new State(bikes, chains, wheels, tyres, rideBikes, rideChains, rideWheels, rideTyres,
                    changed, rideIndoorOutdoor);
        }

        State withRideIndoorOutdoor(Map<Long, String> changed) {
            return new State(bikes, chains, wheels, tyres, rideBikes, rideChains, rideWheels, rideTyres,
                    indoorOutdoor, changed);
        }
    }

    /**
     * A kind of {@link BikePart}: where its parts and the choices per ride are kept in the {@link State}.
     *
     * @param name what one is called in messages, e.g. "chain"
     */
    private record Kind<T extends BikePart<T>>(String name, Function<State, List<T>> parts,
                                               BiFunction<State, List<T>, State> withParts,
                                               Function<State, Map<Long, String>> choices,
                                               BiFunction<State, Map<Long, String>, State> withChoices) {
    }

    private static final Kind<Chain> CHAINS = new Kind<>("chain", State::chains, State::withChains,
            State::rideChains, State::withRideChains);
    private static final Kind<Wheel> WHEELS = new Kind<>("wheelset", State::wheels, State::withWheels,
            State::rideWheels, State::withRideWheels);
    private static final Kind<Tyre> TYRES = new Kind<>("set of tyres", State::tyres, State::withTyres,
            State::rideTyres, State::withRideTyres);
    private static final List<Kind<?>> KINDS = List.of(CHAINS, WHEELS, TYRES);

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
     * Deletes a bike with all its parts. The rides stay; the ones chosen to be on it, or ridden with one of its
     * parts, go back to automatic. When it was the bike in use, new rides have no bike until another is put in use.
     */
    public void deleteBike(String id) throws IOException {
        save(withoutBike(id).state());
    }

    /** What the equipment would be without this bike (see {@link #deleteBike}), as an unsaved copy. */
    public EquipmentStore withoutBike(String id) throws IOException {
        requireBike(id);
        State changed = state().withBikes(bikes().stream().filter(bike -> !bike.id().equals(id)).toList());
        changed = changed.withRideBikes(withoutChoices(changed.rideBikes(), List.of(id)));
        for (Kind<?> kind : KINDS) {
            changed = withoutPartsOfBike(changed, kind, id);
        }
        return new EquipmentStore(file, changed, true);
    }

    private static <T extends BikePart<T>> State withoutPartsOfBike(State state, Kind<T> kind, String bike) {
        List<T> parts = kind.parts().apply(state);
        List<String> itsParts = parts.stream().filter(part -> part.bike().equals(bike)).map(BikePart::id).toList();
        State changed = kind.withParts().apply(state, parts.stream().filter(part -> !part.bike().equals(bike)).toList());
        return kind.withChoices().apply(changed, withoutChoices(kind.choices().apply(changed), itsParts));
    }

    // ---- Chains ----

    /** The chains of all bikes. */
    public List<Chain> chains() throws IOException {
        return CHAINS.parts().apply(state());
    }

    /** The chains that belong to this bike. */
    public List<Chain> chainsOf(Bike bike) throws IOException {
        return partsOf(CHAINS, bike);
    }

    /**
     * Adds a chain to a bike, that already has {@code km} on it at {@code now} (epoch ms) and is not in use yet.
     * The name must be new on that bike, so its chains can be told apart. A waxed chain needs the day it was
     * last waxed, see {@link Chain}.
     */
    public void addChain(String bike, String name, double km, boolean waxed, LocalDate lastWaxed, long now)
            throws IOException {
        addPart(CHAINS, bike, name, km, (id, clean) -> new Chain(id, bike, clean, km, now, List.of(), List.of(),
                waxed, lastWaxed));
    }

    /** Puts this chain in use on its bike instead of the one that was, from {@code now} (epoch ms). */
    public void useChain(String id, long now) throws IOException {
        usePart(CHAINS, id, now);
    }

    /** States the distance on this chain at {@code now} (epoch ms): rides after that are added to it. */
    public void setChainKm(String id, double km, long now) throws IOException {
        setPartKm(CHAINS, id, km, now);
    }

    /** States whether this chain is waxed and, only when it is, the day it was last waxed. */
    public void setChainWax(String id, boolean waxed, LocalDate lastWaxed) throws IOException {
        changePart(CHAINS, id, chain -> chain.withWax(waxed, lastWaxed));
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
        return withoutPart(CHAINS, id);
    }

    /** The chain the ride starting at {@code rideStart} (epoch ms) was ridden with, or null for none. */
    public Chain chainOf(long rideStart) throws IOException {
        return partOf(CHAINS, rideStart);
    }

    /** The chain in use on the ride's bike when it started, whatever chain the athlete chose for it; null for none. */
    public Chain automaticChainOf(long rideStart) throws IOException {
        return automaticPartOf(CHAINS, rideStart);
    }

    /** What is chosen for the ride: a chain's id, {@link #NONE} or (the default) {@link #AUTOMATIC}. */
    public String rideChainChoice(long rideStart) throws IOException {
        return rideChoice(CHAINS, rideStart);
    }

    /** Chooses the chain of one ride: the id of a chain of the ride's bike, {@link #NONE} or {@link #AUTOMATIC}. */
    public void chooseRideChain(long rideStart, String choice) throws IOException {
        chooseRidePart(CHAINS, rideStart, choice);
    }

    // ---- Wheelsets ----

    /** The wheelsets of all bikes. */
    public List<Wheel> wheels() throws IOException {
        return WHEELS.parts().apply(state());
    }

    /** The wheelsets that belong to this bike. */
    public List<Wheel> wheelsOf(Bike bike) throws IOException {
        return partsOf(WHEELS, bike);
    }

    /** Adds a wheelset to a bike, like {@link #addChain} but without waxing. */
    public void addWheel(String bike, String name, double km, long now) throws IOException {
        addPart(WHEELS, bike, name, km, (id, clean) -> new Wheel(id, bike, clean, km, now, List.of(), List.of(),
                null));
    }

    /**
     * Puts this wheelset in use on its bike instead of the one that was, from {@code now} (epoch ms), and the tyres
     * on it with it; see {@link #setWheelTyre}.
     */
    public void useWheel(String id, long now) throws IOException {
        String bike = requirePart(WHEELS, id).bike();
        save(tyresWithWheels(putInUse(state(), WHEELS, bike, id, now), bike, now));
    }

    /**
     * States at {@code now} (epoch ms) which set of tyres of the same bike is on this wheelset; null or empty for
     * none. Tyres on a wheelset are in use exactly when it is, and can be on one wheelset only: they are taken off
     * any other.
     */
    public void setWheelTyre(String id, String tyre, long now) throws IOException {
        String bike = requirePart(WHEELS, id).bike();
        String chosen = tyre == null || tyre.isBlank() ? null : tyre;
        if (chosen != null && !requirePart(TYRES, chosen).bike().equals(bike)) {
            throw new IllegalArgumentException("Those tyres do not belong to the bike of this wheelset");
        }
        save(tyresWithWheels(withTyreOnWheel(state(), id, chosen), bike, now));
    }

    /** The wheelset with this set of tyres on it; null for none. */
    public Wheel wheelWith(Tyre tyre) throws IOException {
        return wheelWithTyre(state(), tyre.id());
    }

    private static Wheel wheelWithTyre(State state, String tyre) {
        return state.wheels().stream().filter(wheel -> tyre.equals(wheel.tyre())).findFirst().orElse(null);
    }

    /** The wheelset in use on this bike now; null for none. */
    private static Wheel wheelInUse(State state, String bike) {
        return state.wheels().stream().filter(wheel -> wheel.bike().equals(bike) && wheel.inUse()).findFirst().orElse(null);
    }

    /** With these tyres on this wheelset and no longer on any other; {@code tyre} null takes off the ones on it. */
    private static State withTyreOnWheel(State state, String wheelId, String tyre) {
        return withoutTyreOnWheels(state, tyre).withChangedWheel(wheelId, wheel -> wheel.withTyre(tyre));
    }

    /** With this set of tyres taken off the wheelset it is on, if any. */
    private static State withoutTyreOnWheels(State state, String tyre) {
        Wheel carrier = tyre == null ? null : wheelWithTyre(state, tyre);
        return carrier == null ? state : state.withChangedWheel(carrier.id(), wheel -> wheel.withTyre(null));
    }

    /**
     * After a change of the wheelsets of a bike: puts the tyres on the wheelset in use in use too. When none are
     * saved on it, the tyres in use stay so, unless they are on a wheelset that is not in use.
     */
    private static State tyresWithWheels(State state, String bike, long now) {
        Wheel inUse = wheelInUse(state, bike);
        if (inUse != null && inUse.tyre() != null) {
            return putInUse(state, TYRES, bike, inUse.tyre(), now);
        }
        boolean onAnotherWheel = state.tyres().stream().anyMatch(tyre -> tyre.bike().equals(bike) && tyre.inUse()
                && wheelWithTyre(state, tyre.id()) != null);
        return onAnotherWheel ? putInUse(state, TYRES, bike, null, now) : state;
    }

    /** States the distance on this wheelset at {@code now} (epoch ms): rides after that are added to it. */
    public void setWheelKm(String id, double km, long now) throws IOException {
        setPartKm(WHEELS, id, km, now);
    }

    /** Deletes a wheelset, like {@link #deleteChain}. */
    public void deleteWheel(String id) throws IOException {
        save(withoutWheel(id).state());
    }

    /** What the equipment would be without this wheelset, as an unsaved copy. */
    public EquipmentStore withoutWheel(String id) throws IOException {
        return withoutPart(WHEELS, id);
    }

    /** The wheelset the ride starting at {@code rideStart} (epoch ms) was ridden with, or null for none. */
    public Wheel wheelOf(long rideStart) throws IOException {
        return partOf(WHEELS, rideStart);
    }

    /**
     * Whether the ride adds its km to its wheelset and tyres: an indoor ride does not, as on a trainer they do
     * not roll on the road. Its chain still counts every ride.
     */
    public boolean countsForWheels(long rideStart) throws IOException {
        return !IndoorOutdoor.INDOOR.equals(indoorOutdoorOf(rideStart));
    }

    /** The wheelset the ride's km count for: the one it was ridden with, but none for an indoor ride. */
    public Wheel wheelCountedFor(long rideStart) throws IOException {
        return countsForWheels(rideStart) ? wheelOf(rideStart) : null;
    }

    /** The wheelset in use on the ride's bike when it started, whatever the athlete chose for it; null for none. */
    public Wheel automaticWheelOf(long rideStart) throws IOException {
        return automaticPartOf(WHEELS, rideStart);
    }

    /** What is chosen for the ride: a wheelset's id, {@link #NONE} or (the default) {@link #AUTOMATIC}. */
    public String rideWheelChoice(long rideStart) throws IOException {
        return rideChoice(WHEELS, rideStart);
    }

    /**
     * Chooses the wheelset of one ride: the id of one of the ride's bike, {@link #NONE} or {@link #AUTOMATIC}. The
     * tyres on a chosen wheelset are chosen with it, and are automatic again when it is changed to one without.
     */
    public void chooseRideWheel(long rideStart, String choice) throws IOException {
        String tyresBefore = tyresOnWheel(rideWheelChoice(rideStart));
        String tyres = tyresOnWheel(choice);
        State changed = withRideChoice(WHEELS, rideStart, choice);
        if (tyres != null) {
            changed = changed.withRideTyres(chosen(changed.rideTyres(), rideStart, tyres));
        } else if (rideTyreChoice(rideStart).equals(tyresBefore)) {
            changed = automaticAgain(changed, TYRES, rideStart);
        }
        save(changed);
    }

    /** The id of the tyres on the wheelset chosen for a ride; null when it has none or no wheelset is chosen. */
    private String tyresOnWheel(String wheelChoice) throws IOException {
        return wheels().stream().filter(wheel -> wheel.id().equals(wheelChoice)).findFirst().map(Wheel::tyre).orElse(null);
    }

    // ---- Tyres ----

    /** The sets of tyres of all bikes. */
    public List<Tyre> tyres() throws IOException {
        return TYRES.parts().apply(state());
    }

    /** The sets of tyres that belong to this bike. */
    public List<Tyre> tyresOf(Bike bike) throws IOException {
        return partsOf(TYRES, bike);
    }

    /**
     * Adds a set of tyres to a bike, like {@link #addWheel}. Tubeless tyres need the day the sealant was put in, see
     * {@link Tyre}.
     */
    public void addTyre(String bike, String name, double km, boolean tubeless, LocalDate sealantDate, long now)
            throws IOException {
        addPart(TYRES, bike, name, km, (id, clean) -> new Tyre(id, bike, clean, km, now, List.of(), List.of(),
                tubeless, sealantDate));
    }

    /**
     * Puts this set of tyres in use on its bike instead of the one that was, from {@code now} (epoch ms). Tyres on a
     * wheelset (see {@link #setWheelTyre}) bring it into use with them; others replace the ones on the wheelset in
     * use, when it has any saved.
     */
    public void useTyre(String id, long now) throws IOException {
        Tyre tyre = requirePart(TYRES, id);
        Wheel carrier = wheelWith(tyre);
        if (carrier != null) {
            useWheel(carrier.id(), now);
            return;
        }
        Wheel inUse = wheelInUse(state(), tyre.bike());
        State changed = inUse == null || inUse.tyre() == null ? state() : withTyreOnWheel(state(), inUse.id(), id);
        save(putInUse(changed, TYRES, tyre.bike(), id, now));
    }

    /** States the distance on this set of tyres at {@code now} (epoch ms): rides after that are added to it. */
    public void setTyreKm(String id, double km, long now) throws IOException {
        setPartKm(TYRES, id, km, now);
    }

    /** States whether these tyres are tubeless and, only when they are, the day the sealant was put in. */
    public void setTyreTubeless(String id, boolean tubeless, LocalDate sealantDate) throws IOException {
        changePart(TYRES, id, tyre -> tyre.withTubeless(tubeless, sealantDate));
    }

    /** Deletes a set of tyres, like {@link #deleteChain}; the wheelset it is on has no tyres then. */
    public void deleteTyre(String id) throws IOException {
        save(withoutTyre(id).state());
    }

    /** What the equipment would be without this set of tyres, as an unsaved copy. */
    public EquipmentStore withoutTyre(String id) throws IOException {
        return new EquipmentStore(file, withoutTyreOnWheels(withoutPart(TYRES, id).state(), id), true);
    }

    /** The tyres the ride starting at {@code rideStart} (epoch ms) was ridden with, or null for none. */
    public Tyre tyreOf(long rideStart) throws IOException {
        return partOf(TYRES, rideStart);
    }

    /** The tyres the ride's km count for: the ones it was ridden with, but none for an indoor ride. */
    public Tyre tyreCountedFor(long rideStart) throws IOException {
        return countsForWheels(rideStart) ? tyreOf(rideStart) : null;
    }

    /** The tyres in use on the ride's bike when it started, whatever the athlete chose for it; null for none. */
    public Tyre automaticTyreOf(long rideStart) throws IOException {
        return automaticPartOf(TYRES, rideStart);
    }

    /** What is chosen for the ride: the id of a set of tyres, {@link #NONE} or (the default) {@link #AUTOMATIC}. */
    public String rideTyreChoice(long rideStart) throws IOException {
        return rideChoice(TYRES, rideStart);
    }

    /** Chooses the tyres of one ride: the id of a set of the ride's bike, {@link #NONE} or {@link #AUTOMATIC}. */
    public void chooseRideTyre(long rideStart, String choice) throws IOException {
        chooseRidePart(TYRES, rideStart, choice);
    }

    // ---- Parts of any kind ----

    private <T extends BikePart<T>> List<T> partsOf(Kind<T> kind, Bike bike) throws IOException {
        return kind.parts().apply(state()).stream().filter(part -> part.bike().equals(bike.id())).toList();
    }

    /** Adds the part {@code make(id, clean name)} to a bike; the name must be new among that bike's parts of the kind. */
    private <T extends BikePart<T>> void addPart(Kind<T> kind, String bike, String name, double km,
                                                BiFunction<String, String, T> make) throws IOException {
        requireBike(bike);
        List<T> parts = kind.parts().apply(state());
        String clean = cleanName(kind.name(), name, parts.stream().filter(part -> part.bike().equals(bike)).map(BikePart::name));
        requireValidKm(km);
        List<T> changed = new ArrayList<>(parts);
        changed.add(make.apply(nextId(parts.stream().map(BikePart::id)), clean));
        save(kind.withParts().apply(state(), changed));
    }

    /** Puts a part in use on its bike instead of the one of its kind that was, from {@code now} (epoch ms). */
    private <T extends BikePart<T>> void usePart(Kind<T> kind, String id, long now) throws IOException {
        save(putInUse(state(), kind, requirePart(kind, id).bike(), id, now));
    }

    /** With this part in use on the bike, and no other of its kind; {@code id} null for none at all. */
    private static <T extends BikePart<T>> State putInUse(State state, Kind<T> kind, String bike, String id, long now) {
        return kind.withParts().apply(state, kind.parts().apply(state).stream()
                .map(part -> part.bike().equals(bike) ? part.withInUse(part.id().equals(id), now) : part).toList());
    }

    private <T extends BikePart<T>> void setPartKm(Kind<T> kind, String id, double km, long now) throws IOException {
        requireValidKm(km);
        List<Long> chosenBefore = ridesChosenFor(kind, requirePart(kind, id), now);
        changePart(kind, id, part -> part.withKm(km, now, chosenBefore));
    }

    /** The rides before {@code now} that count for this part and whose bike or part was chosen by hand. */
    private <T extends BikePart<T>> List<Long> ridesChosenFor(Kind<T> kind, T part, long now) throws IOException {
        TreeSet<Long> chosen = new TreeSet<>(state().rideBikes().keySet());
        chosen.addAll(kind.choices().apply(state()).keySet());
        List<Long> rides = new ArrayList<>();
        for (long rideStart : chosen.headSet(now)) {
            if (part.equals(partOf(kind, rideStart))) {
                rides.add(rideStart);
            }
        }
        return rides;
    }

    /**
     * Whether the km of a ride with this part are in the km the athlete stated for it, so they are not added again.
     * They are for a ride before that which the part was on anyway, or was chosen for already. A ride before it that
     * was only chosen for the part afterwards is not in them.
     */
    public boolean inStatedKm(BikePart<?> part, long rideStart) throws IOException {
        if (rideStart >= part.kmSince()) {
            return false;
        }
        Bike bike = automaticBikeOf(rideStart);
        boolean wasOnAnyway = bike != null && bike.id().equals(part.bike()) && part.wasInUse(rideStart);
        return wasOnAnyway || part.ridesInKm().contains(rideStart);
    }

    /** Saves a changed version of one part. */
    private <T extends BikePart<T>> void changePart(Kind<T> kind, String id, UnaryOperator<T> change) throws IOException {
        requirePart(kind, id);
        save(kind.withParts().apply(state(), kind.parts().apply(state()).stream()
                .map(part -> part.id().equals(id) ? change.apply(part) : part).toList()));
    }

    /** The equipment without this part, as an unsaved copy; the rides chosen to be ridden with it are automatic again. */
    private <T extends BikePart<T>> EquipmentStore withoutPart(Kind<T> kind, String id) throws IOException {
        requirePart(kind, id);
        State changed = kind.withParts().apply(state(),
                kind.parts().apply(state()).stream().filter(part -> !part.id().equals(id)).toList());
        changed = kind.withChoices().apply(changed, withoutChoices(kind.choices().apply(changed), List.of(id)));
        return new EquipmentStore(file, changed, true);
    }

    /** The part of this kind the ride was ridden with: the one chosen for it, otherwise the automatic one. */
    private <T extends BikePart<T>> T partOf(Kind<T> kind, long rideStart) throws IOException {
        String choice = rideChoice(kind, rideStart);
        if (choice.equals(AUTOMATIC)) {
            return automaticPartOf(kind, rideStart);
        }
        return kind.parts().apply(state()).stream().filter(part -> part.id().equals(choice)).findFirst().orElse(null);
    }

    /** The part of this kind in use on the ride's bike when it started; null for none. */
    private <T extends BikePart<T>> T automaticPartOf(Kind<T> kind, long rideStart) throws IOException {
        Bike bike = bikeOf(rideStart);
        if (bike == null) {
            return null;
        }
        return partsOf(kind, bike).stream().filter(part -> part.wasInUse(rideStart)).findFirst().orElse(null);
    }

    private <T extends BikePart<T>> String rideChoice(Kind<T> kind, long rideStart) throws IOException {
        return kind.choices().apply(state()).getOrDefault(rideStart, AUTOMATIC);
    }

    /** Chooses the part of this kind for one ride: one of the ride's bike, {@link #NONE} or {@link #AUTOMATIC}. */
    private <T extends BikePart<T>> void chooseRidePart(Kind<T> kind, long rideStart, String choice) throws IOException {
        save(withRideChoice(kind, rideStart, choice));
    }

    /** With this part chosen for the ride, as in {@link #chooseRidePart}; refused when it is not of the ride's bike. */
    private <T extends BikePart<T>> State withRideChoice(Kind<T> kind, long rideStart, String choice) throws IOException {
        if (!AUTOMATIC.equals(choice) && !NONE.equals(choice)) {
            Bike bike = bikeOf(rideStart);
            if (!requirePart(kind, choice).bike().equals(bike == null ? null : bike.id())) {
                throw new IllegalArgumentException("That " + kind.name() + " does not belong to the bike of this ride");
            }
        }
        return kind.withChoices().apply(state(), chosen(kind.choices().apply(state()), rideStart, choice));
    }

    private <T extends BikePart<T>> T requirePart(Kind<T> kind, String id) throws IOException {
        return kind.parts().apply(state()).stream().filter(part -> part.id().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No such " + kind.name()));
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
     * the ride's chain, wheelset and tyres are automatic again, as the ones chosen before belong to the other bike.
     */
    public void chooseRideBike(long rideStart, String choice) throws IOException {
        if (!AUTOMATIC.equals(choice)) {
            requireBike(choice);
        }
        Bike chosen = AUTOMATIC.equals(choice) ? automaticBikeOf(rideStart)
                : bikes().stream().filter(bike -> bike.id().equals(choice)).findFirst().orElse(null);
        State changed = state().withRideBikes(chosen(state().rideBikes(), rideStart, choice));
        if (!Objects.equals(chosen, bikeOf(rideStart))) {
            for (Kind<?> kind : KINDS) {
                changed = automaticAgain(changed, kind, rideStart);
            }
        }
        save(changed);
    }

    private static <T extends BikePart<T>> State automaticAgain(State state, Kind<T> kind, long rideStart) {
        return kind.withChoices().apply(state, chosen(kind.choices().apply(state), rideStart, AUTOMATIC));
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

    // ---- A deleted ride ----

    /**
     * Forgets everything chosen for the ride starting at {@code rideStart} (epoch ms): its bike, chain, wheelset,
     * tyres and indoor/outdoor, as when the ride is deleted. Nothing is saved when nothing was chosen for it.
     */
    public void forgetRide(long rideStart) throws IOException {
        State current = state();
        State changed = current.withRideBikes(chosen(current.rideBikes(), rideStart, AUTOMATIC))
                .withRideIndoorOutdoor(chosen(current.rideIndoorOutdoor(), rideStart, AUTOMATIC));
        for (Kind<?> kind : KINDS) {
            changed = automaticAgain(changed, kind, rideStart);
        }
        if (!changed.equals(current)) {
            save(changed);
        }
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

    // ---- The file ----

    private void save(State changed) throws IOException {
        if (preview) {
            throw new IllegalStateException("A preview of a change is never saved");
        }
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("bikes", changed.bikes().stream().map(Bike::toMap).toList());
        map.put("chains", changed.chains().stream().map(Chain::toMap).toList());
        map.put("wheels", changed.wheels().stream().map(Wheel::toMap).toList());
        map.put("tyres", changed.tyres().stream().map(Tyre::toMap).toList());
        map.put("rideBikes", changed.rideBikes());
        map.put("rideChains", changed.rideChains());
        map.put("rideWheels", changed.rideWheels());
        map.put("rideTyres", changed.rideTyres());
        map.put("indoorOutdoor", changed.indoorOutdoor().stream().map(IndoorOutdoor.Switch::toMap).toList());
        map.put("rideIndoorOutdoor", changed.rideIndoorOutdoor());
        JsonFile.write(file, map);
        state = changed;
    }

    /** Reads the file; one that cannot be read is an error, so it is never overwritten with an empty list. */
    private State read() throws IOException {
        if (!Files.isRegularFile(file)) {
            return new State(List.of(), List.of(), List.of(), List.of(), new TreeMap<>(), new TreeMap<>(),
                    new TreeMap<>(), new TreeMap<>(), List.of(), new TreeMap<>());
        }
        try {
            long savedAt = Files.getLastModifiedTime(file).toMillis();
            Map<String, Object> map = JsonFile.read(file);
            List<Chain> chains = ((List<?>) map.get("chains")).stream()
                    .map(chain -> Chain.fromMap((Map<?, ?>) chain, FIRST_BIKE_ID, savedAt)).toList();
            // The rest is not there in older files.
            List<Wheel> wheels = map.get("wheels") instanceof List<?> saved
                    ? saved.stream().map(wheel -> Wheel.fromMap((Map<?, ?>) wheel)).toList()
                    : List.of();
            List<Tyre> tyres = map.get("tyres") instanceof List<?> saved
                    ? saved.stream().map(tyre -> Tyre.fromMap((Map<?, ?>) tyre)).toList()
                    : List.of();
            List<IndoorOutdoor.Switch> indoorOutdoor = map.get("indoorOutdoor") instanceof List<?> switches
                    ? switches.stream().map(change -> IndoorOutdoor.Switch.fromMap((Map<?, ?>) change)).toList()
                    : List.of();
            return new State(bikes(map.get("bikes"), chains), chains, wheels, tyres,
                    perRide(map.get("rideBikes")), perRide(map.get("rideChains")), perRide(map.get("rideWheels")),
                    perRide(map.get("rideTyres")), indoorOutdoor,
                    perRide(map.get("rideIndoorOutdoor")));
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
