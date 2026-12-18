package Fit;

import com.garmin.fit.Decoder;
import com.garmin.fit.FileIdMesg;
import com.garmin.fit.LapMesg;
import com.garmin.fit.Mesg;
import com.garmin.fit.MesgListener;
import com.garmin.fit.RecordMesg;
import com.garmin.fit.SessionMesg;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Parses activity FIT files using the official Garmin FIT Java SDK.
 */
public final class FitParser {
    public FitActivity parse(Path file) throws IOException {
        Objects.requireNonNull(file, "file");

        if (!Files.isRegularFile(file)) {
            throw new IOException("FIT file does not exist: " + file);
        }
        return parse(Files.readAllBytes(file), file.toString());
    }

    /** Reads a FIT file held in memory; {@code name} is only used in error messages. */
    public FitActivity parse(byte[] contents, String name) throws IOException {
        Objects.requireNonNull(contents, "contents");
        List<FitRecord> records = new ArrayList<>();
        List<FitLap> laps = new ArrayList<>();
        ActivityMetadata metadata = new ActivityMetadata();

        try {
            Decoder decoder = new Decoder(contents);
            decoder.addListener((MesgListener) mesg -> {
                if ("file_id".equals(mesg.getName())) {
                    metadata.accept(new FileIdMesg(mesg));
                } else if ("session".equals(mesg.getName())) {
                    metadata.accept(new SessionMesg(mesg));
                } else if ("record".equals(mesg.getName())) {
                    records.add(toRecord(new RecordMesg(mesg)));
                } else if ("lap".equals(mesg.getName())) {
                    laps.add(toLap(new LapMesg(mesg), laps.size() + 1));
                }
            });
            decoder.read();
        } catch (Exception exception) {
            String detail = exception.getMessage() == null
                    ? exception.getClass().getSimpleName()
                    : exception.getMessage();
            throw new IOException("Could not parse FIT file " + name + ": " + detail, exception);
        }

        Instant start = records.isEmpty() ? null : records.get(0).timestamp();
        Instant end = records.isEmpty() ? null : records.get(records.size() - 1).timestamp();
        return new FitActivity(metadata.deviceName, start, end,
                metadata.functionalThresholdPower, records, laps, metadata.totals());
    }

    private static FitRecord toRecord(RecordMesg record) {
        Instant timestamp = record.getTimestamp() == null
                ? null
                : record.getTimestamp().getDate().toInstant();
        Integer power = record.getPower();
        Integer heartRate = record.getHeartRate() == null ? null : record.getHeartRate().intValue();
        Double speed = record.getSpeed() == null ? null : record.getSpeed().doubleValue();
        Integer cadence = record.getCadence() == null ? null : record.getCadence().intValue();
        return new FitRecord(timestamp, power, heartRate, speed, cadence, leftBalance(record.getLeftRightBalance()));
    }

    /**
     * The left leg's share in percent from a FIT left_right_balance byte: the low 7 bits are a
     * percentage and the top bit says it is the right leg's share. Like GoldenCheetah, a value
     * without that bit is read as the left leg's share. 0xFF (and anything above 100 %) = not recorded.
     */
    static Double leftBalance(Short raw) {
        if (raw == null || raw == 0xFF) {
            return null;
        }
        int percent = raw & 0x7F;
        if (percent > 100) {
            return null;
        }
        return (raw & 0x80) != 0 ? 100.0 - percent : (double) percent;
    }

    private static FitLap toLap(LapMesg lap, int number) {
        Instant startTime = lap.getStartTime() == null
                ? null
                : lap.getStartTime().getDate().toInstant();
        Float elapsedSeconds = lap.getTotalElapsedTime();
        Duration duration = elapsedSeconds == null
                ? Duration.ZERO
                : Duration.ofMillis(Math.round(elapsedSeconds * 1000));
        return new FitLap(
                number,
                startTime,
                duration,
                toDouble(lap.getTotalDistance()),
                toDouble(lap.getAvgSpeed()),
                toDouble(lap.getMaxSpeed()),
                lap.getAvgPower(),
                lap.getMaxPower(),
                toInteger(lap.getAvgHeartRate()),
                toInteger(lap.getMaxHeartRate()),
                toInteger(lap.getAvgCadence()),
                toInteger(lap.getMaxCadence()));
    }

    private static Double toDouble(Number value) {
        return value == null ? null : value.doubleValue();
    }

    private static Integer toInteger(Number value) {
        return value == null ? null : value.intValue();
    }

    private static final class ActivityMetadata {
        private String deviceName;
        private Integer functionalThresholdPower;
        // Summed over the sessions (a file normally holds one; a multisport file holds one per leg).
        private Integer calories;
        private Double ascentMeters;
        private Double descentMeters;

        private void accept(FileIdMesg fileId) {
            deviceName = fileId.getProductName();
        }

        private void accept(SessionMesg session) {
            if (functionalThresholdPower == null) {
                functionalThresholdPower = session.getThresholdPower();
            }
            calories = add(calories, toInteger(session.getTotalCalories()));
            ascentMeters = add(ascentMeters, toDouble(session.getTotalAscent()));
            descentMeters = add(descentMeters, toDouble(session.getTotalDescent()));
        }

        private FitActivity.SessionTotals totals() {
            return new FitActivity.SessionTotals(calories, ascentMeters, descentMeters);
        }

        // Plain ifs, not ?: — a conditional mixing Double and double unboxes, and a null would throw.
        private static Integer add(Integer sum, Integer value) {
            if (value == null) {
                return sum;
            }
            return sum == null ? value : Integer.valueOf(sum + value);
        }

        private static Double add(Double sum, Double value) {
            if (value == null) {
                return sum;
            }
            return sum == null ? value : Double.valueOf(sum + value);
        }
    }
}
