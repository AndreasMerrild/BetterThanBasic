package Application;

import Fit.FitActivity;
import Fit.FitDatabase;
import Fit.FitLap;
import Ftp.ftp;

import java.io.IOException;
import java.nio.file.Path;
import java.util.InputMismatchException;
import java.util.List;
import java.util.Scanner;

/** The console app: a menu for FTP zones, analysing one ride, or analysing every stored ride. */
public class Running {
    private static final String LINE = "---------------------------------------------------";
    private static final String DASHES = "- - - - - - - - - - - - - - - - - - - - - - - - - - - - - -";
    private static final String NOT_AVAILABLE = "This is not applicable at the moment please try one of the other options. ";

    private FitDatabase database;

    /** Opens the training database the first time it is needed. */
    private FitDatabase database() throws IOException {
        if (database == null) {
            database = new FitDatabase();
        }
        return database;
    }

    /** Shows the main menu until the user chooses to exit. */
    public void run() {
        Scanner scanner = new Scanner(System.in);
        boolean active = true;
        boolean first = true;
        while (active) {
            printOptions(first);
            first = false;
            try {
                active = goInto(scanner, active);
            } catch (InputMismatchException exception) {
                scanner.nextLine();
                System.out.println("Please type a number.");
            }
        }
    }

    public void printOptions(boolean first) {
        if (first) {
            System.out.println(LINE);
            System.out.println("Welcome to the power calculater. ");
            System.out.println("Please submit all numbers as doubles (XXX.XX)");
            System.out.println("Let's start by choosing what part you want.");
        }
        System.out.println(LINE);
        System.out.println("Type in the number for the functionality you want:");
        System.out.println("1 : FTP zone calculation w weight");
        System.out.println("2 : FTP zone calculation w/o weight");
        System.out.println("3 : Parse a .fit activity file");
        System.out.println("4 : Import a folder of .fit files and analyse all stored training data");
        System.out.println("0 : Exit program");
    }

    /** Runs the main-menu option the user types; returns false when they chose to exit. */
    public boolean goInto(Scanner scanner, boolean active) {
        switch (scanner.nextInt()) {
            case 1 -> calculateFtp(scanner, true);
            case 2 -> calculateFtp(scanner, false);
            case 3 -> analyseOneFile(scanner);
            case 4 -> analyseAllFiles(scanner);
            case 0 -> {
                System.out.println("See you later. ");
                return false;
            }
            default -> System.out.println(NOT_AVAILABLE);
        }
        return active;
    }

    // ---- 1 and 2: FTP zones ----

    private void calculateFtp(Scanner scanner, boolean withWeight) {
        System.out.println("Let's start with the athlete name");
        String name = scanner.next();
        Double weight = null;
        if (withWeight) {
            System.out.println("Please specify the weight of the athlete in question. ");
            weight = scanner.nextDouble();
        }
        System.out.println("The power from the 20 min test.");
        double power = scanner.nextDouble();
        new ftp(name, weight).ftpCalc(power);
    }

    // ---- 3: one ride ----

    private void analyseOneFile(Scanner scanner) {
        System.out.println("Please select a FIT activity file to parse.");
        Path file = FitFileUsage.chooseFitFile();
        if (file == null) {
            System.out.println("No FIT file selected.");
            return;
        }
        System.out.println(DASHES);
        try {
            FitActivity activity = database().importFile(file);
            printActivitySummary(activity);
            printLapSummary(activity);
            oneFileMenu(scanner, activity);
        } catch (IOException | RuntimeException exception) {
            System.out.println("Could not parse FIT file: " + exception.getMessage());
            if (exception.getCause() != null) {
                System.out.println("Decoder detail: " + exception.getCause());
            }
        }
    }

    private void printActivitySummary(FitActivity activity) {
        System.out.println("Start: " + activity.startTime());
        System.out.println("End: " + activity.endTime());
        System.out.println("Duration: " + FitFileUsage.formatDuration(activity.duration()));
        FitFileUsage.printAverage("Average power", activity.averagePower(), " W");
        FitFileUsage.printAverage("Average speed", activity.averageSpeed(), " km/h");
        FitFileUsage.printAverage("Average cadence", activity.averageCadence(), " rpm");
        FitFileUsage.printAverage("Average heart rate", activity.averageHeartRate(), " bpm");
        System.out.println("Max heart rate: " + FitFileUsage.formatNumber(activity.maxHeartRate(), " bpm", "%.0f"));
        System.out.println("Min heart rate: " + FitFileUsage.formatNumber(activity.minHeartRate(), " bpm", "%.0f"));
        printThresholdNumbers(activity);
        if (activity.deviceName() != null) {
            System.out.println("Device: " + activity.deviceName());
        }
        System.out.println(DASHES);
    }

