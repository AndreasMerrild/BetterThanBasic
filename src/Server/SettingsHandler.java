package Server;

import Application.Threshold;
import Athlete.Athlete;
import Athlete.AthleteSettings;
import Athlete.Athletes;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;

/**
 * {@code GET /api/athletes/settings?athlete=} returns that athlete's settings;
 * {@code POST /api/athletes/settings?athlete=&weightKg=&dashboardThreshold=FTP|CP&zonesThreshold=FTP|CP&thresholdDays=42|90|180|365|0&dataDirectory=}
 * saves them (an empty {@code weightKg} or {@code dataDirectory} clears it; a left-out value keeps the
 * current one). {@code dataDirectory} is the folder the athlete's training files are read from.
 */
final class SettingsHandler implements HttpHandler {
    private final Athletes athletes;

    SettingsHandler(Athletes athletes) {
        this.athletes = athletes;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        boolean get = Http.isGet(exchange);
        if (!get && !Http.allowedToWrite(exchange)) {
            return;
        }
        Athlete athlete = Http.athlete(exchange, athletes);
        if (athlete == null) {
            return;
        }
        if (!get && !save(exchange, athlete)) {
            return;
        }
        Http.sendJson(exchange, 200, athlete.settings().toMap());
    }

    /** Saves the settings in the request; answers 400 and returns false when one does not make sense. */
    private boolean save(HttpExchange exchange, Athlete athlete) throws IOException {
        String weightText = Http.query(exchange, "weightKg");
        String dashboardText = Http.query(exchange, "dashboardThreshold");
        String zonesText = Http.query(exchange, "zonesThreshold");
        Threshold dashboard = Threshold.parse(dashboardText);
        Threshold zones = Threshold.parse(zonesText);
        if ((dashboardText != null && dashboard == null) || (zonesText != null && zones == null)) {
            Http.sendError(exchange, 400, "Thresholds must be FTP or CP");
            return false;
        }
        try {
            AthleteSettings settings = athlete.settings().with(dashboard, zones);
            if (weightText != null) {
                settings = settings.withWeight(AthleteSettings.parseWeight(weightText));
            }
            String daysText = Http.query(exchange, "thresholdDays");
            if (daysText != null) {
                settings = settings.withThresholdDays(AthleteSettings.parseThresholdDays(daysText));
            }
            String directoryText = Http.query(exchange, "dataDirectory");
            if (directoryText != null) {
                settings = settings.withDataDirectory(AthleteSettings.parseDataDirectory(directoryText));
            }
            athlete.saveSettings(settings);
            return true;
        } catch (NumberFormatException exception) {
            Http.sendError(exchange, 400, "Weight must be a number in kg");
        } catch (IllegalArgumentException exception) {
            Http.sendError(exchange, 400, exception.getMessage());
        }
        return false;
    }
}
