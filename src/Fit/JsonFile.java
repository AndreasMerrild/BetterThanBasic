package Fit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;

/** Small files holding one JSON object (see {@link JsonReader} and {@link JsonWriter}). */
public final class JsonFile {
    private JsonFile() {
    }

    /**
     * The object in the file, by field name; empty when there is no file. A file that cannot be read is an
     * error, so it is never overwritten with an empty one.
     */
    public static Map<String, Object> read(Path file) throws IOException {
        Map<String, Object> fields = new LinkedHashMap<>();
        if (!Files.isRegularFile(file)) {
            return fields;
        }
        try {
            Map<?, ?> saved = (Map<?, ?>) JsonReader.parse(Files.readString(file, StandardCharsets.UTF_8));
            saved.forEach((name, value) -> fields.put((String) name, value));
            return fields;
        } catch (RuntimeException exception) {
            throw new IOException("Could not read " + file.getFileName() + ": " + exception.getMessage(), exception);
        }
    }

    /** Writes a new file first and then swaps it in, so a crash halfway never leaves a broken file. */
    public static void write(Path file, Map<String, ?> fields) throws IOException {
        Path folder = file.toAbsolutePath().getParent();
        Files.createDirectories(folder);
        Path temporary = folder.resolve(file.getFileName() + ".tmp");
        Files.writeString(temporary, JsonWriter.write(fields), StandardCharsets.UTF_8);
        Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
    }
}
