package Test;

import Fit.TrainingFiles;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class trainingFolderTest {
    @TempDir
    Path folder;

    @Test
    void findsTrainingFilesInSubFoldersOnly() throws IOException {
        Files.createDirectories(folder.resolve("2026/01"));
        Files.writeString(folder.resolve("a.fit"), "");
        Files.writeString(folder.resolve("2026/01/b.FIT"), "");
        Files.writeString(folder.resolve("2026/c.json"), "");
        Files.writeString(folder.resolve("notes.txt"), "");
        Files.writeString(folder.resolve(".hidden.fit"), "");
        List<String> names = TrainingFiles.list(folder).stream()
                .map(path -> folder.relativize(path).toString().replace('\\', '/'))
                .toList();
        assertEquals(List.of("2026/01/b.FIT", "2026/c.json", "a.fit"), names);
    }
}
