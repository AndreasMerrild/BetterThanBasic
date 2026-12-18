package Fit;

import java.io.IOException;
import java.nio.file.FileVisitOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/** Finding and reading training files (FIT and GoldenCheetah JSON). The files themselves are only ever read. */
public final class TrainingFiles {
    /** How many folders deep a training folder is searched (the folder itself is depth 1). */
    public static final int MAX_DEPTH = 6;

    private TrainingFiles() {
    }

    /** Reads a training file: GoldenCheetah {@code .json} or FIT (anything else). */
    public static FitActivity parse(Path file) throws IOException {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".json") ? new GoldenCheetahParser().parse(file) : new FitParser().parse(file);
    }

    /**
     * Reads a training file held in memory (GoldenCheetah when {@code fileName} ends in {@code .json},
     * otherwise FIT), without writing it anywhere.
     */
    public static FitActivity parse(String fileName, byte[] contents) throws IOException {
        if (fileName.toLowerCase(Locale.ROOT).endsWith(".json")) {
            try {
                return new GoldenCheetahParser().parse(new String(contents, java.nio.charset.StandardCharsets.UTF_8));
            } catch (IllegalArgumentException | ClassCastException exception) {
                throw new IOException("Could not read GoldenCheetah file " + fileName + ": " + exception.getMessage(),
                        exception);
            }
        }
        return new FitParser().parse(contents, fileName);
    }

    /** Whether this is a file type that {@link #parse} can read. */
    public static boolean isTrainingFile(Path file) {
        Path name = file.getFileName();
        if (name == null) {
            return false;
        }
        String text = name.toString().toLowerCase(Locale.ROOT);
        return !text.startsWith(".") && (text.endsWith(".fit") || text.endsWith(".json"));
    }

    /**
     * Every training file in {@code directory} and its sub-folders (up to {@link #MAX_DEPTH} deep),
     * sorted by path. Folders that cannot be read are skipped.
     */
    public static List<Path> list(Path directory) throws IOException {
        if (directory == null || !Files.isDirectory(directory)) {
            throw new IOException("Training folder does not exist: " + directory);
        }
        try (Stream<Path> paths = Files.find(directory, MAX_DEPTH,
                (path, attributes) -> attributes.isRegularFile() && isTrainingFile(path),
                FileVisitOption.FOLLOW_LINKS)) {
            return paths.sorted().toList();
        } catch (java.io.UncheckedIOException exception) {
            // A sub-folder could not be read: fall back to the files directly in the folder.
            try (Stream<Path> paths = Files.list(directory)) {
                return paths.filter(Files::isRegularFile).filter(TrainingFiles::isTrainingFile).sorted().toList();
            }
        }
    }
}
