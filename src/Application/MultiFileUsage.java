package Application;

import Fit.FitActivity;
import Fit.TrainingFiles;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Loads and summarizes multiple FIT activities.
 *
 * The parsed activities are kept together so that later graph and comparison
 * functionality can use the same in-memory data.
 */
public class MultiFileUsage {
    private final List<FitActivity> activities = new ArrayList<>();

    /**
     * Reads every training file in {@code directory} (and its sub-folders). Files that cannot be read
     * are skipped with a message; the files themselves are never changed.
     *
     * @return the activities, oldest first
     */
    public List<FitActivity> loadFiles(Path directory) throws IOException {
        activities.clear();
        int failed = 0;
        for (Path file : TrainingFiles.list(directory)) {
            try {
                activities.add(TrainingFiles.parse(file));
            } catch (IOException | RuntimeException exception) {
                failed++;
            }
        }
        if (failed > 0) {
            System.out.println(failed + " file(s) could not be read.");
        }
        activities.sort(Comparator.comparing(FitActivity::startTime, Comparator.nullsFirst(Comparator.naturalOrder())));
        return List.copyOf(activities);
    }

    public List<FitActivity> activities() {
        return List.copyOf(activities);
    }

    public Duration totalDuration() {
        return activities.stream()
                .map(FitActivity::duration)
                .reduce(Duration.ZERO, Duration::plus);
    }

    /** Distance of all activities, from their recorded speed. */
    public double totalDistanceKilometers() {
        return activities.stream()
                .mapToDouble(FitActivity::recordedDistanceKilometers)
                .sum();
    }

    /** Prints one line per activity, then the totals. */
    public void printSummary() {
        if (activities.isEmpty()) {
            System.out.println("No FIT files found.");
            return;
        }
        for (int index = 0; index < activities.size(); index++) {
            printActivity(index + 1, activities.get(index));
        }
        printTotals();
    }

    private static void printActivity(int number, FitActivity activity) {
        String intensityFactor = activity.functionalThresholdPower() == null
                ? "unavailable"
                : String.format(Locale.ROOT, "%.3f", activity.intensityFactor());
        String trainingStressScore = activity.TSS() == 0.0
                ? "unavailable"
                : String.format(Locale.ROOT, "%.2f", activity.TSS());
        System.out.printf("%d. Duration: %s, Distance: %.2f km, NP: %.2f W, IF: %s, TSS: %s%n",
                number,
                FitFileUsage.formatDuration(activity.duration()),
                activity.recordedDistanceKilometers(),
                activity.normalizedPower(),
                intensityFactor,
                trainingStressScore);
    }

    private void printTotals() {
        double hours = totalDuration().toSeconds() / 3600.0;
        System.out.println("Total time: " + FitFileUsage.formatDuration(totalDuration()));
        System.out.printf("Total distance: %.2f km%n", totalDistanceKilometers());
        System.out.printf("Average speed: %.2f km/h%n", totalDistanceKilometers() / hours);
    }
}
