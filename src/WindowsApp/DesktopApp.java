package WindowsApp;

import Athlete.Athletes;
import Server.WebServer;
import com.sun.net.httpserver.HttpServer;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.Desktop;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.net.BindException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * What {@code BetterThanBasic.exe} runs: the same web server as {@link WebServer}, started without a
 * terminal. It opens the page in the browser and shows a small window ({@link StatusWindow}) to open the
 * page again or quit. Starting it a second time only opens the page of the one already running.
 *
 * The data (athletes and their rides) is kept in {@code %LOCALAPPDATA%\BetterThanBasic}, or in the folder
 * named by the environment variable {@code BTB_DATA_DIR}, so replacing the program never touches it.
 * What would be printed in a terminal goes to {@code log.txt} there.
 */
public final class DesktopApp {
    static final String NAME = "BetterThanBasic";
    /** Only this computer can reach the page. */
    private static final String ADDRESS = "127.0.0.1";
    /** Not 8080, so it can run next to the server of run-server.ps1 or Docker. */
    private static final int FIRST_PORT = 8420;
    private static final int PORTS_TO_TRY = 20;

    private DesktopApp() {
    }

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (ReflectiveOperationException | javax.swing.UnsupportedLookAndFeelException ignored) {
            // Java's own look is fine too.
        }
        try {
            run();
        } catch (Exception exception) {
            exception.printStackTrace();
            JOptionPane.showMessageDialog(null, NAME + " could not start:\n" + exception,
                    NAME, JOptionPane.ERROR_MESSAGE);
            System.exit(1);
        }
    }

    private static void run() throws Exception {
        Path data = dataFolder();
        Files.createDirectories(data);
        SingleInstance instance = SingleInstance.claim(data);
        if (instance == null) {
            openPage(pageAddress(SingleInstance.runningPort(data)));
            System.exit(0);
        }
        logTo(data.resolve("log.txt"));

        StatusWindow[] window = new StatusWindow[1];
        SwingUtilities.invokeAndWait(() -> window[0] = new StatusWindow(data));
        HttpServer server = startServer(new WebServer(new Athletes(data), frontendFolder()));
        int port = server.getAddress().getPort();
        instance.publishPort(port);
        String page = pageAddress(port);
        SwingUtilities.invokeLater(() -> window[0].running(page, server));
        openPage(page);
    }

    /** Starts on the first free port, always trying the same one first so the browser keeps its settings. */
    static HttpServer startServer(WebServer webServer) throws IOException {
        for (int port = FIRST_PORT; port < FIRST_PORT + PORTS_TO_TRY; port++) {
            try {
                return webServer.start(ADDRESS, port);
            } catch (BindException inUse) {
                System.out.println("Port " + port + " is in use, trying the next one.");
            }
        }
        throw new IOException("Ports " + FIRST_PORT + " to " + (FIRST_PORT + PORTS_TO_TRY - 1) + " are all in use");
    }

    static void openPage(String address) {
        try {
            Desktop.getDesktop().browse(URI.create(address));
        } catch (IOException | UnsupportedOperationException exception) {
            JOptionPane.showMessageDialog(null, "Open this address in your browser:\n" + address,
                    NAME, JOptionPane.INFORMATION_MESSAGE);
        }
    }

    private static String pageAddress(int port) {
        return "http://localhost:" + port;
    }

    private static Path dataFolder() {
        String chosen = System.getenv("BTB_DATA_DIR");
        if (chosen != null && !chosen.isBlank()) {
            return Path.of(chosen).toAbsolutePath().normalize();
        }
        String local = System.getenv("LOCALAPPDATA");
        return local == null || local.isBlank()
                ? Path.of(System.getProperty("user.home"), NAME)
                : Path.of(local, NAME);
    }

    /** The .exe sets btb.frontend to the frontend folder packed with it (see build.gradle.kts). */
    private static Path frontendFolder() {
        return Path.of(System.getProperty("btb.frontend", "frontend"));
    }

    private static void logTo(Path file) throws IOException {
        PrintStream log = new PrintStream(new FileOutputStream(file.toFile()), true, StandardCharsets.UTF_8);
        System.setOut(log);
        System.setErr(log);
    }
}
