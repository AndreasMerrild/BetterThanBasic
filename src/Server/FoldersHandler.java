package Server;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * {@code GET /api/folders?path=} lists the sub-folders of a folder on the computer running the
 * server, so the Athlete settings can offer a folder picker for the training folder. Without
 * {@code path} it lists the drives (or {@code /}) and the home folder. Only folder names are sent,
 * never files or their contents. Answers {@code {"path", "parent", "folders": [{"name", "path"}],
 * "trainingFiles": N}} where {@code trainingFiles} counts the .fit/.json files directly in the folder.
 */
final class FoldersHandler implements HttpHandler {
    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!Http.isGet(exchange)) {
            Http.sendText(exchange, 405, "GET only");
            return;
        }
        String text = Http.query(exchange, "path");
        if (text == null || text.isBlank()) {
            Http.sendJson(exchange, 200, roots());
            return;
        }
        Path folder;
        try {
            folder = Path.of(text.trim()).toAbsolutePath().normalize();
        } catch (InvalidPathException exception) {
            Http.sendError(exchange, 400, "Not a valid folder: " + text);
            return;
        }
        if (!Files.isDirectory(folder)) {
            Http.sendError(exchange, 404, "Folder not found: " + folder);
            return;
        }
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("path", folder.toString());
        answer.put("parent", folder.getParent() == null ? null : folder.getParent().toString());
        List<Map<String, Object>> folders = new ArrayList<>();
        int trainingFiles = 0;
        try (Stream<Path> children = Files.list(folder)) {
            for (Path child : children.sorted().toList()) {
                String name = child.getFileName().toString();
                if (name.startsWith(".") || name.startsWith("$")) {
                    continue; // hidden and system folders
                }
                if (Files.isDirectory(child)) {
                    folders.add(entry(name, child));
                } else if (Fit.TrainingFiles.isTrainingFile(child)) {
                    trainingFiles++;
                }
            }
        } catch (IOException | RuntimeException exception) {
            Http.sendError(exchange, 403, "Cannot open " + folder);
            return;
        }
        answer.put("folders", folders);
        answer.put("trainingFiles", trainingFiles);
        Http.sendJson(exchange, 200, answer);
    }

    /** The drives (Windows) or {@code /}, and the home folder, as the starting points. */
    private static Map<String, Object> roots() {
        List<Map<String, Object>> folders = new ArrayList<>();
        String home = System.getProperty("user.home");
        if (home != null && Files.isDirectory(Path.of(home))) {
            folders.add(entry("Home (" + home + ")", Path.of(home)));
        }
        for (File root : File.listRoots()) {
            folders.add(entry(root.getPath(), root.toPath()));
        }
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("path", null);
        answer.put("parent", null);
        answer.put("folders", folders);
        answer.put("trainingFiles", 0);
        return answer;
    }

    private static Map<String, Object> entry(String name, Path path) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("name", name);
        entry.put("path", path.toString());
        return entry;
    }
}
