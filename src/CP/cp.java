package CP;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Critical Power (two-parameter model): CP, W' (the work that can be done above CP) and PMax.
 * CP and W' are found with GoldenCheetah's default "envelope" method ({@link #fit}); {@link #calcCP}
 * is the older calculation from just a 3 and a 20 minute effort.
 */
public class cp {
    /** The short effort of the two-effort calculation {@link #calcCP}. */
    public static final int SHORT_EFFORT_SECONDS = 3 * 60;
    /** The long effort of the two-effort calculation {@link #calcCP}. */
    public static final int LONG_EFFORT_SECONDS = 20 * 60;

    /** Anaerobic window of the envelope fit (seconds, both ends included): it sets W'. Same as GoldenCheetah. */
    public static final int ANAEROBIC_FROM_SECONDS = 120;
    public static final int ANAEROBIC_TO_SECONDS = 200;
    /** Aerobic window of the envelope fit (seconds, both ends included): it sets CP. Same as GoldenCheetah. */
    public static final int AEROBIC_FROM_SECONDS = 720;
    public static final int AEROBIC_TO_SECONDS = 1200;

    /**
     * The durations whose best power the envelope looks at: every 10 s in the anaerobic window and
     * every 30 s in the aerobic window. (GoldenCheetah looks at every second; these samples find
     * practically the same envelope while each ride only has to store a few numbers.)
     */
    public static final int[] ENVELOPE_SECONDS = envelopeSeconds();

    private static int[] envelopeSeconds() {
        List<Integer> seconds = new ArrayList<>();
        for (int t = ANAEROBIC_FROM_SECONDS; t <= ANAEROBIC_TO_SECONDS; t += 10) {
            seconds.add(t);
        }
        for (int t = AEROBIC_FROM_SECONDS; t <= AEROBIC_TO_SECONDS; t += 30) {
            seconds.add(t);
        }
        return seconds.stream().mapToInt(Integer::intValue).toArray();
    }

    private static final int MAX_ITERATIONS = 100;
    private static final double CONVERGED = 1e-4;
    /** Smallest tau (W' / CP, in minutes) the fit starts from, as in GoldenCheetah. */
    private static final double TAU_MIN_MINUTES = 0.5;

    /**
     * The result of the envelope fit.
     *
     * @param criticalPower CP in watts
     * @param wPrime        W' in joules
     * @param cpSeconds     the aerobic effort the model curve touches: it sets CP
     * @param wPrimeSeconds the anaerobic effort the model curve touches: it sets W'
     * @param iterations    how many rounds the fit needed to settle
     */
    public record Fit(double criticalPower, double wPrime, int cpSeconds, int wPrimeSeconds, int iterations) {
    }

    public cp() {
    }

    /**
     * Fits the two-parameter model {@code P(t) = CP + W'/t} with GoldenCheetah's default "envelope"
     * method (PDModel::deriveCPParameters). Writing W' = CP * tau * 60 (tau in minutes):
     * <ol>
     *   <li>CP is the highest value of {@code P(t) / (1 + tau / t)} over the aerobic window
     *       (12 – 20 min), so the model curve touches the best effort there without going above it;</li>
     *   <li>tau is the highest value of {@code (P(t) / CP - 1) * t} over the anaerobic window
     *       (2 – 3:20 min), so the curve touches the best effort there too;</li>
     *   <li>both steps repeat until CP and tau stop changing.</li>
     * </ol>
     * The model is therefore a ceiling that touches your best efforts, not a line through their middle.
     *
     * @param bestPowers best average power (W) per duration in seconds; only {@link #ENVELOPE_SECONDS}
     *                   inside the two windows are looked at
     * @return the fit, or null when either window has no effort or the efforts do not give a positive
     *         CP and W'
     */
    public static Fit fit(Map<Integer, Double> bestPowers) {
        Map<Integer, Double> aerobic = window(bestPowers, AEROBIC_FROM_SECONDS, AEROBIC_TO_SECONDS);
        Map<Integer, Double> anaerobic = window(bestPowers, ANAEROBIC_FROM_SECONDS, ANAEROBIC_TO_SECONDS);
        if (aerobic.isEmpty() || anaerobic.isEmpty()) {
            return null;
        }
        double tau = 1;      // minutes
        double cp = 300;     // watts
        int cpSeconds = 0;
        int wPrimeSeconds = 0;
        int iteration = 0;
        while (iteration < MAX_ITERATIONS) {
            iteration++;
            double lastTau = tau;
            double lastCp = cp;

            cp = 0;
            for (Map.Entry<Integer, Double> effort : aerobic.entrySet()) {
                double candidate = effort.getValue() / (1 + tau / (effort.getKey() / 60.0));
                if (candidate > cp) {
                    cp = candidate;
                    cpSeconds = effort.getKey();
                }
            }
            if (!(cp > 0)) {
                return null;
            }

            double highest = Double.NEGATIVE_INFINITY;
            for (Map.Entry<Integer, Double> effort : anaerobic.entrySet()) {
                double candidate = (effort.getValue() / cp - 1) * (effort.getKey() / 60.0);
                if (candidate > highest) {
                    highest = candidate;
                    wPrimeSeconds = effort.getKey();
                }
            }
            if (!(highest > 0)) {
                return null; // no anaerobic effort is above CP, so the model does not fit these efforts
            }
            tau = Math.max(TAU_MIN_MINUTES, highest); // GoldenCheetah never lets tau go below 0.5 min
            if (Math.abs(tau - lastTau) < CONVERGED && Math.abs(cp - lastCp) < CONVERGED) {
                break;
            }
        }
        return new Fit(cp, cp * tau * 60, cpSeconds, wPrimeSeconds, iteration);
    }

    /** The positive best powers whose duration lies in [from, to]. */
    private static Map<Integer, Double> window(Map<Integer, Double> bestPowers, int from, int to) {
        Map<Integer, Double> window = new TreeMap<>();
        bestPowers.forEach((seconds, power) -> {
            if (seconds >= from && seconds <= to && power != null && Double.isFinite(power) && power > 0) {
                window.put(seconds, power);
            }
        });
        return window;
    }

    /**
     * Establishes PMax from the best one-second maximal power.
     *
     * @param oneSecondPower best average power over one second, in watts
     * @return PMax in watts
     */
    public double calcPMax(double oneSecondPower) {
        if (!Double.isFinite(oneSecondPower) || oneSecondPower <= 0) {
            throw new IllegalArgumentException(
                    "One-second power must be a finite, positive value.");
        }
        return oneSecondPower;
    }

    /**
     * Calculates W' from an average power sustained for a known duration.
     *
     * @param criticalPower critical power in watts
     * @param durationPower average power over the duration, in watts
     * @param durationSeconds duration of the effort, in seconds
     * @return W' in joules
     */
    public double calcWPrime(double criticalPower, double durationPower,
                             double durationSeconds) {
        if (!Double.isFinite(criticalPower) || !Double.isFinite(durationPower)
                || !Double.isFinite(durationSeconds)
                || criticalPower <= 0 || durationPower <= criticalPower
                || durationSeconds <= 0) {
            throw new IllegalArgumentException(
                    "Critical power and duration power must be finite, positive values, "
                            + "duration power must exceed critical power, "
                            + "and duration must be positive.");
        }
        return (durationPower - criticalPower) * durationSeconds;
    }

    /**
     * Calculates critical power from the best three-minute and twenty-minute
     * powers using the two-parameter work-capacity model.
     *
     * @param twenty best average power for twenty minutes, in watts
     * @param three best average power for three minutes, in watts
     * @param wprime retained for API compatibility; it is not needed when two
     *               maximal efforts are provided
     * @return critical power in watts
     */
    public double calcCP(double twenty, double three, int wprime) {
        if (!Double.isFinite(twenty) || !Double.isFinite(three)
                || twenty <= 0 || three <= 0 || three <= twenty) {
            throw new IllegalArgumentException(
                    "Twenty-minute power and three-minute power must be finite, positive values, "
                            + "and three-minute power must exceed twenty-minute power.");
        }

        // P = CP + W'/t, so two efforts give:
        // CP = (P20 * 1200 - P3 * 180) / (1200 - 180).
        double longSeconds = LONG_EFFORT_SECONDS;
        double shortSeconds = SHORT_EFFORT_SECONDS;
        return (twenty * longSeconds - three * shortSeconds) / (longSeconds - shortSeconds);
    }
}
