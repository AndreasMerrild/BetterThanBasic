package Fit;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * The activity data extracted from a FIT (or GoldenCheetah) file, and the numbers worked out from it.
 * A ride entered by hand (see {@link ManualActivityFile}) has no recorded seconds: its numbers are the
 * {@link #manual} totals the rider typed in.
 *
 * @param manual the totals typed in for a ride entered by hand; null for a recorded ride
 */
public record FitActivity(
        String deviceName,
        Instant startTime,
        Instant endTime,
        Integer functionalThresholdPower,
        List<FitRecord> records,
        List<FitLap> laps,
        SessionTotals totals,
        Double editedDistanceKm,
        ManualTotals manual) {

    private static final double METERS_PER_SECOND_TO_KILOMETERS_PER_HOUR = 3.6;
    private static final int NORMALIZED_POWER_WINDOW_SECONDS = 30;

    /**
     * The ride's own totals for the whole ride: the head unit's (FIT session message), or typed in for a ride
     * entered by hand; each is null when it was not recorded.
     *
     * @param calories      energy used in kcal
     * @param ascentMeters  total climbing in m
     * @param descentMeters total descending in m
     */
    public record SessionTotals(Integer calories, Double ascentMeters, Double descentMeters) {
        public static final SessionTotals NONE = new SessionTotals(null, null, null);
    }

    /**
     * The totals the rider typed in for a ride entered by hand, which has no recorded seconds to work them out
     * from. Each is null when the rider did not know it: a value of 0 or below is kept as null.
     *
     * @param distanceKm      distance in km
     * @param avgPower        average power in W
     * @param normalizedPower normalized power in W
     * @param avgHeartRate    average heart rate in bpm
     * @param maxHeartRate    highest heart rate in bpm
     * @param avgCadence      average cadence in rpm
     */
    public record ManualTotals(Double distanceKm, Double avgPower, Double normalizedPower, Double avgHeartRate,
                               Integer maxHeartRate, Double avgCadence) {
        public ManualTotals {
            distanceKm = known(distanceKm);
            avgPower = known(avgPower);
            normalizedPower = known(normalizedPower);
            avgHeartRate = known(avgHeartRate);
            maxHeartRate = maxHeartRate == null || maxHeartRate <= 0 ? null : maxHeartRate;
            avgCadence = known(avgCadence);
        }

        private static Double known(Double value) {
            return value == null || !(value > 0) || value.isInfinite() ? null : value;
        }
    }

    public FitActivity {
        records = List.copyOf(records);
        laps = List.copyOf(laps);
        totals = totals == null ? SessionTotals.NONE : totals;
        editedDistanceKm = editedDistanceKm == null || !(editedDistanceKm >= 0) ? null : editedDistanceKm;
    }

    /** As recorded, with a distance typed in by the rider (null = the recorded distance). */
    public FitActivity(String deviceName, Instant startTime, Instant endTime, Integer functionalThresholdPower,
                       List<FitRecord> records, List<FitLap> laps, SessionTotals totals, Double editedDistanceKm) {
        this(deviceName, startTime, endTime, functionalThresholdPower, records, laps, totals, editedDistanceKm, null);
    }

    /** As recorded, without a distance typed in by the rider. */
    public FitActivity(String deviceName, Instant startTime, Instant endTime, Integer functionalThresholdPower,
                       List<FitRecord> records, List<FitLap> laps, SessionTotals totals) {
        this(deviceName, startTime, endTime, functionalThresholdPower, records, laps, totals, null);
    }

    /**
     * A ride entered by hand: it started at {@code startTime} and lasted {@code duration}, with the totals the
     * rider typed in and no recorded seconds, laps or head unit.
     */
    public static FitActivity enteredByHand(Instant startTime, Duration duration, ManualTotals manual,
                                            SessionTotals totals) {
        return new FitActivity(null, startTime, startTime.plus(duration), null, List.of(), List.of(), totals, null,
                Objects.requireNonNull(manual));
    }

    public FitActivity(String deviceName, Instant startTime, Instant endTime,
                       Integer functionalThresholdPower, List<FitRecord> records, List<FitLap> laps) {
        this(deviceName, startTime, endTime, functionalThresholdPower, records, laps, SessionTotals.NONE);
    }

    public FitActivity(String deviceName, Instant startTime, Instant endTime, List<FitRecord> records) {
        this(deviceName, startTime, endTime, null, records, List.of());
    }

    public FitActivity(String deviceName, Instant startTime, Instant endTime,
                       Integer functionalThresholdPower, List<FitRecord> records) {
        this(deviceName, startTime, endTime, functionalThresholdPower, records, List.of());
    }

    /** The same ride with its IF and TSS measured against {@code watts} instead of the head unit's FTP. */
    public FitActivity withFunctionalThresholdPower(Integer watts) {
        return new FitActivity(deviceName, startTime, endTime, watts, records, laps, totals, editedDistanceKm, manual);
    }

    /** The same ride with a distance typed in by the rider (null = the recorded distance). */
    public FitActivity withEditedDistance(Double kilometers) {
        return new FitActivity(deviceName, startTime, endTime, functionalThresholdPower, records, laps, totals,
                kilometers, manual);
    }

    /** Whether the ride was entered by hand (see {@link #manual}) instead of recorded. */
    public boolean isManual() {
        return manual != null;
    }

    public Duration duration() {
        if (startTime == null || endTime == null) {
            return Duration.ZERO;
        }
        return Duration.between(startTime, endTime);
    }

    /**
     * The ride's distance in km: the one the rider typed in (e.g. for an indoor ride) when there is
     * one, otherwise the {@link #deviceDistanceKilometers() recorded} one.
     */
    public double distanceKilometers() {
        return isDistanceEdited() ? editedDistanceKm : deviceDistanceKilometers();
    }

    /** Whether the rider typed in the distance instead of using the recorded one. */
    public boolean isDistanceEdited() {
        return editedDistanceKm != null;
    }

    /**
     * Distance in km from the head unit's laps when it recorded them, otherwise from the recorded speed. For a ride
     * entered by hand: the distance typed in with it (0 when not known).
     */
    public double deviceDistanceKilometers() {
        if (isManual()) {
            return manual.distanceKm() == null ? 0.0 : manual.distanceKm();
        }
        double lapMeters = laps.stream()
                .map(FitLap::distanceMeters)
                .filter(Objects::nonNull)
                .mapToDouble(Double::doubleValue)
                .sum();
        return lapMeters > 0 ? lapMeters / 1000.0 : recordedDistanceKilometers();
    }

    /** Distance in km by integrating the recorded speed (m/s) over the time between samples. */
    public double recordedDistanceKilometers() {
        double meters = 0.0;
        for (int index = 1; index < records.size(); index++) {
            FitRecord previous = records.get(index - 1);
            FitRecord current = records.get(index);
            if (previous.timestamp() == null || current.timestamp() == null
                    || previous.speed() == null || current.speed() == null) {
                continue;
            }
            long millis = Duration.between(previous.timestamp(), current.timestamp()).toMillis();
            if (millis <= 0) {
                continue;
            }
            double averageSpeed = (previous.speed() + current.speed()) / 2.0;
            meters += averageSpeed * millis / 1000.0;
        }
        return meters / 1000.0;
    }

    /** Variability index: normalized power / average power (0 without FTP or power data). */
    public double VI() {
        Double average = averagePower();
        if (!hasFunctionalThresholdPower() || normalizedPower() <= 0 || average == null) {
            return 0.0;
        }
        return normalizedPower() / average;
    }

    /** Training stress score (0 without FTP or power data). */
    public double TSS() {
        if (startTime == null || endTime == null || !hasPower() || !hasFunctionalThresholdPower()) {
            return 0.0;
        }
        return ((duration().toSeconds() * normalizedPower() * intensityFactor())
                / (functionalThresholdPower * 3600)) * 100;
    }

    /** Whether there is power to measure: recorded power above zero, or for a ride entered by hand a typed-in one. */
    private boolean hasPower() {
        if (isManual()) {
            return normalizedPower() > 0;
        }
        Double average = averagePower();
        return average != null && average > 0;
    }

    /** Intensity factor: normalized power / FTP (0 without FTP). */
    public double intensityFactor() {
        if (!hasFunctionalThresholdPower()) {
            return 0.0;
        }
        return normalizedPower() / functionalThresholdPower;
    }

    /**
     * Normalized power: the fourth-power mean of the 30-second rolling average power. For a ride entered by hand the
     * one typed in, or else its average power (NP is never below the average, so that is the closest known value).
     */
    public double normalizedPower() {
        if (isManual()) {
            Double watts = manual.normalizedPower() != null ? manual.normalizedPower() : manual.avgPower();
            return watts == null ? 0.0 : watts;
        }
        if (startTime == null || endTime == null || averagePower() == null) {
            return 0.0;
        }
        List<Double> rollingAverages = rolling30SecondAveragePower();
        if (rollingAverages.isEmpty()) {
            return 0.0;
        }
        List<Double> fourthPowers = rollingAverages.stream().map(power -> Math.pow(power, 4)).toList();
        return Math.pow(average(fourthPowers), 0.25);
    }

    public Double averagePower() {
        return isManual() ? manual.avgPower() : average(records.stream().map(FitRecord::power).toList());
    }

    /**
     * Returns the trailing 30-second average power at each recorded power sample.
     * The first value is returned only after a complete 30-second window exists.
     */
    public List<Double> rolling30SecondAveragePower() {
        List<FitRecord> powerRecords = records.stream()
                .filter(record -> record.timestamp() != null && record.power() != null)
                .sorted(Comparator.comparing(FitRecord::timestamp))
                .toList();
        if (powerRecords.isEmpty()) {
            return List.of();
        }

        Instant firstFullWindow = powerRecords.get(0).timestamp().plusSeconds(NORMALIZED_POWER_WINDOW_SECONDS);
        List<Double> averages = new ArrayList<>();
        for (int endIndex = 0; endIndex < powerRecords.size(); endIndex++) {
            Instant end = powerRecords.get(endIndex).timestamp();
            if (end.isBefore(firstFullWindow)) {
                continue;
            }
            int startIndex = windowStartIndex(powerRecords, endIndex);
            averages.add(average(powerRecords.subList(startIndex, endIndex + 1).stream()
                    .map(FitRecord::power)
                    .toList()));
        }
        return List.copyOf(averages);
    }

    /** First record that is at most 30 seconds before the record at {@code endIndex}. */
    private static int windowStartIndex(List<FitRecord> powerRecords, int endIndex) {
        Instant windowStart = powerRecords.get(endIndex).timestamp().minusSeconds(NORMALIZED_POWER_WINDOW_SECONDS);
        int startIndex = endIndex;
        while (startIndex > 0 && !powerRecords.get(startIndex - 1).timestamp().isBefore(windowStart)) {
            startIndex--;
        }
        return startIndex;
    }

    /**
     * Average speed in km/h: with a typed-in distance that distance over the elapsed time (the
     * recorded speed of e.g. an indoor ride does not match it), otherwise the average recorded speed.
     * A ride entered by hand has no recorded speed, so it is always its distance over its time.
     */
    public Double averageSpeed() {
        if (isDistanceEdited() || isManual()) {
            double hours = duration().toMillis() / 3_600_000.0;
            double kilometers = distanceKilometers();
            return kilometers > 0 && hours > 0 ? kilometers / hours : null;
        }
        Double averageSpeed = average(records.stream().map(FitRecord::speed).toList());
        return averageSpeed == null ? null : averageSpeed * METERS_PER_SECOND_TO_KILOMETERS_PER_HOUR;
    }

    public Double averageCadence() {
        return isManual() ? manual.avgCadence() : average(records.stream().map(FitRecord::cadence).toList());
    }

    public Double averageHeartRate() {
        return isManual() ? manual.avgHeartRate() : average(records.stream().map(FitRecord::heartRate).toList());
    }

    public Integer maxHeartRate() {
        if (isManual()) {
            return manual.maxHeartRate();
        }
        return records.stream().map(FitRecord::heartRate).filter(Objects::nonNull)
                .max(Integer::compare).orElse(null);
    }

    public Integer minHeartRate() {
        return records.stream().map(FitRecord::heartRate).filter(Objects::nonNull)
                .min(Integer::compare).orElse(null);
    }

    /** Lowest recorded heart rate inside the lap's time window (FIT laps don't store a min HR). */
    public Integer minHeartRate(FitLap lap) {
        if (lap.startTime() == null) {
            return null;
        }
        Instant end = lap.startTime().plus(lap.duration());
        return records.stream()
                .filter(r -> r.timestamp() != null && r.heartRate() != null
                        && !r.timestamp().isBefore(lap.startTime()) && r.timestamp().isBefore(end))
                .map(FitRecord::heartRate).min(Integer::compare).orElse(null);
    }

    private boolean hasFunctionalThresholdPower() {
        return functionalThresholdPower != null && functionalThresholdPower > 0;
    }

    private static Double average(List<? extends Number> values) {
        return values.stream()
                .filter(Objects::nonNull)
                .mapToDouble(Number::doubleValue)
                .average()
                .stream()
                .boxed()
                .findFirst()
                .orElse(null);
    }
}
