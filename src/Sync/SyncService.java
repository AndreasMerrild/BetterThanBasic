package Sync;

import Athlete.Athlete;
import Athlete.Athletes;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Fetches rides from the athletes' accounts at other services and saves them like uploads. Each service is a
 * {@link SyncProvider}; what is the same for all of them is done here: the developer app the program logs in with,
 * connecting an athlete's account, and going through its rides (see {@link SyncRun}).
 *
 * The apps are kept in {@code sync-apps.json} in the data folder, and an athlete's accounts in their
 * {@code sync.json}. Logins and syncs in progress are only kept in memory; like the athletes, this is used by one
 * request at a time.
 */
public final class SyncService {
    /** Every service that rides can be fetched from. A new one is added here, and nowhere else. */
    public static final List<SyncProvider> PROVIDERS = List.of(new WahooProvider());

    /** How long the athlete may take to log in at the service. */
    private static final Duration LOGIN_TIMEOUT = Duration.ofMinutes(15);

    /** A login the athlete was sent to the service for. */
    private record Login(String athleteId, SyncProvider provider, SyncApp app, String verifier, long startedAt) {
        boolean isTooOld() {
            return System.currentTimeMillis() - startedAt > LOGIN_TIMEOUT.toMillis();
        }
    }

    /** An athlete's account at one service. */
    private record Key(String athleteId, String providerId) {
        Key(Athlete athlete, SyncProvider provider) {
            this(athlete.id(), provider.id());
        }
    }

    private final Athletes athletes;
    private final List<SyncProvider> providers;
    private final SyncStore apps;
    /** The logins in progress, by their state (see {@link OAuth#loginAddress}). */
    private final Map<String, Login> logins = new HashMap<>();
    private final Map<Key, SyncRun> runs = new HashMap<>();
    /** Why the last login or disconnecting did not go well, until something else is done with the account. */
    private final Map<Key, String> problems = new HashMap<>();

    public SyncService(Athletes athletes) {
        this(athletes, PROVIDERS);
    }

    public SyncService(Athletes athletes, List<SyncProvider> providers) {
        this.athletes = athletes;
        this.providers = List.copyOf(providers);
        this.apps = new SyncStore(athletes.dataFolder().resolve("sync-apps.json"));
    }

    /**
     * Every service with the state of the athlete's account: {@code [{id, name, developerSite, setupSteps,
     * redirectAddress, app: {clientId, hasSecret, redirectAddress} or null, connected, account, lastSync, problem}]}.
     *
     * @param callback where this program takes the answer to a login, without http:// or https://; what the service
     *                 accepts is put before it to get the {@code redirectAddress} to fill in there
     */
    public List<Map<String, Object>> services(Athlete athlete, String callback) throws IOException {
        List<Map<String, Object>> services = new ArrayList<>();
        for (SyncProvider provider : providers) {
            SyncApp app = app(provider);
            SyncAccount account = account(athlete, provider);
            Map<String, Object> service = new LinkedHashMap<>();
            service.put("id", provider.id());
            service.put("name", provider.name());
            service.put("developerSite", provider.developerSite());
            service.put("setupSteps", provider.setupSteps());
            service.put("redirectAddress", (provider.needsHttps() ? "https://" : "http://") + callback);
            service.put("app", app == null ? null : app.toPublicMap());
            service.put("connected", account.isConnected());
            service.put("account", account.name());
            service.put("lastSync", account.lastSync());
            service.put("problem", problems.get(new Key(athlete, provider)));
            services.add(service);
        }
        return services;
    }

    /** Saves the developer app to log in with; without a secret, the same app keeps the one it had. */
    public void saveApp(String serviceId, SyncApp app) throws IOException {
        SyncProvider provider = provider(serviceId);
        apps.save(provider, app.keepingSecretOf(app(provider)).toMap());
    }

    /** Starts connecting the athlete's account and returns the service's page to log in on. */
    public String startLogin(Athlete athlete, String serviceId) throws IOException {
        SyncProvider provider = provider(serviceId);
        SyncApp app = requireApp(provider);
        logins.values().removeIf(Login::isTooOld);
        problems.remove(new Key(athlete, provider));
        String state = OAuth.randomText();
        String verifier = OAuth.randomText();
        logins.put(state, new Login(athlete.id(), provider, app, verifier, System.currentTimeMillis()));
        return provider.oauth().loginAddress(app, state, verifier);
    }

