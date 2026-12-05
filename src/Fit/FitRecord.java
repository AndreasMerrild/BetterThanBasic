package Fit;

import java.time.Instant;

/**
 * One recorded sample from a FIT activity file.
 *
 * @param leftBalance the left leg's share of the power in percent (e.g. 51.0 = 51 % left, 49 % right);
 *                    null when the power meter does not measure each leg
 */
public record FitRecord(
        Instant timestamp,
        Integer power,
        Integer heartRate,
        Double speed,
        Integer cadence,
        Double leftBalance) {

    /** A sample without left/right balance. */
    public FitRecord(Instant timestamp, Integer power, Integer heartRate, Double speed, Integer cadence) {
        this(timestamp, power, heartRate, speed, cadence, null);
    }

    /** The same sample with a left/right balance. */
    public FitRecord withLeftBalance(Double balance) {
        return new FitRecord(timestamp, power, heartRate, speed, cadence, balance);
    }
}
