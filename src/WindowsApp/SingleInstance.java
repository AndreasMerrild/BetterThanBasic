package WindowsApp;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * Lets only one program use a data folder at a time. The first one locks {@code app.lock} (Windows
 * releases it when the program ends, even after a crash) and writes its port to {@code app-port.txt},
 * where a second one finds the page to open.
 */
final class SingleInstance implements AutoCloseable {
    private static final int WAIT_STEP_MS = 200;
    private static final int WAIT_MS = 60_000;

    private final FileChannel channel;
    private final Path portFile;

    private SingleInstance(FileChannel channel, Path portFile) {
        this.channel = channel;
        this.portFile = portFile;
    }

    /** Claims the data folder, or returns null when a running program already has it. */
    static SingleInstance claim(Path data) throws IOException {
        FileChannel channel = FileChannel.open(data.resolve("app.lock"),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        FileLock lock;
        try {
            lock = channel.tryLock();
        } catch (OverlappingFileLockException exception) {
            lock = null;
        }
        if (lock == null) {
            channel.close();
            return null;
        }
        Files.deleteIfExists(portFile(data)); // left over from the last time
        return new SingleInstance(channel, portFile(data));
    }

    void publishPort(int port) throws IOException {
        Files.writeString(portFile, String.valueOf(port));
    }

    /** The port of the program that has the folder, waiting for it when it is still starting. */
    static int runningPort(Path data) throws IOException, InterruptedException {
        for (int waited = 0; waited < WAIT_MS; waited += WAIT_STEP_MS) {
            if (Files.isRegularFile(portFile(data))) {
                String text = Files.readString(portFile(data)).trim();
                if (!text.isEmpty()) {
                    return Integer.parseInt(text);
                }
            }
            Thread.sleep(WAIT_STEP_MS);
        }
        throw new IOException("It is already running, but does not answer. Close it and try again.");
    }

    private static Path portFile(Path data) {
        return data.resolve("app-port.txt");
    }

    @Override
    public void close() throws IOException {
        channel.close();
    }
}
