"use strict";

// The row of stat tiles at the top of the ride page, above the tabs.

/** Fills the tiles from a ride summary (the "ride" of /api/activities/{id}). */
function renderStats(ride) {
    const rows = [
        ["Duration", formatDuration(ride.durationSeconds)],
        ["Distance", ride.distanceKm > 0 ? fixed(ride.distanceKm, 2) : null, "km"],
        ["Avg speed", ride.avgSpeedKmh > 0 ? fixed(ride.avgSpeedKmh, 1) : null, "km/h"],
        ["Avg power", fixed(ride.avgPower), "W"],
        ["Normalized power", fixed(ride.normalizedPower), "W"],
        ["Avg heart rate", fixed(ride.avgHeartRate), "bpm"],
        ["Max heart rate", ride.maxHeartRate, "bpm"],
        ["Avg cadence", fixed(ride.avgCadence), "rpm"],
        [thresholdLabel(ride.threshold), ride.threshold ? ride.threshold.watts : null, "W"],
        ["Intensity factor", fixed(ride.intensityFactor, 2)],
        ["TSS", fixed(ride.tss)],
        ["Laps", ride.laps],
    ];
    el("ride-stats").innerHTML = rows.map(([label, value, unit]) =>
        `<div><dt title="${escapeHtml(label)}">${label}</dt><dd>${value == null ? "–"
            : escapeHtml(value) + (unit ? ` <small>${unit}</small>` : "")}</dd></div>`).join("");
}
