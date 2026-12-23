package Server;

import Athlete.Athlete;
import Athlete.Athletes;
import Sync.SyncService;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Path;

/**
 * Serves the BetterThanBasic web frontend and a small JSON API over the athletes' training files.
 * Uses only the JDK's built-in HTTP server, so no extra dependencies are needed.
 * The handlers only read requests and send answers; the work is done in Application, Athlete, CP, Ftp, Fit and Sync.
 *
 * Usage: WebServer [port]
 */
public final class WebServer {
    private final Athletes athletes;
    private final Path frontend;
    private final SyncService sync;

    public WebServer(Athletes athletes, Path frontend) {
        this(athletes, frontend, new SyncService(athletes));
    }

    public WebServer(Athletes athletes, Path frontend, SyncService sync) {
        this.athletes = athletes;
        this.frontend = frontend.toAbsolutePath().normalize();
        this.sync = sync;
    }

    public static void main(String[] args) throws IOException {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
        Athletes athletes = new Athletes();
        Path frontend = Path.of(env("BTB_FRONTEND_DIR", "frontend"));
        new WebServer(athletes, frontend).start(env("BTB_BIND_ADDRESS", "127.0.0.1"), port);
    }

    /** The environment variable's value, or the fallback when it is not set. The Docker image sets these. */
    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }

    /**
     * The JDK server runs one request at a time (no executor is set), so the athlete caches and the
     * SQLite files are never used by two requests at once.
     *
     * @return the running server, to stop it or ask for its port
     */
    public HttpServer start(String bindAddress, int port) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(bindAddress, port), 0);
        server.createContext("/api/athletes", Http.safe(new AthletesHandler(athletes)));
        server.createContext("/api/activities", Http.safe(new ActivitiesHandler(athletes)));
        server.createContext("/api/calendar", Http.safe(new CalendarHandler(athletes)));
        server.createContext("/api/dashboard", Http.safe(new DashboardHandler(athletes)));
        server.createContext("/api/training-load", Http.safe(new TrainingLoadHandler(athletes)));
        server.createContext("/api/training-load/daily", Http.safe(new DailyLoadHandler(athletes)));
        server.createContext("/api/equipment", Http.safe(new EquipmentHandler(athletes)));
        server.createContext("/api/reload", Http.safe(new ReloadHandler(athletes)));
        server.createContext("/api/upload", Http.safe(new UploadHandler(athletes)));
        server.createContext("/api/session", Http.safe(new SessionHandler(athletes)));
        server.createContext("/api/sync", Http.safe(new SyncHandler(athletes, sync)));
        server.createContext("/", Http.safe(new StaticFilesHandler(frontend)));
        server.start();
        printStartup(port);
        return server;
    }

    private void printStartup(int port) {
        System.out.println("BetterThanBasic running at http://localhost:" + port);
        for (Athlete athlete : athletes.all()) {
            System.out.println("  " + athlete.name() + ": rides in " + athlete.ridesFolder());
        }
    }
}
