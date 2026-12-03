package Application;

import CP.cp;
import Fit.FitActivity;
import Fit.FitRecord;
import Ftp.ftp;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Best average power (and heart rate) per duration, from one or many activities, and the FTP,
 * Critical Power, W' and PMax worked out from them. A {@code days} of 0 means all time.
 */
public final class BestPowerNumbers {
    private static final int[] BEST_POWER_INTERVALS_SECONDS = {
            1, 2, 3, 4, 5, 10, 15, 20, 25, 30, 45, 60, 90,
            120, 180, 240, 300, 600, 720, 1200, 1800, 2400,
            3600, 7200, 10800
    };
    /** Power graphs are smoothed with a centred moving average this many seconds wide. */
    private static final double POWER_SMOOTHING_SECONDS = 3;

    private BestPowerNumbers() {
    }

    /** The standard durations (seconds) that best-power numbers are calculated for. */
    public static int[] intervalsSeconds() {
        return BEST_POWER_INTERVALS_SECONDS.clone();
    }

    // ---- Thresholds over many activities ----

    /** Estimated FTP (95% of the best 20 minutes) over all activities. */
    public static double bestTwentyHist(List<FitActivity> activities) {
        return bestTwentyHist(activities, 0);
    }

    /** Estimated FTP (95% of the best 20 minutes) over the last {@code days} days. */
    public static double bestTwentyHist(List<FitActivity> activities, int days) {
        return ftp.estimate(bestPowerHist(activities, ftp.TEST_SECONDS, days));
    }

    /**
     * Critical Power from the best 3 and 20 minutes of the last {@code days} days, as the console app
     * has always worked it out ({@link cp#calcCP}); 0 when either effort is missing or the 3 minutes is
     * not above the 20 minutes. (The dashboard uses the envelope fit, {@link cp#fit}, instead.)
     */
    public static double criticalPowerHist(List<FitActivity> activities, int days) {
        double threeMinute = bestPowerHist(activities, cp.SHORT_EFFORT_SECONDS, days);
        double twentyMinute = bestPowerHist(activities, cp.LONG_EFFORT_SECONDS, days);
        if (threeMinute <= 0 || twentyMinute <= 0 || threeMinute <= twentyMinute) {
            return 0.0;
        }
        return new cp().calcCP(twentyMinute, threeMinute, 0);
    }

    /** PMax from the best 1 second of the last {@code days} days; 0 when there is no power. */
    public static double pMaxHist(List<FitActivity> activities, int days) {
        double oneSecond = bestPowerHist(activities, 1, days);
        return oneSecond <= 0 ? 0.0 : new cp().calcPMax(oneSecond);
    }

    /** W' from Critical Power and the best 3 minutes of the last {@code days} days; 0 when unavailable. */
    public static double wPrimeHist(List<FitActivity> activities, int days) {
        double criticalPower = criticalPowerHist(activities, days);
        double threeMinute = bestPowerHist(activities, cp.SHORT_EFFORT_SECONDS, days);
        if (criticalPower <= 0 || threeMinute <= criticalPower) {
            return 0.0;
        }
        return new cp().calcWPrime(criticalPower, threeMinute, cp.SHORT_EFFORT_SECONDS);
    }

    /** Highest average power over {@code intervalSeconds} among the activities of the last {@code days} days. */
    private static double bestPowerHist(List<FitActivity> activities, int intervalSeconds, int days) {
        double best = 0.0;
        for (FitActivity activity : selectActivities(activities, days)) {
            Double power = bestPowerWatts(activity, intervalSeconds);
            if (power != null) {
                best = Math.max(best, power);
            }
        }
        return best;
    }

    /** Best 20-minute power of one activity; 0 when it is shorter or has no power. */
    public static double bestTwenty(FitActivity activity) {
        if (activity.averagePower() == null || activity.duration().toSeconds() < ftp.TEST_SECONDS) {
            return 0.0;
        }
        return bestPowerWatts(activity, ftp.TEST_SECONDS);
    }

    // ---- Points over time, for graphs ----

    /** Power over time (seconds from the start), smoothed over 3 seconds. */
    public static List<PowerPoint> powerPoints(FitActivity activity) {
        return smooth(pointsFromStart(activity, FitRecord::power));
    }

    /** Heart rate over time (seconds from the start), as recorded. */
    public static List<PowerPoint> heartRatePoints(FitActivity activity) {
        return pointsFromStart(activity, FitRecord::heartRate);
    }

    /** Cadence over time (seconds from the start), as recorded. */
    public static List<PowerPoint> cadencePoints(FitActivity activity) {
        return pointsFromStart(activity, FitRecord::cadence);
    }

