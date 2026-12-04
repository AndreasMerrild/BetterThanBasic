"use strict";

// Ride page: one training's numbers and graphs. Opened as ride.html?id=<ride id>.
// The server provides the ride's summary, its neighbours and the ready-to-draw graph data.

const rideId = new URLSearchParams(location.search).get("id");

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
        ["FTP (head unit)", ride.ftp, "W"],
        ["Intensity factor", fixed(ride.intensityFactor, 2)],
        ["TSS", fixed(ride.tss)],
        ["Laps", ride.laps],
    ];
    el("ride-stats").innerHTML = rows.map(([label, value, unit]) =>
        `<div><dt>${label}</dt><dd>${value == null ? "–"
            : escapeHtml(value) + (unit ? ` <small>${unit}</small>` : "")}</dd></div>`).join("");
}

/** Points a previous/next button at a neighbouring training, or disables it at either end. */
function linkNeighbour(elementId, neighbourId) {
    const link = el(elementId);
    if (neighbourId != null) {
        link.dataset.base = rideUrl(neighbourId);
        link.href = link.dataset.base + location.hash; // stay on the same tab
        link.classList.remove("disabled");
    } else {
        delete link.dataset.base;
        link.removeAttribute("href");
        link.classList.add("disabled");
    }
}

// ---------- Tabs: Graphs | Laps ----------

const PANES = { graphs: "ride-charts", laps: "pane-laps" };
const loadedPanes = new Set();

function currentPane() {
    return location.hash === "#laps" ? "laps" : "graphs";
}

/** Shows one pane, loads its data the first time, and keeps Previous/Next on the same tab. */
function showPane(name) {
    for (const [pane, id] of Object.entries(PANES)) {
        const selected = pane === name;
        el(id).hidden = !selected;
        const tab = el(`tab-${pane}`);
        tab.setAttribute("aria-selected", String(selected));
        tab.tabIndex = selected ? 0 : -1;
    }
    history.replaceState(null, "", name === "graphs" ? location.pathname + location.search : "#laps");
    for (const id of ["prev-ride", "next-ride"]) {
        const link = el(id);
        if (link.dataset.base) link.href = link.dataset.base + location.hash;
    }
    if (!loadedPanes.has(name)) {
        loadedPanes.add(name);
        if (name === "graphs") loadGraphs(); else loadLaps();
    }
}

// ---------- Laps pane ----------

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
    ["Avg HR", "bpm", (r) => fixed(r.avgHeartRate), true],
    ["Max HR", "bpm", (r) => r.maxHeartRate],
    ["Avg cadence", "rpm", (r) => fixed(r.avgCadence), true],
    ["Max cadence", "rpm", (r) => fixed(r.maxCadence)],
];

function lapRow(section, label, values) {
    const tr = section.insertRow();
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
    data.laps.forEach((lap) => lapRow(body, `Lap ${lap.number}`, lap));
    lapRow(table.createTFoot(), "Whole ride", data.total);

    const notes = [];
    if (data.laps.length === 0) notes.push("This ride has no laps recorded, so only the whole ride is shown.");
    notes.push(data.ftp
        ? `IF and TSS use the FTP from the head unit (${data.ftp} W).`
        : "IF and TSS need an FTP from the head unit, which this ride doesn't have.");
    el("laps-note").textContent = notes.join(" ");
}

async function loadLaps() {
    el("laps-note").textContent = "Loading laps…";
    try {
        renderLaps(await apiGet(`/api/activities/${encodeURIComponent(rideId)}/laps`));
    } catch (error) {
        el("laps-note").textContent = `Could not load laps: ${error.message}`;
        loadedPanes.delete("laps"); // try again next time the tab is opened
    }
}

/** Fetches the ride's summary and neighbours, and fills in everything but the graphs. */
async function loadRide() {
    const { ride, previousId, nextId } = await apiGet(`/api/activities/${encodeURIComponent(rideId)}`);
    const start = new Date(ride.start);
    document.title = `BetterThanBasic · Ride ${dayKey(start)}`;
    el("ride-title").textContent = `Ride · ${timeOfDay.format(start)} · ${longDate.format(start)}`;
    el("ride-sub").textContent = ride.device || "";
    el("back").href = calendarUrl(start);
    el("calendar-link").href = calendarUrl(start);
    linkNeighbour("prev-ride", previousId);
    linkNeighbour("next-ride", nextId);
    renderStats(ride);
}

let graphRequest = 0;

/** Asks the server for graph data with one point per pixel of the available width, then draws it. */
async function loadGraphs() {
    const container = el("ride-charts");
    const request = ++graphRequest;
    if (!container.querySelector("svg")) container.textContent = "Loading graphs…";
    try {
        const graph = await apiGet(`/api/activities/${encodeURIComponent(rideId)}/graph`, { points: chartPlotWidth(container) });
        if (request === graphRequest) renderRideCharts(container, graph);
    } catch (error) {
        if (request === graphRequest) container.textContent = `Could not load graphs: ${error.message}`;
    }
}

async function init() {
    try {
        await loadRide();
    } catch (error) {
        el("ride-title").textContent = error.message === "No such training" ? "Training not found"
            : `Could not load the training: ${error.message}`;
        return;
    }
    showPane(currentPane());
}

for (const tab of document.querySelectorAll(".ride-tabs [role=tab]")) {
    tab.addEventListener("click", () => showPane(tab.dataset.pane));
}

// After uploading, fetch the neighbours again so Previous/Next include the new rides.
setupAthleteMenu(() => loadRide());

let resizeTimer;
window.addEventListener("resize", () => {
    clearTimeout(resizeTimer);
    // A new width needs a matching number of points; a hidden graph pane is redrawn when shown.
    resizeTimer = setTimeout(() => {
        if (!el("ride-charts").hidden) loadGraphs(); else loadedPanes.delete("graphs");
    }, 200);
});

document.addEventListener("keydown", (event) => {
    const target = { ArrowLeft: "prev-ride", ArrowRight: "next-ride" }[event.key];
    if (target && el(target).href) location.href = el(target).href;
});

init();