    /**
     * Connects the account with what the service gave after the login. When that does not work, the reason is
     * shown with the service (see {@link #services}).
     *
     * @param state   which login it is
     * @param code    the code to get the tokens with, or null when the service gave none
     * @param refusal why there is no code, or null
     * @return the id of the athlete the login was for
     * @throws IllegalArgumentException when there is no such login (any more)
     */
    public String finishLogin(String state, String code, String refusal) throws IOException {
        Login login = logins.remove(state);
        Athlete athlete = login == null || login.isTooOld() ? null : athletes.get(login.athleteId());
        if (athlete == null) {
            throw new IllegalArgumentException("This login is not known here or took too long. "
                    + "Go back to the sync page and connect again.");
        }
        SyncProvider provider = login.provider();
        Key key = new Key(athlete, provider);
        try {
            if (code == null || code.isBlank()) {
                throw new SyncException(SyncException.Kind.REFUSED,
                        provider.name() + " gave no access" + (refusal == null ? "" : " (" + refusal + ")"));
            }
            SyncTokens tokens = provider.oauth().login(login.app(), code, login.verifier());
            runs.remove(key);
            save(athlete, provider, account(athlete, provider).connected(tokens, accountName(provider, tokens)));
            problems.remove(key);
        } catch (SyncException exception) {
            problems.put(key, "Could not connect: " + exception.getMessage());
        }
        return athlete.id();
    }

    /** The name on the account; null when the service does not tell, as the rides can be fetched all the same. */
    private static String accountName(SyncProvider provider, SyncTokens tokens) {
        try {
            return provider.accountName(tokens);
        } catch (SyncException exception) {
            return null;
        }
    }

    /** Forgets the athlete's account, here and at the service. The rides that were fetched stay. */
    public void disconnect(Athlete athlete, String serviceId) throws IOException {
        SyncProvider provider = provider(serviceId);
        SyncApp app = app(provider);
        SyncAccount account = account(athlete, provider);
        Key key = new Key(athlete, provider);
        runs.remove(key);
        problems.remove(key);
        if (account.isConnected() && app != null) {
            try {
                provider.disconnect(provider.oauth().valid(app, account.tokens()));
            } catch (SyncException exception) {
                if (exception.kind() != SyncException.Kind.LOGIN) { // else it had no access any more anyway
                    problems.put(key, "Disconnected here, but " + provider.name() + " could not be told ("
                            + exception.getMessage() + "). You can also take away the access in your account there.");
                }
            }
        }
        accounts(athlete).save(provider, null);
    }

    /** Starts fetching the athlete's new rides; {@link #step} does the work. Answers like {@link #step}. */
    public Map<String, Object> start(Athlete athlete, String serviceId) throws IOException {
        SyncProvider provider = provider(serviceId);
        requireSavedRides(athlete);
        SyncApp app = requireApp(provider);
        if (!account(athlete, provider).isConnected()) {
            throw new IllegalArgumentException("Connect to " + provider.name() + " first");
        }
        Key key = new Key(athlete, provider);
        problems.remove(key);
        SyncRun run = new SyncRun(athlete, provider, app, accounts(athlete));
        runs.put(key, run);
        return run.toMap();
    }

    /**
     * Does the next bit of the sync and tells how far it is: {@code {running, waitSeconds, added, exists, failed,
     * problems, reached}}. Ask again while it is running, after {@code waitSeconds} when that is not 0.
     */
    public Map<String, Object> step(Athlete athlete, String serviceId) throws IOException, SyncException {
        SyncProvider provider = provider(serviceId);
        requireSavedRides(athlete);
        Key key = new Key(athlete, provider);
        SyncRun run = runs.get(key);
        if (run == null) {
            throw new IllegalArgumentException("This sync has stopped. Start it again: it goes on where it was.");
        }
        try {
            run.step();
        } catch (SyncException exception) {
            runs.remove(key);
            if (exception.kind() == SyncException.Kind.LOGIN) {
                save(athlete, provider, account(athlete, provider).withTokens(null));
                throw new SyncException(SyncException.Kind.LOGIN, provider.name()
                        + " no longer accepts the login. Connect again to go on. (" + exception.getMessage() + ")");
            }
            throw exception;
        }
        if (run.isFinished()) {
            runs.remove(key);
        }
        return run.toMap();
    }

    private SyncProvider provider(String serviceId) {
        return providers.stream().filter(provider -> provider.id().equals(serviceId)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No such service"));
    }

    private static void requireSavedRides(Athlete athlete) {
        if (athlete.session() != null) {
            throw new IllegalArgumentException(Athlete.NOT_IN_A_SESSION);
        }
    }

    private SyncApp requireApp(SyncProvider provider) throws IOException {
        SyncApp app = app(provider);
        if (app == null) {
            throw new IllegalArgumentException("Set up " + provider.name() + " first");
        }
        return app;
    }

    private SyncApp app(SyncProvider provider) throws IOException {
        return apps.read(provider, SyncApp::fromMap, null);
    }

    private static SyncStore accounts(Athlete athlete) {
        return new SyncStore(athlete.cacheFile().resolveSibling("sync.json"));
    }

    private static SyncAccount account(Athlete athlete, SyncProvider provider) throws IOException {
        return accounts(athlete).read(provider, SyncAccount::fromMap, SyncAccount.NONE);
    }

    private static void save(Athlete athlete, SyncProvider provider, SyncAccount account) throws IOException {
        accounts(athlete).save(provider, account.toMap());
    }
}