    /** The recorded values of one measure, at their time from the start (never below 0), in time order. */
    private static List<PowerPoint> pointsFromStart(FitActivity activity, Function<FitRecord, Integer> measure) {
        return timedSamples(activity, measure).stream()
                .map(point -> new PowerPoint(Math.max(point.seconds(), 0), point.power()))
                .toList();
    }

    /** The recorded values of one measure at their time from the activity's start, in time order. */
    private static List<PowerPoint> timedSamples(FitActivity activity, Function<FitRecord, Integer> measure) {
        if (activity == null || activity.startTime() == null) {
            return List.of();
        }
        List<PowerPoint> points = new ArrayList<>();
        for (FitRecord record : activity.records()) {
            Integer value = measure.apply(record);
            if (record.timestamp() != null && value != null) {
                points.add(new PowerPoint(secondsBetween(activity.startTime(), record.timestamp()), value));
            }
        }
        points.sort(Comparator.comparingDouble(PowerPoint::seconds));
        return points;
    }

    private static double secondsBetween(Instant from, Instant to) {
        return Duration.between(from, to).toMillis() / 1000.0;
    }

    /** Centred moving average over {@link #POWER_SMOOTHING_SECONDS}. */
    private static List<PowerPoint> smooth(List<PowerPoint> rawPoints) {
        List<PowerPoint> smoothed = new ArrayList<>(rawPoints.size());
        double halfWindow = POWER_SMOOTHING_SECONDS / 2;
        int left = 0;
        int right = 0;
        double powerSum = 0;
        for (PowerPoint point : rawPoints) {
            while (right < rawPoints.size() && rawPoints.get(right).seconds() <= point.seconds() + halfWindow) {
                powerSum += rawPoints.get(right).power();
                right++;
            }
            while (left < right && rawPoints.get(left).seconds() < point.seconds() - halfWindow) {
                powerSum -= rawPoints.get(left).power();
                left++;
            }
            smoothed.add(new PowerPoint(point.seconds(), powerSum / (right - left)));
        }
        return List.copyOf(smoothed);
    }

    // ---- Best values per duration ----

    /** Best power per standard duration of one activity. */
    public static List<PowerPoint> bestPowerPoints(FitActivity activity) {
        return bestPowerPoints(Collections.singletonList(activity));
    }

    /** Best power-to-weight per standard duration of one activity. */
    public static List<PowerPoint> bestPowerPointsWeight(FitActivity activity, int weight) {
        return bestPowerPointsWeight(Collections.singletonList(activity), weight);
    }

    /** Best power per standard duration over all activities. */
    public static List<PowerPoint> bestPowerPoints(List<FitActivity> activities) {
        return bestPowerPoints(activities, 0);
    }

    /** Best power per standard duration over the activities of the last {@code days} days (0 = all). */
    public static List<PowerPoint> bestPowerPoints(List<FitActivity> activities, int days) {
        return bestPoints(selectActivities(activities, days), 1, BestPowerNumbers::rawPowerPoints);
    }

    /** Best power-to-weight per standard duration over all activities. */
    public static List<PowerPoint> bestPowerPointsWeight(List<FitActivity> activities, int weight) {
        return bestPowerPointsWeight(activities, weight, 0);
    }

    /** Best power-to-weight per standard duration over the activities of the last {@code days} days (0 = all). */
    public static List<PowerPoint> bestPowerPointsWeight(List<FitActivity> activities, int weight, int days) {
        validateWeight(weight);
        return bestPoints(selectActivities(activities, days), weight, BestPowerNumbers::rawPowerPoints);
    }

    /** Highest average heart rate for each standard duration, across all given activities. */
    public static List<PowerPoint> bestHeartRatePoints(List<FitActivity> activities) {
        return bestPoints(selectActivities(activities, 0), 1, BestPowerNumbers::heartRatePoints);
    }

    public static List<PowerPoint> bestHeartRatePoints(FitActivity activity) {
        return bestHeartRatePoints(Collections.singletonList(activity));
    }

    /**
     * Best average power (W) of one activity for every standard duration and every Critical Power
     * envelope sample ({@link cp#ENVELOPE_SECONDS}) it is long enough for,
     * keyed by duration in seconds. Empty when the activity has no power data.
     */
    public static Map<Integer, Double> bestPowerCurve(FitActivity activity) {
        Map<Integer, Double> curve = new LinkedHashMap<>();
        List<PowerPoint> raw = rawPowerPoints(activity); // built once, reused for every duration
        // The shown durations plus the Critical Power envelope samples (see cp#ENVELOPE_SECONDS).
        java.util.SortedSet<Integer> durations = new java.util.TreeSet<>();
        for (int interval : BEST_POWER_INTERVALS_SECONDS) {
            durations.add(interval);
        }
        for (int interval : cp.ENVELOPE_SECONDS) {
            durations.add(interval);
        }
        for (int interval : durations) {
            Double power = bestAverage(raw, interval);
            if (power != null) {
                curve.put(interval, power);
            }
        }
        return curve;
    }

