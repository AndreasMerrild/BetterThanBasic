package Athlete;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Uploading saves the file in the athlete's training folder, and never overwrites or duplicates. */
public class uploadTest {
    private static final Path RIDE = Path.of("Test/Test/2026-01-20-125514-ELEMNT ROAM EFB1-17-0.fit");
    private static final String NAME = RIDE.getFileName().toString();

    @TempDir
    Path temp;
    private Path folder;
    private Athlete athlete;
    private byte[] ride;

    @BeforeEach
    void setUp() throws IOException {
        folder = Files.createDirectories(temp.resolve("rides"));
        athlete = new Athlete("test", "Test", temp.resolve("app/settings.properties"),
                temp.resolve("app/ride-cache.db"), null);
        athlete.saveSettings(AthleteSettings.DEFAULTS.withDataDirectory(folder.toString()));
        ride = Files.readAllBytes(RIDE);
    }

    @Test
    void savesTheRideInTheTrainingFolderAndShowsIt() throws IOException {
        assertEquals("added", athlete.importUpload(NAME, ride).status());
        assertTrue(Files.isRegularFile(folder.resolve(NAME)));
        assertEquals(1, athlete.rides().size());
    }

    @Test
    void usesTheYearSubFolderWhenThereIsOne() throws IOException {
        Files.createDirectories(folder.resolve("2026"));
        assertEquals("added", athlete.importUpload(NAME, ride).status());
        assertTrue(Files.isRegularFile(folder.resolve("2026").resolve(NAME)));
        assertFalse(Files.exists(folder.resolve(NAME)));
    }

    @Test
    void skipsAFileThatIsAlreadyThereWithoutOverwritingIt() throws IOException {
        Files.createDirectories(folder.resolve("old"));
        Files.write(folder.resolve("old").resolve(NAME), ride);
        assertEquals("exists", athlete.importUpload(NAME, ride).status());
        assertEquals("exists", athlete.importUpload("copy of the same ride.fit", ride).status());
        assertEquals(1, countFiles());
    }

    @Test
    void refusesWhatIsNotARideAndLeavesNothingBehind() throws IOException {
        assertEquals("failed", athlete.importUpload("broken.fit", new byte[] {1, 2, 3}).status());
        assertEquals(0, countFiles());
    }

    @Test
    void needsATrainingFolder() throws IOException {
        athlete.saveSettings(AthleteSettings.DEFAULTS);
        assertEquals("failed", athlete.importUpload(NAME, ride).status());
    }

    @Test
    void keepsOnlySafeFileNames() {
        assertEquals("ride.fit", Athlete.uploadFileName("C:\\Users\\x\\ride.fit"));
        assertEquals("evil.fit", Athlete.uploadFileName("../../evil.fit")); // only the name, never a path
        assertNull(Athlete.uploadFileName("notes.txt"));
        assertNull(Athlete.uploadFileName(".hidden.fit"));
    }

    private long countFiles() throws IOException {
        try (Stream<Path> files = Files.walk(folder)) {
            return files.filter(Files::isRegularFile).count();
        }
    }
}
