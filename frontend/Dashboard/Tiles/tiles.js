"use strict";

// The summary tiles at the top of the dashboard: rides, time, distance, TSS and FTP or CP.

function renderTiles(view) {
    const totals = view.totals;
    const tiles = [
        ["Rides", wholeNumber.format(totals.rides), totals.ridesWithPower < totals.rides ? `${totals.ridesWithPower} with power` : ""],
        ["Riding time", formatDuration(totals.durationSeconds) || "0m:00s", ""],
        ["Distance", wholeNumber.format(totals.distanceKm), "km"],
        ["TSS", totals.tss == null ? "–" : wholeNumber.format(totals.tss), ""],
        thresholdTile(view.threshold, view.thresholdWindow),
    ];
    el("tiles").replaceChildren(...tiles.map(([label, value, note]) => {
        const tile = document.createElement("div");
        tile.className = "tile";
        const name = document.createElement("div");
        name.className = "tile-label";
        name.textContent = label;
        const number = document.createElement("div");
        number.className = "tile-value";
        number.textContent = value;
        const small = document.createElement("div");
        small.className = "tile-note";
        small.textContent = note;
        tile.append(name, number, small);
        return tile;
    }));
}

/** A window [from, to] in seconds as minutes: [120, 200] → "2–3:20". */
function windowMinutes([from, to]) {
    const minutes = (seconds) => (seconds % 60 ? `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, "0")}` : `${seconds / 60}`);
    return `${minutes(from)}–${minutes(to)}`;
}

/** [label, value, note] for the FTP or Critical Power tile, whichever the athlete settings choose. */
function thresholdTile(threshold, thresholdWindow) {
    const value = threshold.available ? wholeNumber.format(threshold.watts) : "–";
    const span = windowText(thresholdWindow);
    if (threshold.kind === "CP") {
        // GoldenCheetah's envelope fit: the curve touches the best effort in each window.
        const windows = `${windowMinutes(threshold.anaerobicWindow)} + ${windowMinutes(threshold.aerobicWindow)} min`;
        const note = threshold.available
            ? `W · W′ ${(threshold.wPrimeJoules / 1000).toFixed(1)} kJ · envelope of best ${windows}, ${span}`
            : `needs efforts of ${windows} in the ${span}`;
        return ["Critical Power", value, note];
    }
    const note = threshold.available
        ? `W · ${Math.round(threshold.factor * 100)}% of best ${formatDurationLabel(threshold.fromSeconds)}, ${span}`
        : `needs a ${formatDurationLabel(threshold.fromSeconds)} effort in the ${span}`;
    return ["Estimated FTP", value, note];
}
