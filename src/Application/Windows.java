package Application;

import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.util.function.Supplier;

/** Opens the console app's graph and table windows. */
final class Windows {
    private Windows() {
    }

    /**
     * Opens a window titled {@code title} showing the panel {@code content} makes, or prints that
     * {@code what} cannot be shown when Java has no screen (headless mode).
     */
    static void open(String title, String what, Supplier<JPanel> content) {
        if (GraphicsEnvironment.isHeadless()) {
            System.out.println("Cannot display " + what + " because Java is running in headless mode.");
            return;
        }
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame(title);
            frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
            frame.setContentPane(content.get());
            frame.pack();
            frame.setLocationByPlatform(true);
            frame.setVisible(true);
        });
    }
}
