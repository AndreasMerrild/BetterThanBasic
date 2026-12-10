package Test;

import Application.Threshold;
import Athlete.AthleteSettings;
import Fit.TrainingFiles;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class trainingFolderTest {
    @TempDir
    Path folder;

    @Test
    void anEmptyFolderMeansNone() {
        assertNull(AthleteSettings.parseDataDirectory(""));
        assertNull(AthleteSettings.parseDataDirectory("   "));
        assertNull(AthleteSettings.parseDataDirectory(null));
    }

    @Test
    void readsAnExistingFolderWithOrWithoutQuotes() {
        String expected = folder.toAbsolutePath().normalize().toString();
        assertEquals(expected, AthleteSettings.parseDataDirectory(folder.toString()));
        assertEquals(expected, AthleteSettings.parseDataDirectory(" \"" + folder + "\" "));
    }

    @Test
    void refusesAFolderThatDoesNotExist() {
        assertThrows(IllegalArgumentException.class,
                () -> AthleteSettings.parseDataDirectory(folder.resolve("missing").toString()));
    }

    @Test
    void choosingAFolderKeepsTheOtherSettings() {
        AthleteSettings settings = new AthleteSettings(72.5, Threshold.CP, Threshold.FTP, 42)
                .withDataDirectory(folder.toString());
        assertEquals(folder.toString(), settings.dataDirectory());
        assertEquals(72.5, settings.weightKg());
        assertEquals(folder.toString(), settings.withThresholdDays(90).withWeight(null).dataDirectory());
    }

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
