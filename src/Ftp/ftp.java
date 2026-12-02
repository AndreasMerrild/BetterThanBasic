package Ftp;

/**
 * Functional Threshold Power: worked out as 95% of the best 20-minute power, plus the seven
 * training zones based on it.
 */
public class ftp {
    /** FTP = this share of the best 20-minute power (the usual rule of thumb). */
    public static final double FTP_FACTOR = 0.95;
    /** Length of the effort FTP is estimated from. */
    public static final int TEST_SECONDS = 20 * 60;
    /** Highest 20-minute power accepted as realistic. */
    private static final double MAX_REALISTIC_POWER = 650;
    /** Upper limit of the sprint zone. */
    private static final double MAX_SPRINT_POWER = 2000;

    /** One training zone: its name and power range in watts. */
    public record Zone(String name, double fromWatts, double toWatts) {
    }

    public String User;
    public Double weigth;

    public ftp(String user, Double weight) {
        User = user;
        weigth = weight;
    }

    public void setWeight(double weight) {
        weigth = weight;
    }

    public double getWeight() {
        return weigth;
    }

    public void setUser(String user) {
        User = user;
    }

    public String getUser() {
        return User;
    }

    /** FTP from a best 20-minute power, without any checks. */
    public static double estimate(double twentyMinutePower) {
        return twentyMinutePower * FTP_FACTOR;
    }

    /** Whether a 20-minute power is possible for a human (0 – 650 W). */
    public static boolean isRealistic(double twentyMinutePower) {
        return twentyMinutePower >= 0 && twentyMinutePower <= MAX_REALISTIC_POWER;
    }

    /**
     * Prints and returns the FTP and zones for a 20-minute test power, or prints a warning and
     * returns 0 when that power is not realistic.
     */
    public double ftpCalc(double twentyMinutePower) {
        if (!isRealistic(twentyMinutePower)) {
            System.out.println("The specified power is not realistic:");
            return 0.00;
        }
        double ftp = estimate(twentyMinutePower);
        printFtp(ftp);
        printFTPZone(ftp);
        return ftp;
    }

    /** Prints the FTP, and the FTP per kg when a weight is set. */
    public void printFtp(double ftp) {
        IO.println("The FTP of for " + User + " is " + ftp);
        if (weigth != null && weigth > 0) {
            IO.println("The FTP to Weigth ratio is " + ftp / weigth);
        }
    }

    /** Prints the seven training zones for this FTP. */
    public void printFTPZone(double ftp) {
        for (Zone zone : zones(ftp)) {
            IO.println(String.format("%s: %.2f - %.2f", zone.name(), zone.fromWatts(), zone.toWatts()));
        }
    }

    /** The seven training zones for this FTP. */
    public static Zone[] zones(double ftp) {
        return new Zone[]{
                new Zone("Zone 1(Rest)", ftp * 0.00, ftp * 0.75),
                new Zone("Zone 2(Endurance)", ftp * 0.76, ftp * 0.90),
                new Zone("Zone 3(Tempo)", ftp * 0.91, ftp * 1.05),
                new Zone("Zone 4(Threshold)", ftp * 1.06, ftp * 1.20),
                new Zone("Zone 5(VO2max)", ftp * 1.21, ftp * 1.50),
                new Zone("Zone 6(Anaerobic)", ftp * 1.51, ftp * 2.00),
                new Zone("Zone 7(Sprint)", ftp * 2.01, Math.min(ftp * 7.00, MAX_SPRINT_POWER)),
        };
    }
}
