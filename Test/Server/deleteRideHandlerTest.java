package Server;

import Athlete.Athlete;
import Athlete.Athletes;
import Fit.JsonReader;
import Sync.FakeWahoo;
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
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Deleting a ride from the ride page: {@code GET …/deletion} tells what it does, {@code POST …/delete} does it. */
public class deleteRideHandlerTest {
    private static final Instant START = Instant.parse("2026-03-10T09:00:00Z");
    private static final String RIDE = "/api/activities/" + START.toEpochMilli();

    @TempDir
    Path data;
    private Athlete athlete;
    private HttpServer server;
    private String address;
    private final HttpClient browser = HttpClient.newHttpClient();

    @BeforeEach
    void start() throws IOException {
        Athletes athletes = new Athletes(data);
        athlete = athletes.get(Athletes.DEFAULT_ID);
        assertEquals("added", athlete.importUpload("2026-03-10-ride.fit", FakeWahoo.fitFile(START, 60)).status());
        server = new WebServer(athletes, Path.of("frontend")).start("127.0.0.1", 0);
        address = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private HttpResponse<String> get(String path) throws Exception {
        return browser.send(HttpRequest.newBuilder(URI.create(address + path + "?athlete=default")).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String path, boolean writeHeader) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(address + path + "?athlete=default"))
                .POST(HttpRequest.BodyPublishers.noBody());
        if (writeHeader) {
            request.header(Http.WRITE_HEADER, "1");
        }
        return browser.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static Map<?, ?> json(HttpResponse<String> response) {
        assertEquals(200, response.statusCode(), response.body());
        return (Map<?, ?>) JsonReader.parse(response.body());
    }

    @Test
    void tellsWhatDeletingDoesWithoutDeleting() throws Exception {
        Map<?, ?> deletion = json(get(RIDE + "/deletion"));
        assertEquals(false, deletion.get("inSession"));
        assertEquals(List.of("2026/2026-03-10-ride.fit"), deletion.get("files"));
        assertEquals(false, deletion.get("notes"));
        assertEquals(1L, countFiles());
    }

    @Test
    void deletesTheRide() throws Exception {
        assertEquals(Map.of("deleted", true), json(post(RIDE + "/delete", true)));
        assertEquals(List.of(), JsonReader.parse(get("/api/activities").body()));
        assertEquals(404, get(RIDE).statusCode());
        assertEquals(404, post(RIDE + "/delete", true).statusCode());
        assertEquals(0L, countFiles());
    }

    @Test
    void onlyDeletesWithAPostCarryingTheWriteHeader() throws Exception {
        assertEquals(403, post(RIDE + "/delete", false).statusCode());
        assertEquals(405, get(RIDE + "/delete").statusCode());
        assertEquals(200, get(RIDE).statusCode());
        assertEquals(1L, countFiles());
    }

    @Test
    void answersNotFoundForARideThatIsNotThere() throws Exception {
        String other = "/api/activities/" + START.plusSeconds(86_400).toEpochMilli();
        assertEquals(404, get(other + "/deletion").statusCode());
        assertEquals(404, post(other + "/delete", true).statusCode());
        assertEquals(1L, countFiles());
    }

    private long countFiles() throws IOException {
        try (Stream<Path> files = Files.walk(athlete.ridesFolder())) {
            return files.filter(Files::isRegularFile).count();
        }
    }
}
