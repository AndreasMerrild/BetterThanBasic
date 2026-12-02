package Server;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;

/** Serves the frontend's files (HTML, CSS, JavaScript, images); {@code /} is {@code index.html}. */
final class StaticFilesHandler implements HttpHandler {
    private static final Map<String, String> CONTENT_TYPES = Map.of(
            "html", "text/html; charset=utf-8",
            "css", "text/css; charset=utf-8",
            "js", "text/javascript; charset=utf-8",
            "svg", "image/svg+xml",
            "png", "image/png",
            "ico", "image/x-icon");

    private final Path frontend;

    /** @param frontend the frontend folder, absolute and normalized */
    StaticFilesHandler(Path frontend) {
        this.frontend = frontend;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        Path file = requestedFile(exchange.getRequestURI().getPath());
        if (file == null) {
            Http.sendText(exchange, 404, "Not found");
            return;
        }
        Http.send(exchange, 200, contentType(file), Files.readAllBytes(file));
    }

    /** The file inside the frontend folder for this path, or null when there is none (or it lies outside). */
    private Path requestedFile(String path) {
        String requested = path.equals("/") ? "/index.html" : path;
        Path file = frontend.resolve(requested.substring(1)).normalize();
        return file.startsWith(frontend) && Files.isRegularFile(file) ? file : null;
    }

    private static String contentType(Path file) {
        String name = file.getFileName().toString();
        String extension = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        return CONTENT_TYPES.getOrDefault(extension, "application/octet-stream");
    }
}
