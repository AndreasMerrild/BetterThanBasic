package Athlete;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rides of a training folder chosen in an older version are copied into the rides folder once. */
public class trainingFolderMoveTest {
    private static final Path RIDE = Path.of("Test/Test/2026-01-20-125514-ELEMNT ROAM EFB1-17-0.fit");
    private static final String NAME = RIDE.getFileName().toString();

    @TempDir
    Path temp;
    private Path oldFolder;
    private Path settingsFile;
    private Path ridesFolder;

    @BeforeEach
    void setUp() throws IOException {
        oldFolder = Files.createDirectories(temp.resolve("old/2026"));
        Files.copy(RIDE, oldFolder.resolve(NAME));
        Files.writeString(oldFolder.resolve("notes.txt"), "not a ride");
        settingsFile = temp.resolve("app/settings.properties");
        ridesFolder = temp.resolve("app/rides");
        writeSettings(temp.resolve("old").toString());
    }

    @Test
    void copiesTheRidesKeepingSubFoldersAndForgetsTheFolder() throws IOException {
        Athlete athlete = open();
        assertTrue(Files.isRegularFile(ridesFolder.resolve("2026").resolve(NAME)));
        assertFalse(Files.exists(ridesFolder.resolve("2026/notes.txt"))); // only training files
        assertArrayEquals(Files.readAllBytes(RIDE), Files.readAllBytes(oldFolder.resolve(NAME))); // original kept
        assertEquals(1, athlete.rides().size());
        assertNull(AthleteSettings.legacyDataDirectory(settingsFile));
        assertEquals("75.0", readSettings().getProperty("weightKg")); // the other settings stay
    }

    @Test
    void keepsTheFileTimeSoTheCacheIsReused() throws IOException {
        open();
        assertEquals(Files.getLastModifiedTime(oldFolder.resolve(NAME)),
                Files.getLastModifiedTime(ridesFolder.resolve("2026").resolve(NAME)));
    }

    @Test
    void triesAgainLaterWhenTheFolderIsMissing() throws IOException {
        writeSettings(temp.resolve("unplugged").toString());
        Athlete athlete = open();
        assertEquals(0, athlete.rides().size());
        athlete.saveSettings(athlete.settings().withWeight(70.0)); // saving keeps the old folder
        assertEquals(temp.resolve("unplugged").toString(), AthleteSettings.legacyDataDirectory(settingsFile));
    }

    @Test
    void doesNotCopyAFileThatIsAlreadyThere() throws IOException {
        Path existing = Files.createDirectories(ridesFolder.resolve("2026")).resolve(NAME);
        Files.writeString(existing, "already here");
        open();
        assertEquals("already here", Files.readString(existing));
    }

    private Athlete open() throws IOException {
        return new Athlete("test", "Test", settingsFile, temp.resolve("app/ride-cache.db"), ridesFolder, null);
    }

    private void writeSettings(String folder) throws IOException {
        Files.createDirectories(settingsFile.getParent());
        Properties properties = new Properties();
        properties.setProperty("weightKg", "75.0");
        properties.setProperty(AthleteSettings.LEGACY_DATA_DIRECTORY, folder);
        try (var writer = Files.newBufferedWriter(settingsFile, StandardCharsets.UTF_8)) {
            properties.store(writer, null);
        }
    }

    private Properties readSettings() throws IOException {
        Properties properties = new Properties();
        try (var reader = Files.newBufferedReader(settingsFile, StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        return properties;
    }
}
