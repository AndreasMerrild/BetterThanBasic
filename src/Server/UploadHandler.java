package Server;

import Athlete.Athlete;
import Athlete.Athletes;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * {@code POST /api/upload?athlete=<id>&name=<file name>} with the raw FIT or GoldenCheetah JSON file as
 * the body: saved in that athlete's training folder (see {@link Athlete#importUpload}). Answers
 * {@code {"name", "status": "added"|"exists"|"failed", "error"}}.
 */
final class UploadHandler implements HttpHandler {
    /** Largest file accepted by an upload (a long ride is a few MB). */
    private static final int MAX_UPLOAD_BYTES = 50 * 1024 * 1024;

    private final Athletes athletes;

    UploadHandler(Athletes athletes) {
        this.athletes = athletes;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!Http.allowedToWrite(exchange)) {
            return;
        }
        // Read the whole body before answering: replying while part of it is unread can break the next
        // request on the same keep-alive connection, which matters when a batch of files is uploaded.
        byte[] body = exchange.getRequestBody().readNBytes(MAX_UPLOAD_BYTES + 1);
        Athlete athlete = Http.athlete(exchange, athletes);
        if (athlete == null) {
            return;
        }
        String name = Athlete.uploadFileName(Http.query(exchange, "name"));
        if (name == null) {
            Http.sendJson(exchange, 400, result(null, "failed", "Only .fit and .json files can be uploaded"));
        } else if (body.length > MAX_UPLOAD_BYTES) {
            Http.sendJson(exchange, 413, result(name, "failed", "File is larger than 50 MB"));
        } else {
            Athlete.UploadResult upload = athlete.importUpload(name, body);
            Http.sendJson(exchange, upload.isFailed() ? 400 : 200, result(name, upload.status(), upload.error()));
        }
    }

    /** {@code {"name", "status", "error"}}, leaving out what is null. */
    private static Map<String, Object> result(String name, String status, String error) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (name != null) {
            result.put("name", name);
        }
        result.put("status", status);
        if (error != null) {
            result.put("error", error);
        }
        return result;
    }
}