    /** FTP, IF, TSS, NP and VI, when the head unit stored an FTP in the file. */
    private void printThresholdNumbers(FitActivity activity) {
        if (activity.functionalThresholdPower() == null) {
            System.out.println("Head unit FTP: unavailable (not stored in the FIT file).");
            System.out.println("Intensity factor: unavailable (FTP was not stored in the FIT file).");
            System.out.println("Training stress score: unavailable (power was not stored in the FIT file).");
            return;
        }
        System.out.println(DASHES);
        System.out.println("Head unit FTP: " + activity.functionalThresholdPower() + " W");
        System.out.printf("Intensity factor: %.3f%n", activity.intensityFactor());
        System.out.printf("training stress score: %.2f%n", activity.TSS());
        System.out.println("Normalized power: " + String.format("%.2f", activity.normalizedPower()) + " W");
        System.out.println("Variability index: " + String.format("%.3f", activity.VI()));
    }

    private void printLapSummary(FitActivity activity) {
        if (activity.laps().isEmpty()) {
            System.out.println("No lap summaries recorded in this FIT file.");
            return;
        }
        System.out.println("Lap summaries:");
        System.out.println("Lap | Duration | Distance | Avg speed | Max speed | Avg power | Max power | Avg HR | Max HR | Min HR | Avg cadence | Max cadence");
        for (FitLap lap : activity.laps()) {
            System.out.println(lapLine(activity, lap));
        }
    }

    private static String lapLine(FitActivity activity, FitLap lap) {
        return String.join(" | ",
                String.format("%3d", lap.number()),
                FitFileUsage.formatDuration(lap.duration()),
                FitFileUsage.formatNumber(lap.distanceMeters(), " m", "%.0f"),
                FitFileUsage.formatNumber(lap.averageSpeedKilometersPerHour(), " km/h", "%.1f"),
                FitFileUsage.formatNumber(lap.maxSpeedKilometersPerHour(), " km/h", "%.1f"),
                FitFileUsage.formatNumber(lap.averagePower(), " W", "%.0f"),
                FitFileUsage.formatNumber(lap.maxPower(), " W", "%.0f"),
                FitFileUsage.formatNumber(lap.averageHeartRate(), " bpm", "%.0f"),
                FitFileUsage.formatNumber(lap.maxHeartRate(), " bpm", "%.0f"),
                FitFileUsage.formatNumber(activity.minHeartRate(lap), " bpm", "%.0f"),
                FitFileUsage.formatNumber(lap.averageCadence(), " rpm", "%.0f"),
                FitFileUsage.formatNumber(lap.maxCadence(), " rpm", "%.0f"));
    }

    /** The graphs and tables for one ride, until the user chooses 0. */
    private void oneFileMenu(Scanner scanner, FitActivity activity) {
        while (true) {
            System.out.println("What do you want shown? ");
            System.out.println("0: Nothing other than averages");
            System.out.println("1: Show the power graph");
            System.out.println("2: Show the heart-rate graph");
            System.out.println("3: Show the cadence graph");
            System.out.println("4: Show all three graphs together");
            System.out.println("5: Show the best Power graph");
            System.out.println("6: Show the best Power/kg graph");
            System.out.println("7: Show the best power table");
            System.out.println("8: Show the best Power/kg table");
            System.out.println("9: Show the best heart rate for each duration");
            switch (scanner.next()) {
                case "0" -> {
                    System.out.println("Returning to the start screen");
                    return;
                }
                case "1" -> Graph.showPowerGraph(activity);
                case "2" -> Graph.showHeartRateGraph(activity);
                case "3" -> Graph.showCadenceGraph(activity);
                case "4" -> Graph.showCombinedGraph(activity);
                case "5" -> Graph.showBestPowerGraph(activity);
                case "6" -> {
                    int weight = readWeight(scanner);
                    System.out.println("Showing a graph with best power per weight data");
                    Graph.showPowerWeightGraph(activity, weight);
                }
                case "7" -> {
                    int weight = readWeight(scanner);
                    System.out.println("Showing a table with best powerdata");
                    TableBestPowerNumbers.showBestPowerTable(activity, weight);
                }
                case "8" -> {
                    int weight = readWeight(scanner);
                    System.out.println("Showing a table with best power per weight data");
                    TableBestPowerNumbers.showBestPowerTable(activity, weight);
                }
                case "9" -> printBestHeartRate(BestPowerNumbers.bestHeartRatePoints(activity));
                default -> System.out.println(NOT_AVAILABLE);
            }
        }
    }

