package Sync;

import Fit.JsonWriter;
import com.garmin.fit.BufferEncoder;
import com.garmin.fit.DateTime;
import com.garmin.fit.FileIdMesg;
import com.garmin.fit.Fit;
import com.garmin.fit.RecordMesg;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Wahoo's Cloud API as documented at https://cloud-api.wahooligan.com, as far as this program uses it: logging in
 * with PKCE, tokens that are replaced, the list of workouts, their files and the limit on requests.
 */
public final class FakeWahoo implements AutoCloseable {
    public static final String CLIENT_ID = "test-client";
    private static final int PER_PAGE = 30;

    private final HttpServer server;
    private final List<Map<String, Object>> workouts = new ArrayList<>();
    private final Map<String, byte[]> files = new HashMap<>();
    private final Map<String, String> challengeByCode = new HashMap<>();
    private int tokenNumber;
    private String access;
    private String refresh;

    /** Every request, e.g. "GET /v1/workouts?page=1". */
    public final List<String> requests = new ArrayList<>();
    /** Whether the list of workouts already tells where the files are. */
    public boolean linksInList = true;
    /** How many more requests are allowed before Wahoo answers 429. */
    public int requestsLeft = Integer.MAX_VALUE;
    public int expiresInSeconds = 7200;
    public boolean loggedOut;

