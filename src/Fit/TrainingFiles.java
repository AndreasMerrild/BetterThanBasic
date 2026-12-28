package Fit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Finding and reading training files (FIT, GoldenCheetah JSON and rides entered by hand, see
 * {@link ManualActivityFile}). The files themselves are only ever read.
 */
public final class TrainingFiles {
    /** How many folders deep a training folder is searched (the folder itself is depth 1). */
    public static final int MAX_DEPTH = 6;

    private TrainingFiles() {
    }

    /** Reads a training file: {@code .json} (GoldenCheetah, or a ride entered by hand) or FIT (anything else). */
    public static FitActivity parse(Path file) throws IOException {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".json") ? parseJson(Files.readString(file, StandardCharsets.UTF_8), file.toString())
                : new FitParser().parse(file);
    }

    /**
     * Reads a training file held in memory ({@code .json} when {@code fileName} ends in it, otherwise FIT),
     * without writing it anywhere.
     */
    public static FitActivity parse(String fileName, byte[] contents) throws IOException {
        if (fileName.toLowerCase(Locale.ROOT).endsWith(".json")) {
            return parseJson(new String(contents, StandardCharsets.UTF_8), fileName);
        }
        return new FitParser().parse(contents, fileName);
    }

    /** Reads the text of a {@code .json} training file: a ride entered by hand, otherwise a GoldenCheetah ride. */
    private static FitActivity parseJson(String json, String fileName) throws IOException {
        boolean manual = false;
        try {
            Object root = JsonReader.parse(json);
            manual = ManualActivityFile.isManual(root);
            return manual ? ManualActivityFile.read(root) : new GoldenCheetahParser().fromJson(root);
        } catch (IllegalArgumentException | ClassCastException exception) {
            String kind = manual ? "ride entered by hand" : "GoldenCheetah file";
            throw new IOException("Could not read " + kind + " " + fileName + ": " + exception.getMessage(), exception);
        }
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
