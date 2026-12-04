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
    notes.push(data.ftp
        ? `IF and TSS use the FTP from the head unit (${data.ftp} W).`
        : "IF and TSS need an FTP from the head unit, which this ride doesn't have.");
    el("laps-note").textContent = notes.join(" ");
}

async function loadLaps() {
    el("laps-note").textContent = "Loading laps…";
    try {
        lapState.data = await apiGet(`/api/activities/${encodeURIComponent(rideId)}/laps`);
        renderLaps(lapState.data);
        selectLap(null); // start with the whole ride in the graph
    } catch (error) {
        el("laps-note").textContent = `Could not load laps: ${error.message}`;
        loadedPanes.delete("laps"); // try again next time the tab is opened
    }
}

// ---------- One graph under the lap table ----------

const METRICS_STORAGE_KEY = "betterthanbasic.lapGraphMetrics";

const lapState = {
    data: null,       // the /laps answer
    selected: null,   // selected lap number, null = whole ride
    graph: null,      // the latest graph data from the server
    request: 0,       // so a slow answer for an earlier selection is ignored
    metrics: new Set(JSON.parse(localStorage.getItem(METRICS_STORAGE_KEY) || '["power","hr"]')),
};

/** Shows a lap (or the whole ride, {@code lapNumber} null) in the graph and marks its row. */
function selectLap(lapNumber) {
    lapState.selected = lapNumber;
    for (const row of el("laps-table").querySelectorAll("tr[data-lap]")) {
        const selected = row.dataset.lap === (lapNumber == null ? "" : String(lapNumber));
        row.classList.toggle("selected", selected);
        row.setAttribute("aria-selected", String(selected));
    }
    const lap = lapNumber == null ? null : lapState.data.laps.find((l) => l.number === lapNumber);
    el("lap-graph-title").textContent = lap
        ? `Lap ${lap.number} · ${formatClock(lap.startSeconds)} – ${formatClock(lap.startSeconds + lap.durationSeconds)}`
        : "Whole ride";
    el("lap-graph-reset").hidden = !lap;
    loadLapGraph(lap);
}

async function loadLapGraph(lap) {
    const container = el("combined-chart");
    const request = ++lapState.request;
    container.textContent = "Loading graph…";
    const params = { points: combinedPlotWidth(container) };
    if (lap) {
        params.from = lap.startSeconds.toFixed(3);
        params.to = (lap.startSeconds + lap.durationSeconds).toFixed(3);
    }
    try {
        const graph = await apiGet(`/api/activities/${encodeURIComponent(rideId)}/graph`, params);
        if (request !== lapState.request) return;
        lapState.graph = graph;
        renderMetricToggles(graph);
        drawLapGraph();
    } catch (error) {
        if (request === lapState.request) container.textContent = `Could not load the graph: ${error.message}`;
    }
}

/** One switch per measure the ride has, with that part's average and maximum. */
function renderMetricToggles(graph) {
    const box = el("metric-toggles");
    box.replaceChildren();
    for (const series of graph.series) {
        const style = SERIES_STYLE[series.key];
        const on = lapState.metrics.has(series.key);
        const label = document.createElement("label");
        label.className = "metric-toggle" + (on ? "" : " off");
        const input = document.createElement("input");
        input.type = "checkbox";
        input.checked = on;
        input.addEventListener("change", () => {
            if (input.checked) lapState.metrics.add(series.key); else lapState.metrics.delete(series.key);
            localStorage.setItem(METRICS_STORAGE_KEY, JSON.stringify([...lapState.metrics]));
            label.classList.toggle("off", !input.checked);
            drawLapGraph();
        });
        const swatch = document.createElement("span");
        swatch.className = "swatch";
        swatch.style.background = style.color;
        const name = document.createElement("span");
        name.textContent = style.label;
        const stats = document.createElement("small");
        stats.textContent = `avg ${fixed(series.average, series.digits)} · max ${fixed(series.max, series.digits)} ${series.unit}`;
        label.append(input, swatch, name, stats);
        box.append(label);
    }
}

function drawLapGraph() {
    const graph = lapState.graph;
    if (!graph) return;
    const keys = graph.series.map((s) => s.key).filter((key) => lapState.metrics.has(key));
    el("lap-graph-hint").textContent = keys.length > 1
        ? "Each line has its own scale – hover the graph to read the values." : "";
    renderCombinedChart(el("combined-chart"), graph, keys);
}

el("lap-graph-reset").addEventListener("click", () => selectLap(null));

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
        if (!el("pane-laps").hidden && lapState.data) {
            loadLapGraph(lapState.data.laps.find((l) => l.number === lapState.selected) || null);
        }
    }, 200);
});

document.addEventListener("keydown", (event) => {
    const target = { ArrowLeft: "prev-ride", ArrowRight: "next-ride" }[event.key];
    if (target && el(target).href) location.href = el(target).href;
});

init();
