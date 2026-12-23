package WindowsApp;

import Athlete.Athletes;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The .exe keeps its data in a chosen folder, used by one running program at a time. */
public class singleInstanceTest {
    @TempDir
    Path data;

    @Test
    void aSecondProgramFindsThePortOfTheFirst() throws Exception {
        try (SingleInstance first = SingleInstance.claim(data)) {
            assertNotNull(first);
            first.publishPort(8421);
            assertNull(SingleInstance.claim(data));
            assertEquals(8421, SingleInstance.runningPort(data));
        }
        try (SingleInstance next = SingleInstance.claim(data)) {
            assertNotNull(next); // free again once the first has ended
        }
    }

    @Test
    void athletesAreKeptInTheDataFolder() throws Exception {
        new Athletes(data).add("Test Rider");
        assertTrue(Files.isRegularFile(data.resolve("athletes.txt")));
        assertTrue(Files.isDirectory(data.resolve("athletes/test-rider")));
        assertEquals("Test Rider", new Athletes(data).get("test-rider").name());
    }
}