    /** Best average power of one activity over {@code intervalSeconds}, or null when it is too short. */
    public static Double bestPowerWatts(FitActivity activity, int intervalSeconds) {
        if (activity == null || intervalSeconds <= 0) {
            return null;
        }
        return bestAverage(rawPowerPoints(activity), intervalSeconds);
    }

    private static List<PowerPoint> rawPowerPoints(FitActivity activity) {
        return timedSamples(activity, FitRecord::power);
    }

    /**
     * For every standard duration, the best average of the samples over all activities, divided by
     * {@code divisor} (1 for watts, the weight for watts per kg). Durations no activity covers are left out.
     */
    private static List<PowerPoint> bestPoints(List<FitActivity> activities, int divisor,
                                               Function<FitActivity, List<PowerPoint>> samples) {
        List<List<PowerPoint>> perActivity = activities.stream().map(samples).toList();
        List<PowerPoint> result = new ArrayList<>();
        for (int interval : BEST_POWER_INTERVALS_SECONDS) {
            double best = Double.NEGATIVE_INFINITY;
            for (List<PowerPoint> activitySamples : perActivity) {
                Double average = bestAverage(activitySamples, interval);
                if (average != null) {
                    best = Math.max(best, average / divisor);
                }
            }
            if (best != Double.NEGATIVE_INFINITY) {
                result.add(new PowerPoint(interval, best));
            }
        }
        return List.copyOf(result);
    }

    private static void validateWeight(int weight) {
        if (weight <= 0) {
            throw new IllegalArgumentException("Weight must be greater than zero.");
        }
    }

    /** The activities that started within the last {@code days} days (all of them for 0). */
    private static List<FitActivity> selectActivities(List<FitActivity> activities, int days) {
        if (days < 0) {
            throw new IllegalArgumentException("Days must not be negative.");
        }
        if (activities == null || activities.isEmpty()) {
            return List.of();
        }
        if (days == 0) {
            return List.copyOf(activities);
        }
        Instant now = Instant.now();
        Instant cutoff = now.minus(Duration.ofDays(days));
        return activities.stream()
                .filter(activity -> activity != null
                        && activity.startTime() != null
                        && !activity.startTime().isBefore(cutoff)
                        && !activity.startTime().isAfter(now))
                .toList();
    }

    /**
     * Highest time-weighted average of the samples over any window of {@code intervalSeconds}
     * (each sample holds until the next one), or null when the samples cover less than that.
     */
    private static Double bestAverage(List<PowerPoint> samples, int intervalSeconds) {
        if (samples.size() < 2 || samples.get(samples.size() - 1).seconds() < intervalSeconds) {
            return null;
        }
        double[] integral = runningIntegral(samples);
        double best = Double.NEGATIVE_INFINITY;
        int startIndex = 0;
        for (int endIndex = 0; endIndex < samples.size(); endIndex++) {
            PowerPoint end = samples.get(endIndex);
            double windowStart = end.seconds() - intervalSeconds;
            if (windowStart < 0 || windowStart < samples.get(0).seconds()) {
                continue;
            }
            while (startIndex + 1 < samples.size() && samples.get(startIndex + 1).seconds() <= windowStart) {
                startIndex++;
            }
            if (startIndex >= samples.size() - 1) {
                continue;
            }
            PowerPoint sample = samples.get(startIndex);
            double area = integral[endIndex] - integral[startIndex]
                    - sample.power() * (windowStart - sample.seconds());
            double coveredSeconds = end.seconds() - windowStart;
            if (coveredSeconds >= intervalSeconds) {
                best = Math.max(best, area / coveredSeconds);
            }
        }
        return best == Double.NEGATIVE_INFINITY ? null : best;
    }

    /** integral[i] = the area under the samples from the first one up to sample i. */
    private static double[] runningIntegral(List<PowerPoint> samples) {
        double[] integral = new double[samples.size()];
        for (int index = 1; index < samples.size(); index++) {
            PowerPoint previous = samples.get(index - 1);
            PowerPoint current = samples.get(index);
            integral[index] = integral[index - 1] + previous.power() * (current.seconds() - previous.seconds());
        }
        return integral;
    }
}
