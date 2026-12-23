package Sync;

import Fit.JsonFile;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import java.util.function.Function;

/**
 * A small JSON file with one entry per service: {@code sync-apps.json} (the {@link SyncApp}s, shared by all
 * athletes) or an athlete's {@code sync.json} (their {@link SyncAccount}s). Both hold secrets, so they are never
 * sent to the browser and never committed.
 */
final class SyncStore {
    private final Path file;

    SyncStore(Path file) {
        this.file = file;
    }

    /** The saved entry of this service, or {@code missing} when there is none. */
    <T> T read(SyncProvider provider, Function<Map<?, ?>, T> fromMap, T missing) throws IOException {
        try {
            return JsonFile.read(file).get(provider.id()) instanceof Map<?, ?> saved ? fromMap.apply(saved) : missing;
        } catch (RuntimeException exception) {
            throw new IOException("Could not read " + file.getFileName() + ": " + exception.getMessage(), exception);
        }
    }

    /** Saves the entry of this service; null removes it. */
    void save(SyncProvider provider, Map<String, Object> entry) throws IOException {
        Map<String, Object> entries = JsonFile.read(file);
        if (entry == null) {
            entries.remove(provider.id());
        } else {
            entries.put(provider.id(), entry);
        }
        JsonFile.write(file, entries);
    }
}
