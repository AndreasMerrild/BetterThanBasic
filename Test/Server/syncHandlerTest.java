package Server;

import Athlete.Athletes;
import Fit.JsonReader;
import Sync.FakeWahoo;
import Sync.SyncService;
import Sync.WahooProvider;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The sync requests of the web app, from setting up Wahoo to a saved ride. */
public class syncHandlerTest {
    @TempDir
    Path data;
    private FakeWahoo wahoo;
    private HttpServer server;
    private String address;
    /** Follows no redirects, to see where the browser is sent. */
    private final HttpClient browser = HttpClient.newHttpClient();

    @BeforeEach
    void start() throws IOException {
        wahoo = new FakeWahoo();
        Athletes athletes = new Athletes(data);
        SyncService sync = new SyncService(athletes, List.of(new WahooProvider(wahoo.address())));
        server = new WebServer(athletes, Path.of("frontend"), sync).start("127.0.0.1", 0);
        address = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stop() {
        server.stop(0);
        wahoo.close();
    }

    private HttpResponse<String> get(String url) throws Exception {
        return browser.send(HttpRequest.newBuilder(URI.create(url)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String path, String body) throws Exception {
        return browser.send(HttpRequest.newBuilder(URI.create(address + path)).header(Http.WRITE_HEADER, "1")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private static Map<?, ?> json(HttpResponse<String> response) {
        assertEquals(200, response.statusCode(), response.body());
        return (Map<?, ?>) JsonReader.parse(response.body());
    }

    private static Map<?, ?> service(Map<?, ?> answer) {
        return (Map<?, ?>) ((List<?>) answer.get("services")).get(0);
    }

    /** Returns where the service sends the browser after the login. */
    private String setUpAndLogIn(String redirect) throws Exception {
        HttpResponse<String> saved = post("/api/sync/app?service=wahoo", "{\"clientId\":\"" + FakeWahoo.CLIENT_ID
                + "\",\"clientSecret\":\"top-secret\",\"redirectAddress\":\"" + redirect + "\"}");
        assertEquals(FakeWahoo.CLIENT_ID, ((Map<?, ?>) service(json(saved)).get("app")).get("clientId"));
        assertFalse(saved.body().contains("top-secret"));
        String page = (String) json(post("/api/sync/connect?service=wahoo", "")).get("address");
        return get(page).headers().firstValue("Location").orElseThrow();
    }

    @Test
    void connectsAndFetchesARide() throws Exception {
        wahoo.addRide(1, Instant.parse("2026-01-10T09:00:00Z"), 20);
        HttpResponse<String> back = get(setUpAndLogIn(address + "/api/sync/callback"));
        assertEquals(302, back.statusCode());
        assertEquals("/Sync/sync.html?athlete=default", back.headers().firstValue("Location").orElseThrow());
        Map<?, ?> service = service(json(get(address + "/api/sync")));
        assertEquals(true, service.get("connected"));

        Map<?, ?> progress = json(post("/api/sync/start?service=wahoo", ""));
        while (Boolean.TRUE.equals(progress.get("running"))) {
            progress = json(post("/api/sync/step?service=wahoo", ""));
        }
        assertEquals(1.0, progress.get("added"));
        assertTrue(get(address + "/api/activities").body().contains("\"durationSeconds\":1200"));

        assertEquals(false, service(json(post("/api/sync/disconnect?service=wahoo", ""))).get("connected"));
    }

    @Test
    void takesTheAddressWhenTheBrowserCouldNotOpenIt() throws Exception {
        String redirect = (String) service(json(get(address + "/api/sync"))).get("redirectAddress");
        assertEquals(address.replace("http://", "https://") + "/api/sync/callback", redirect); // Wahoo needs https
        String pasted = setUpAndLogIn(redirect);
        assertTrue(pasted.startsWith(redirect + "?"), pasted);
        assertEquals(true, service(json(post("/api/sync/finish", "{\"address\":\" " + pasted + " \"}"))).get("connected"));
        assertEquals(400, post("/api/sync/finish", "{\"address\":\"https://example.com/\"}").statusCode());
        assertEquals(400, post("/api/sync/finish", "no json").statusCode());
    }

    @Test
    void refusesRequestsFromElsewhere() throws Exception {
        assertEquals(400, get(address + "/api/sync/callback?state=made-up&code=x").statusCode());
        assertEquals(405, get(address + "/api/sync/disconnect?service=wahoo").statusCode());
        HttpResponse<String> withoutHeader = browser.send(HttpRequest.newBuilder(
                        URI.create(address + "/api/sync/disconnect?service=wahoo"))
                .POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(403, withoutHeader.statusCode());
        assertEquals(400, post("/api/sync/connect?service=wahoo", "").statusCode()); // not set up yet
        assertEquals(400, post("/api/sync/connect?service=unknown", "").statusCode());
    }
}