    public FakeWahoo() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try (exchange) {
                answer(exchange);
            } catch (RuntimeException | java.security.NoSuchAlgorithmException exception) {
                exception.printStackTrace();
            }
        });
        server.start();
    }

    public String address() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @Override
    public void close() {
        server.stop(0);
    }

    // ---- What is on the account ----

    /** Adds a finished bike ride with a FIT file and returns that file. */
    public byte[] addRide(int id, Instant start, int minutes) throws IOException {
        byte[] file = fitFile(start, minutes);
        addWorkout(id, start, minutes, 0, file);
        return file;
    }

    /** Adds a workout; without a file it has no summary, like one that is only planned. */
    public void addWorkout(int id, Instant start, int minutes, int type, byte[] file) {
        Map<String, Object> workout = new LinkedHashMap<>();
        workout.put("id", id);
        workout.put("starts", start.toString());
        workout.put("minutes", minutes);
        workout.put("name", "Workout " + id);
        workout.put("workout_type_id", type);
        if (file != null) {
            files.put("/files/" + id + "/ELEMNT ROAM.fit", file);
            // A space in the address, as the files are named after the device.
            workout.put("workout_summary", Map.of("duration_total_accum", minutes * 60 + ".00",
                    "file", Map.of("url", address() + "/files/" + id + "/ELEMNT ROAM.fit")));
        } else {
            workout.put("workout_summary", null);
        }
        workouts.add(workout);
        workouts.sort(Comparator.comparing((Map<String, Object> one) -> (String) one.get("starts")).reversed());
    }

    /** Takes the file of a workout away, although the workout still says where it is. */
    public void loseFile(int id) {
        files.remove("/files/" + id + "/ELEMNT ROAM.fit");
    }

    public void restoreFile(int id, byte[] file) {
        files.put("/files/" + id + "/ELEMNT ROAM.fit", file);
    }

    /** A FIT file of a ride with a record every 10 seconds. */
    public static byte[] fitFile(Instant start, int minutes) {
        BufferEncoder encoder = new BufferEncoder(Fit.ProtocolVersion.V2_0);
        FileIdMesg id = new FileIdMesg();
        id.setType(com.garmin.fit.File.ACTIVITY);
        id.setTimeCreated(new DateTime(Date.from(start)));
        encoder.write(id);
        for (int second = 0; second <= minutes * 60; second += 10) {
            RecordMesg record = new RecordMesg();
            record.setTimestamp(new DateTime(Date.from(start.plusSeconds(second))));
            record.setPower(200);
            record.setHeartRate((short) 140);
            record.setCadence((short) 90);
            record.setSpeed(8f);
            record.setDistance(second * 8f);
            encoder.write(record);
        }
        return encoder.close();
    }

    // ---- What was asked ----

    /** How many requests started like this, e.g. "GET /v1/". */
    public long count(String start) {
        return requests.stream().filter(request -> request.startsWith(start)).count();
    }

    /** Makes the tokens given so far useless, as when the athlete takes the access away at Wahoo. */
    public void revoke() {
        access = null;
        refresh = null;
    }

    // ---- The answers ----

    private void answer(HttpExchange exchange) throws IOException, java.security.NoSuchAlgorithmException {
        String path = exchange.getRequestURI().getPath();
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI());
        if (path.equals("/oauth/authorize")) {
            authorize(exchange, fields(exchange.getRequestURI().getRawQuery()));
        } else if (path.equals("/oauth/token")) {
            token(exchange, fields(body));
        } else if (path.startsWith("/files/")) {
            byte[] file = files.get(path);
            if (exchange.getRequestHeaders().containsKey("Authorization")) {
                send(exchange, 400, Map.of("error", "The token must not be sent to the file server"));
            } else if (file == null) {
                send(exchange, 404, Map.of());
            } else {
                exchange.sendResponseHeaders(200, file.length);
                exchange.getResponseBody().write(file);
            }
        } else {
            api(exchange, path);
        }
    }

    /** The athlete says yes at once. */
    private void authorize(HttpExchange exchange, Map<String, String> fields) throws IOException {
        String code = "code-" + (challengeByCode.size() + 1);
        challengeByCode.put(code, fields.get("code_challenge"));
        exchange.getResponseHeaders().set("Location", fields.get("redirect_uri") + "?code=" + code + "&state="
                + URLEncoder.encode(fields.get("state"), StandardCharsets.UTF_8));
        exchange.sendResponseHeaders(302, -1);
    }

    private void token(HttpExchange exchange, Map<String, String> fields)
            throws IOException, java.security.NoSuchAlgorithmException {
        boolean login = "authorization_code".equals(fields.get("grant_type"));
        String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256")
                .digest(fields.getOrDefault("code_verifier", "").getBytes(StandardCharsets.US_ASCII)));
        boolean ok = login ? challenge.equals(challengeByCode.remove(fields.get("code")))
                : refresh != null && refresh.equals(fields.get("refresh_token"));
        if (!CLIENT_ID.equals(fields.get("client_id"))) {
            send(exchange, 401, Map.of("error", "invalid_client", "error_description", "Client authentication failed"));
        } else if (!ok) {
            send(exchange, 400, Map.of("error", "invalid_grant", "error_description", "The grant is invalid"));
        } else {
            tokenNumber++;
            access = "access-" + tokenNumber;
            refresh = "refresh-" + tokenNumber;
            send(exchange, 200, Map.of("access_token", access, "refresh_token", refresh,
                    "expires_in", expiresInSeconds, "token_type", "Bearer"));
        }
    }

    private void api(HttpExchange exchange, String path) throws IOException {
        if (access == null || !("Bearer " + access).equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
            send(exchange, 401, Map.of("error", "The access token is invalid"));
            return;
        }
        if (requestsLeft-- <= 0) {
            exchange.getResponseHeaders().set("X-RateLimit-Reset", "120");
            send(exchange, 429, Map.of());
            return;
        }
        if (path.equals("/v1/user")) {
            send(exchange, 200, Map.of("id", 1, "first", "Test", "last", "Rider"));
        } else if (path.equals("/v1/permissions") && exchange.getRequestMethod().equals("DELETE")) {
            loggedOut = true;
            revoke();
            send(exchange, 200, Map.of("success", "Application has been revoked"));
        } else if (path.equals("/v1/workouts")) {
            int page = Integer.parseInt(fields(exchange.getRequestURI().getRawQuery()).get("page"));
            List<Map<String, Object>> shown = workouts.stream().skip((page - 1L) * PER_PAGE).limit(PER_PAGE)
                    .map(workout -> {
                        Map<String, Object> copy = new LinkedHashMap<>(workout);
                        if (!linksInList) {
                            copy.put("workout_summary", null);
                        }
                        return copy;
                    }).toList();
            send(exchange, 200, Map.of("workouts", shown, "total", workouts.size(), "page", page,
                    "per_page", PER_PAGE, "order", "descending", "sort", "starts"));
        } else {
            String id = path.substring("/v1/workouts/".length());
            send(exchange, 200, workouts.stream().filter(one -> id.equals(String.valueOf(one.get("id"))))
                    .findFirst().orElseThrow());
        }
    }

    private static void send(HttpExchange exchange, int status, Object answer) throws IOException {
        byte[] body = JsonWriter.write(answer).getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
    }

    static Map<String, String> fields(String encoded) {
        Map<String, String> fields = new HashMap<>();
        for (String field : encoded.split("&")) {
            String[] parts = field.split("=", 2);
            fields.put(parts[0], URLDecoder.decode(parts[1], StandardCharsets.UTF_8));
        }
        return fields;
    }
}
