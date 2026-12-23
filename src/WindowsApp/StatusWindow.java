package WindowsApp;

import com.sun.net.httpserver.HttpServer;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.nio.file.Path;

/** The small window that shows the program is running. Closing it quits the program. */
final class StatusWindow {
    private static final int STOP_SECONDS = 2;

    private final JFrame frame = new JFrame(DesktopApp.NAME);
    private final JLabel status = new JLabel("Starting…");
    private final JButton open = new JButton("Open in browser");
    private String page;
    private HttpServer server;

    StatusWindow(Path data) {
        String icon = System.getProperty("btb.icon"); // set by the .exe, see build.gradle.kts
        if (icon != null) {
            frame.setIconImage(new ImageIcon(icon).getImage());
        }
        open.setEnabled(false);
        open.addActionListener(event -> DesktopApp.openPage(page));
        JButton folder = new JButton("Open data folder");
        folder.addActionListener(event -> openFolder(data));
        JButton quit = new JButton("Quit");
        quit.addActionListener(event -> quit());

        JPanel buttons = new JPanel();
        buttons.setLayout(new BoxLayout(buttons, BoxLayout.X_AXIS));
        buttons.setAlignmentX(Component.LEFT_ALIGNMENT);
        buttons.add(open);
        buttons.add(Box.createHorizontalStrut(8));
        buttons.add(folder);
        buttons.add(Box.createHorizontalStrut(8));
        buttons.add(quit);

        JPanel content = new JPanel();
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        content.add(status);
        content.add(Box.createVerticalStrut(4));
        content.add(new JLabel("Keep this window open while you use it. Closing it quits the program."));
        content.add(Box.createVerticalStrut(16));
        content.add(buttons);

        frame.setContentPane(content);
        frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                quit();
            }
        });
        frame.setResizable(false);
        frame.pack();
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
    }

    void running(String page, HttpServer server) {
        this.page = page;
        this.server = server;
        status.setText("Running at " + page);
        open.setEnabled(true);
        open.requestFocusInWindow();
    }

    private static void openFolder(Path data) {
        try {
            Desktop.getDesktop().open(data.toFile());
        } catch (IOException exception) {
            System.err.println("Could not open " + data + ": " + exception);
        }
    }

    /** Lets a request that is being answered (e.g. an upload) finish first, for a moment. */
    private void quit() {
        frame.setVisible(false);
        if (server != null) {
            server.stop(STOP_SECONDS);
        }
        System.exit(0);
    }
}
