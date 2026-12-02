package Application;

import java.awt.FileDialog;
import java.awt.Frame;
import java.awt.GraphicsEnvironment;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;

/** Small helpers the console app uses: choosing a FIT file and formatting numbers for printing. */
public class FitFileUsage {

    /** Prints "label: value unit", or "label: unavailable" when there is no value. */
    public static void printAverage(String label, Double value, String unit) {
        if (value == null) {
            System.out.println(label + ": unavailable");
        } else {
            System.out.printf("%s: %.2f%s%n", label, value, unit);
        }
    }

    /** A duration as hh:mm:ss. */
    public static String formatDuration(Duration duration) {
        long seconds = duration.getSeconds();
        return String.format("%02d:%02d:%02d", seconds / 3600, (seconds % 3600) / 60, seconds % 60);
    }

    /** A best-power interval as a short label: 30s, 5m, 1h. */
    public static String formatInterval(int seconds) {
        if (seconds < 60) {
            return seconds + "s";
        }
        if (seconds % 3600 == 0) {
            return seconds / 3600 + "h";
        }
        return seconds / 60 + "m";
    }

    /** The number with the pattern and unit, or "-" when there is none. */
    public static String formatNumber(Number value, String unit, String pattern) {
        return value == null
                ? "-"
                : String.format(Locale.ROOT, pattern, value.doubleValue()) + unit;
    }

    /** Lets the user pick a .fit file in a file dialog; null when cancelled or no screen is available. */
    public static Path chooseFitFile() {
        if (GraphicsEnvironment.isHeadless()) {
            System.out.println("Cannot open the FIT file chooser because Java is running in headless mode.");
            return null;
        }

        FileDialog fileDialog = new FileDialog((Frame) null, "Select a FIT activity file", FileDialog.LOAD);
        fileDialog.setFilenameFilter((directory, name) -> name.toLowerCase(Locale.ROOT).endsWith(".fit"));
        fileDialog.setAlwaysOnTop(true);
        fileDialog.setVisible(true);

        if (fileDialog.getFile() == null) {
            return null;
        }
        return Path.of(fileDialog.getDirectory(), fileDialog.getFile());
    }
}
