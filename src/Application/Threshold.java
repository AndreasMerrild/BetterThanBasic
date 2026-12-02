package Application;

import java.util.Locale;

/** Which threshold a feature uses: Critical Power or Functional Threshold Power. */
public enum Threshold {
    FTP, CP;

    /** Reads "FTP" or "CP" (any case); null for anything else. */
    public static Threshold parse(String text) {
        if (text == null) {
            return null;
        }
        return switch (text.trim().toUpperCase(Locale.ROOT)) {
            case "FTP" -> FTP;
            case "CP" -> CP;
            default -> null;
        };
    }
}
