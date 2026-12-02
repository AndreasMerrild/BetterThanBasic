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

    /** Sweet spot: the band just below threshold, as a share of FTP (or CP). */
    public static final double SWEET_SPOT_FROM = 0.88;
    public static final double SWEET_SPOT_TO = 0.94;

    /**
     * One training zone: its number (0 for the sweet spot), name and power range as a share of
     * the threshold and in watts. The top zone has no real upper limit; its {@code toWatts} is a cap.
     */
    public record Zone(int number, String name, double fromShare, double toShare, double fromWatts, double toWatts,
                       boolean openEnded) {
        /** "Zone 3(Tempo)", as the console app prints it. */
        public String label() {
            return "Zone " + number + "(" + name + ")";
        }
    }

    private static Zone zone(int number, String name, double threshold, double from, double to) {
        return new Zone(number, name, from, to, threshold * from, threshold * to, false);
    }

    /** The sweet spot band for this FTP (or CP). */
    public static Zone sweetSpot(double threshold) {
        return new Zone(0, "Sweet spot", SWEET_SPOT_FROM, SWEET_SPOT_TO,
                threshold * SWEET_SPOT_FROM, threshold * SWEET_SPOT_TO, false);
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
            IO.println(String.format("%s: %.2f - %.2f", zone.label(), zone.fromWatts(), zone.toWatts()));
        }
    }

    /**
     * The seven training zones for this FTP (or CP: the same shares of the threshold), using
     * Andrew Coggan's power levels.
     */
    public static Zone[] zones(double ftp) {
        return new Zone[]{
                zone(1, "Recovery", ftp, 0.00, 0.55),
                zone(2, "Endurance", ftp, 0.56, 0.75),
                zone(3, "Tempo", ftp, 0.76, 0.90),
                zone(4, "Threshold", ftp, 0.91, 1.05),
                zone(5, "VO2max", ftp, 1.06, 1.20),
                zone(6, "Anaerobic", ftp, 1.21, 1.50),
                new Zone(7, "Sprint", 1.51, 7.00, ftp * 1.51, Math.min(ftp * 7.00, MAX_SPRINT_POWER), true),
        };
    }
}