    // ---- 4: every stored ride ----

    private void analyseAllFiles(Scanner scanner) {
        System.out.println("Enter a directory with new FIT files to import "
                + "(leave empty to use the stored training data):");
        scanner.nextLine();
        // Strip the quotes Windows "Copy as path" adds.
        String directoryText = scanner.nextLine().trim().replace("\"", "");
        MultiFileUsage usage = new MultiFileUsage();
        try {
            usage.loadFiles(database(), directoryText.isEmpty() ? null : Path.of(directoryText));
            usage.printSummary();
        } catch (IOException | RuntimeException exception) {
            System.out.println("Could not load FIT files: " + exception.getMessage());
            return;
        }
        allFilesMenu(scanner, usage.activities());
    }

    /** The graphs, tables and thresholds over every stored ride, until the user chooses 0. */
    private void allFilesMenu(Scanner scanner, List<FitActivity> activities) {
        while (true) {
            System.out.println("What do you want shown? ");
            System.out.println("0: Nothing other than averages");
            System.out.println("1: Show the best power graph");
            System.out.println("2: Show the best Power/kg graph");
            System.out.println("3: Show the best power table");
            System.out.println("4: Calculate FTP from the best 20 min");
            System.out.println("5 : Calculate CP from the best 3 and 20 min");
            System.out.println("6: Show the best heart rate for each duration");
            switch (scanner.next()) {
                case "0" -> {
                    System.out.println("Returning to the start screen");
                    return;
                }
                case "1" -> {
                    System.out.println("Showing a graph with best power data");
                    Graph.showBestPowerGraph(activities, readDays(scanner));
                }
                case "2" -> {
                    int weight = readWeight(scanner);
                    System.out.println("Showing a graph with best power per weight data");
                    Graph.showPowerWeightGraph(activities, weight, readDays(scanner));
                }
                case "3" -> {
                    int weight = readWeight(scanner);
                    System.out.println("Showing a table with best power data");
                    TableBestPowerNumbers.showBestPowerTable(activities, weight, readDays(scanner));
                }
                case "4" -> {
                    System.out.println("Calculating FTP from the best 20 min");
                    System.out.println("The FTP is: " + BestPowerNumbers.bestTwentyHist(activities, readDays(scanner)));
                }
                case "5" -> {
                    System.out.println("Calculating CP from the best 3 and 20 min");
                    printCriticalPower(activities, readDays(scanner));
                }
                case "6" -> printBestHeartRate(BestPowerNumbers.bestHeartRatePoints(activities));
                default -> System.out.println(NOT_AVAILABLE);
            }
        }
    }

    /** Critical Power, PMax and W' over the last {@code days} days, or why each is unavailable. */
    private void printCriticalPower(List<FitActivity> activities, int days) {
        double criticalPower = BestPowerNumbers.criticalPowerHist(activities, days);
        if (criticalPower <= 0) {
            System.out.println("Critical Power is unavailable: efforts of 2 - 3:20 minutes and 12 - 20 minutes are required.");
        } else {
            System.out.println("The Critical Power is: " + criticalPower + " W");
        }
        double pMax = BestPowerNumbers.pMaxHist(activities, days);
        if (pMax <= 0) {
            System.out.println("PMax is unavailable: a 1-second power effort is required.");
        } else {
            System.out.println("PMax is: " + pMax + " W");
        }
        double wPrime = BestPowerNumbers.wPrimeHist(activities, days);
        if (wPrime <= 0) {
            System.out.println("W' is unavailable: both a 3-minute power effort and Critical Power are required.");
        } else {
            System.out.printf("W' is: %.0f J%n", wPrime);
        }
    }

    private void printBestHeartRate(List<PowerPoint> points) {
        if (points.isEmpty()) {
            System.out.println("No heart rate data available.");
            return;
        }
        System.out.println("Duration | Best avg HR");
        for (PowerPoint point : points) {
            System.out.printf("%8s | %.0f bpm%n", FitFileUsage.formatInterval((int) point.seconds()), point.power());
        }
    }

    // ---- Reading input ----

    private int readWeight(Scanner scanner) {
        System.out.println("Please specify the weight of the athlete in question. ");
        return scanner.nextInt();
    }

    private int readDays(Scanner scanner) {
        System.out.println("Check activities from the last N days (0 for all-time):");
        int days = scanner.nextInt();
        if (days < 0) {
            throw new IllegalArgumentException("Days must not be negative.");
        }
        return days;
    }
}
