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
        [thresholdLabel(ride.threshold), ride.threshold ? ride.threshold.watts : null, "W"],
        ["Intensity factor", fixed(ride.intensityFactor, 2)],
        ["TSS", fixed(ride.tss)],
        ["Laps", ride.laps],
    ];
    el("ride-stats").innerHTML = rows.map(([label, value, unit]) =>
        `<div><dt>${label}</dt><dd>${value == null ? "–"
            : escapeHtml(value) + (unit ? ` <small>${unit}</small>` : "")}</dd></div>`).join("");
}

// ---------- The FTP / CP that IF and TSS are measured against ----------
// The server works it out per ride from the best efforts in the look-back (Athlete settings, 90 days
// by default) up to the ride, as FTP or CP following the zones setting; the head unit's FTP is the fallback.

/** Short label, e.g. "CP (90 d)" or "FTP (head unit)". */
function thresholdLabel(threshold) {
    if (!threshold) return "FTP / CP";
    if (threshold.source === "head unit") return "FTP (head unit)";
    return `${threshold.kind} (${threshold.days ? `${threshold.days} d` : "all rides"})`;
}

/** One sentence on what IF and TSS are measured against. */
function thresholdSentence(threshold) {
    if (!threshold) {
        return "IF and TSS need an FTP or CP: the rides before this one have no efforts to work one out from, "
            + "and the head unit stored no FTP.";
    }
    if (threshold.source === "head unit") {
        return `IF and TSS use the FTP from the head unit (${threshold.watts} W), as the rides before this one `
            + "have no efforts to work out your FTP/CP from.";
    }
    const name = threshold.kind === "CP" ? "Critical Power" : "FTP";
    const window = threshold.days ? `the ${threshold.days} days` : "all rides";
    return `IF and TSS use your ${name} of ${threshold.watts} W, from your best efforts in ${window} up to this ride.`;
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

// ---------- Tabs: Summary | Graphs | Laps ----------

const PANES = { summary: "pane-summary", graphs: "ride-charts", laps: "pane-laps" };
const PANE_LOADERS = { summary: () => loadSummary(), graphs: () => loadGraphs(), laps: () => loadLaps() };
const loadedPanes = new Set();

/** The tab in the address (#graphs, #laps); none = Summary, the default. */
function currentPane() {
    const name = location.hash.slice(1);
    return name in PANES && name !== "summary" ? name : "summary";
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
    history.replaceState(null, "", name === "summary" ? location.pathname + location.search : `#${name}`);
    for (const id of ["prev-ride", "next-ride"]) {
        const link = el(id);
        if (link.dataset.base) link.href = link.dataset.base + location.hash;
    }
    if (!loadedPanes.has(name)) {
        loadedPanes.add(name);
        PANE_LOADERS[name]();
    }
}

// ---------- Summary pane ----------

const shownValue = (value, digits = 0) => (value == null ? null : fixed(value, digits));
const kilojoules = (joules) => (joules == null ? null : fixed(joules / 1000, 1));

/** "51 / 49" from the left leg's share in percent. */
function balanceText(left) {
    return left == null ? null : `${Math.round(left)} / ${Math.round(100 - left)}`;
}

/**
 * The metric groups: title, then rows of [label, value or null, unit, edit], where edit (optional)
 * adds a way to change the value to the row's dd element.
 */
function summaryGroups(analysis) {
    const m = analysis.metrics;
    const t = analysis.time;
    const w = analysis.wPrime;
    const recorded = m.recordedDistanceKm == null ? "none" : `${fixed(m.recordedDistanceKm, 2)} km`;
    const groups = [
        ["Time", [
            ["Elapsed time", formatDuration(t.elapsedSeconds)],
            ["Riding time", formatDuration(t.ridingSeconds)],
            ["Time paused", formatDuration(t.pausedSeconds)],
            ["Distance", shownValue(m.distanceKm, 2), "km", (dd) => addDistanceEditor(dd, m)],
        ], m.distanceEdited ? `Distance typed in by you (recorded: ${recorded}); average speed uses it.` : null],
        ["Power", [
            ["Average power", shownValue(m.avgPower), "W"],
            ["Max power", shownValue(m.maxPower), "W"],
            ["Normalized power", shownValue(m.normalizedPower), "W"],
            ["Variability index", shownValue(m.variabilityIndex, 2)],
            ["Intensity factor", shownValue(m.intensityFactor, 2)],
            ["Training stress score", shownValue(m.tss)],
            ["Left / right balance", balanceText(m.leftBalance), "%"],
        ], thresholdSentence(analysis.threshold)],
        ["Heart rate", [
            ["Average heart rate", shownValue(m.avgHeartRate), "bpm"],
            ["Max heart rate", m.maxHeartRate, "bpm"],
            ["Min heart rate", m.minHeartRate, "bpm"],
        ]],
        ["Cadence", [
            ["Average cadence", shownValue(m.avgCadence), "rpm"],
            ["Max cadence", shownValue(m.maxCadence), "rpm"],
            ["Min cadence", shownValue(m.minCadence), "rpm"],
        ], "Min cadence counts only pedalling (20 rpm and up)."],
        ["Speed", [
            ["Average speed", shownValue(m.avgSpeedKmh, 1), "km/h"],
            ["Max speed", shownValue(m.maxSpeedKmh, 1), "km/h"],
        ]],
        ["Miscellaneous", [
            ["Calories", shownValue(m.calories), "kcal"],
            ["Elevation gain", shownValue(m.elevationGainM), "m"],
            ["Elevation loss", shownValue(m.elevationLossM), "m"],
            ["Efficiency factor", shownValue(m.efficiencyFactor, 2)],
            // This is based on the best 5-minute power and the athlete's weight, so it is not a direct measure of aerobic capacity.
            ["Aerobic capacity", shownValue(m.aerobicCapacity, 2), "ml/kg/min"],
        ]],
    ];
    if (w.available) {
        groups.push(["W′ (anaerobic work capacity)", [
            ["Critical Power", w.criticalPowerWatts, "W"],
            ["W′", kilojoules(w.wPrimeJoules), "kJ"],
            ["Deepest W′ depletion", shownValue(w.deepestDepletionPercent), "%"],
            ["Lowest W′ balance", kilojoules(w.lowestBalanceJoules), "kJ"],
            ["Work above CP", kilojoules(w.workAboveCpJoules), "kJ"],
        ], `CP and W′ from your best efforts in the ${w.basedOnDays ? `${w.basedOnDays} days` : "time"} up to this ride (${w.ridesUsed} rides).`]);
    } else {
        groups.push(["W′ (anaerobic work capacity)", [
            ["W′ depletion", null], ["W′ balance", null],
        ], w.reason]);
    }
    return groups;
}

function renderSummaryGroups(analysis) {
    const box = el("summary-groups");
    box.replaceChildren();
    for (const [title, rows, note] of summaryGroups(analysis)) {
        const card = document.createElement("section");
        card.className = "summary-group";
        const heading = document.createElement("h2");
        heading.textContent = title;
        const list = document.createElement("dl");
        for (const [label, value, unit, edit] of rows) {
            const dt = document.createElement("dt");
            dt.textContent = label;
            const dd = document.createElement("dd");
            if (value == null) {
                dd.textContent = "–";
                dd.classList.add("muted");
            } else {
                dd.textContent = value;
                if (unit) {
                    const small = document.createElement("small");
                    small.textContent = ` ${unit}`;
                    dd.append(small);
                }
            }
            if (edit) edit(dd);
            list.append(dt, dd);
        }
        if (note) {
            const p = document.createElement("div");
            p.className = "group-note";
            p.textContent = note;
            list.append(p);
        }
        card.append(heading, list);
        box.append(card);
    }
    box.append(notesCard(analysis.notes || ""));
}

// ---------- Typing in the distance (e.g. an indoor ride) ----------

/** A pencil button after the distance that turns the row into a small form. */
function addDistanceEditor(dd, metrics) {
    const button = document.createElement("button");
    button.type = "button";
    button.className = "edit-value";
    button.title = "Change the distance (e.g. for an indoor ride)";
    button.setAttribute("aria-label", "Change the distance");
    button.innerHTML = ICONS.edit;
    button.addEventListener("click", () => openDistanceForm(dd, metrics));
    dd.append(button);
}

function openDistanceForm(dd, metrics) {
    const shown = [...dd.childNodes];
    const form = document.createElement("form");
    form.className = "distance-form";
    const input = document.createElement("input");
    input.type = "number";
    input.min = "0";
    input.max = "2000";
    input.step = "0.01";
    input.required = true;
    input.setAttribute("aria-label", "Distance in km");
    input.value = metrics.distanceKm == null ? "" : String(Math.round(metrics.distanceKm * 100) / 100);
    const unit = document.createElement("small");
    unit.textContent = "km";
    const save = document.createElement("button");
    save.type = "submit";
    save.className = "primary";
    save.textContent = "Save";
    const cancel = document.createElement("button");
    cancel.type = "button";
    cancel.textContent = "Cancel";
    const error = document.createElement("div");
    error.className = "distance-error";
    error.setAttribute("role", "alert");
    form.append(input, unit, save, cancel);
    if (metrics.distanceEdited) {
        const reset = document.createElement("button");
        reset.type = "button";
        reset.textContent = "Use recorded";
        reset.title = metrics.recordedDistanceKm == null ? "Go back to no distance"
            : `Go back to the recorded ${fixed(metrics.recordedDistanceKm, 2)} km`;
        reset.addEventListener("click", () => submitDistance(""));
        form.append(reset);
    }
    form.append(error);

    const close = () => dd.replaceChildren(...shown);
    cancel.addEventListener("click", close);
    form.addEventListener("keydown", (event) => {
        if (event.key === "Escape") close();
    });
    form.addEventListener("submit", (event) => {
        event.preventDefault();
        submitDistance(input.value);
    });

    async function submitDistance(km) {
        for (const control of form.elements) control.disabled = true;
        error.textContent = "";
        try {
            const response = await fetch(apiUrl(`/api/activities/${encodeURIComponent(rideId)}/distance`, { km }), {
                method: "POST",
                headers: WRITE_HEADERS,
            });
            const result = await response.json().catch(() => ({}));
            if (!response.ok) throw new Error(result.error || `Server answered ${response.status}`);
            renderStats(result.ride);
            loadedPanes.delete("laps"); // its "Whole ride" row uses the distance too
            await saveNotes(); // don't let the reload below bring back older notes
            await loadSummary();
        } catch (err) {
            error.textContent = `Not saved: ${err.message}`;
            for (const control of form.elements) control.disabled = false;
        }
    }

    dd.replaceChildren(form);
    input.focus();
    input.select();
}

// ---------- Notes on the training ----------

const NOTES_SAVE_DELAY_MS = 800; // save this long after the last keystroke

const notesState = { saved: "", timer: null, saving: null };

/** The rider's own notes: a card twice as wide as the others, saved by itself while typing. */
function notesCard(text) {
    notesState.saved = text;
    const card = document.createElement("section");
    card.className = "summary-group summary-notes";
    const heading = document.createElement("h2");
    const title = document.createElement("label");
    title.htmlFor = "ride-notes";
    title.textContent = "Notes";
    const status = document.createElement("span");
    status.className = "notes-status";
    status.id = "notes-status";
    status.setAttribute("aria-live", "polite");
    heading.append(title, status);
    const area = document.createElement("textarea");
    area.id = "ride-notes";
    area.maxLength = 20000;
    area.placeholder = "How did it feel? Weather, legs, sleep, what went well…";
    area.value = text;
    area.addEventListener("input", () => {
        setNotesStatus("");
        clearTimeout(notesState.timer);
        notesState.timer = setTimeout(saveNotes, NOTES_SAVE_DELAY_MS);
    });
    area.addEventListener("blur", saveNotes);
    card.append(heading, area);
    return card;
}

function setNotesStatus(text, isError = false) {
    const status = el("notes-status");
    if (!status) return;
    status.textContent = text;
    status.classList.toggle("error", isError);
}

/** Sends the notes when they differ from what is saved; {@code keepalive} lets it finish while the page closes. */
async function saveNotes({ keepalive = false } = {}) {
    clearTimeout(notesState.timer);
    const area = el("ride-notes");
    if (!area || area.value === notesState.saved) return;
    if (notesState.saving) await notesState.saving.catch(() => {}); // one save at a time, in order
    const text = area.value;
    if (text === notesState.saved) return;
    setNotesStatus("Saving…");
    notesState.saving = fetch(apiUrl(`/api/activities/${encodeURIComponent(rideId)}/notes`), {
        method: "POST",
        headers: { ...WRITE_HEADERS, "Content-Type": "text/plain; charset=utf-8" },
        body: text,
        keepalive,
    }).then(async (response) => {
        const result = await response.json().catch(() => ({}));
        if (!response.ok) throw new Error(result.error || `Server answered ${response.status}`);
        notesState.saved = text;
        if (area.value === text) setNotesStatus("Saved");
    });
    try {
        await notesState.saving;
    } catch (error) {
        setNotesStatus(`Not saved: ${error.message}`, true);
    }
}

// Save what was typed in the last moment before leaving the page.
window.addEventListener("pagehide", () => saveNotes({ keepalive: true }));

function renderBestPerLap(best) {
    const panel = el("best-panel");
    panel.hidden = best.durations.length === 0;
    if (panel.hidden) return;
    const table = el("best-table");
    table.replaceChildren();
    const head = table.createTHead().insertRow();
    const corner = document.createElement("th");
    corner.textContent = "Duration";
    head.append(corner);
    for (const column of best.columns) {
        const th = document.createElement("th");
        th.textContent = column.label;
        head.append(th);
    }
    const body = table.createTBody();
    for (const seconds of best.durations) {
        const row = body.insertRow();
        row.insertCell().textContent = seconds < 60 ? `${seconds} s` : seconds < 3600 ? `${seconds / 60} min` : `${seconds / 3600} h`;
        for (const column of best.columns) {
            const cell = row.insertCell();
            const watts = column.watts[String(seconds)];
            cell.textContent = watts == null ? "–" : `${fixed(watts)} W`;
            if (watts == null) cell.classList.add("muted");
        }
    }
}

let summaryData = null;

function drawWPrimeGraph() {
    const w = summaryData && summaryData.wPrime;
    el("wbal-panel").hidden = !(w && w.available);
    if (el("wbal-panel").hidden) return;
    el("wbal-note").textContent = `How much of your W′ (${fixed(w.wPrimeJoules / 1000, 1)} kJ) was left through the ride, `
        + `with CP ${w.criticalPowerWatts} W. Below 0 means efforts went beyond what your best efforts so far predict.`;
    renderCombinedChart(el("wbal-chart"), w.graph, ["wbal"]);
}

async function loadSummary() {
    el("summary-status").textContent = "Loading summary…";
    try {
        // The W′ graph is drawn at the pane's width, so ask for that many points.
        const points = combinedPlotWidth(el("pane-summary")) - 40;
        summaryData = await apiGet(`/api/activities/${encodeURIComponent(rideId)}/analysis`, { points });
        el("summary-status").textContent = "";
        renderSummaryGroups(summaryData);
        drawWPrimeGraph();
        renderBestPerLap(summaryData.bestPower);
    } catch (error) {
        el("summary-status").textContent = `Could not load the summary: ${error.message}`;
        loadedPanes.delete("summary"); // try again next time the tab is opened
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
    ["L / R", "%", (r) => balanceText(r.leftBalance)],
    ["Avg HR", "bpm", (r) => fixed(r.avgHeartRate), true],
    ["Max HR", "bpm", (r) => r.maxHeartRate],
    ["Min HR", "bpm", (r) => r.minHeartRate],
    ["Avg cadence", "rpm", (r) => fixed(r.avgCadence), true],
    ["Max cadence", "rpm", (r) => fixed(r.maxCadence)],
    ["Min cadence", "rpm", (r) => fixed(r.minCadence)],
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
    notes.push(thresholdSentence(data.threshold));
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

// After new settings (e.g. another training folder), fetch the ride and its neighbours again.
setupAthleteMenu(() => loadRide());

let resizeTimer;
window.addEventListener("resize", () => {
    clearTimeout(resizeTimer);
    // A new width needs a matching number of points; a hidden graph pane is redrawn when shown.
    resizeTimer = setTimeout(() => {
        if (!el("ride-charts").hidden) loadGraphs(); else loadedPanes.delete("graphs");
        if (!el("pane-summary").hidden) drawWPrimeGraph();
        if (!el("pane-laps").hidden && lapState.data) {
            loadLapGraph(lapState.data.laps.find((l) => l.number === lapState.selected) || null);
        }
    }, 200);
});

document.addEventListener("keydown", (event) => {
    // Arrow keys move the cursor while typing (notes, distance), so only switch rides outside text fields.
    if (event.target.closest("input, textarea, select, [contenteditable]")) return;
    if (event.altKey || event.ctrlKey || event.metaKey || event.shiftKey) return;
    const target = { ArrowLeft: "prev-ride", ArrowRight: "next-ride" }[event.key];
    if (target && el(target).href) location.href = el(target).href;
});

init();
