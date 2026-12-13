"use strict";

// The Laps pane: a table with one row per lap and the whole ride. Clicking a row shows that lap
// in the graph below (LapGraph/).

/** The lap table's columns: heading, unit, how to show a row's value, and whether a column group starts. */
const LAP_COLUMNS = [
    ["Start", "", (r) => (r.startSeconds == null ? "–" : formatClock(r.startSeconds))],
    ["Time", "", (r) => formatDuration(r.durationSeconds)],
    ["Distance", "km", (r) => fixed(r.distanceKm, 2)],
    ["Avg speed", "km/h", (r) => fixed(r.avgSpeedKmh, 1)],
    ["Max speed", "km/h", (r) => fixed(r.maxSpeedKmh, 1)],
    ["Avg power", "W", (r) => fixed(r.avgPower), true],
    ["NP", "W", (r) => fixed(r.normalizedPower)],
    ["Max power", "W", (r) => fixed(r.maxPower)],
    ["IF", "", (r) => fixed(r.intensityFactor, 2)],
    ["TSS", "", (r) => fixed(r.tss)],
    ["L / R", "%", (r) => balanceText(r.leftBalance)],
    ["Avg HR", "bpm", (r) => fixed(r.avgHeartRate), true],
    ["Max HR", "bpm", (r) => r.maxHeartRate],
    ["Min HR", "bpm", (r) => r.minHeartRate],
    ["Avg cadence", "rpm", (r) => fixed(r.avgCadence), true],
    ["Max cadence", "rpm", (r) => fixed(r.maxCadence)],
    ["Min cadence", "rpm", (r) => fixed(r.minCadence)],
];

const lapState = {
    data: null,       // the /laps answer
    selected: null,   // selected lap number, null = whole ride
};

/** The selected lap of the /laps answer, or null for the whole ride. */
function selectedLap() {
    if (lapState.selected == null || !lapState.data) return null;
    return lapState.data.laps.find((l) => l.number === lapState.selected) || null;
}

/** A table row; clicking it (or Enter/Space) shows that lap in the graph, {@code lapNumber} null = whole ride. */
function lapRow(section, label, values, lapNumber) {
    const tr = section.insertRow();
    tr.dataset.lap = lapNumber == null ? "" : String(lapNumber);
    tr.tabIndex = 0;
    tr.title = lapNumber == null ? "Show the whole ride in the graph" : `Show ${label} in the graph (click again for the whole ride)`;
    tr.addEventListener("click", () => selectLap(lapNumber === lapState.selected ? null : lapNumber));
    tr.addEventListener("keydown", (event) => {
        if (event.key === "Enter" || event.key === " ") {
            event.preventDefault();
            tr.click();
        }
    });
    tr.insertCell().textContent = label;
    LAP_COLUMNS.forEach(([, , show, groupStart]) => {
        const cell = tr.insertCell();
        const value = show(values);
        cell.textContent = value == null ? "–" : value;
        if (value == null) cell.classList.add("muted");
        if (groupStart) cell.classList.add("group-start");
    });
}

function renderLaps(data) {
    const table = el("laps-table");
    table.replaceChildren();
    const head = table.createTHead().insertRow();
    const first = document.createElement("th");
    first.textContent = "Lap";
    head.append(first);
    for (const [heading, unit, , groupStart] of LAP_COLUMNS) {
        const th = document.createElement("th");
        th.textContent = heading;
        if (unit) {
            const small = document.createElement("small");
            small.textContent = ` ${unit}`;
            th.append(small);
        }
        if (groupStart) th.classList.add("group-start");
        head.append(th);
    }
    const body = table.createTBody();
    data.laps.forEach((lap) => lapRow(body, `Lap ${lap.number}`, lap, lap.number));
    lapRow(table.createTFoot(), "Whole ride", data.total, null);

    const notes = [];
    if (data.laps.length === 0) notes.push("This ride has no laps recorded, so only the whole ride is shown.");
    notes.push(thresholdSentence(data.threshold));
    el("laps-note").textContent = notes.join(" ");
}

/** Selects a lap (or the whole ride, {@code lapNumber} null): marks its row and shows it in the graph. */
function selectLap(lapNumber) {
    lapState.selected = lapNumber;
    for (const row of el("laps-table").querySelectorAll("tr[data-lap]")) {
        const selected = row.dataset.lap === (lapNumber == null ? "" : String(lapNumber));
        row.classList.toggle("selected", selected);
        row.setAttribute("aria-selected", String(selected));
    }
    showLapInGraph(selectedLap());
}

async function loadLaps() {
    el("laps-note").textContent = "Loading laps…";
    try {
        lapState.data = await apiGet(rideApiPath("/laps"));
        renderLaps(lapState.data);
        selectLap(null); // start with the whole ride in the graph
    } catch (error) {
        el("laps-note").textContent = `Could not load laps: ${error.message}`;
        forgetPane("laps"); // try again next time the tab is opened
    }
}

// The graph's "Show whole ride" button clears the selection.
el("lap-graph-reset").addEventListener("click", () => selectLap(null));

registerPane("laps", {
    elementId: "pane-laps",
    load: loadLaps,
    // A new width needs a matching number of points in the graph.
    onResize: (visible) => visible && lapState.data && loadLapGraph(selectedLap()),
});
