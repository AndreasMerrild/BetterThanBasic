"use strict";

// The graph under the lap table: the selected lap (or the whole ride), with a switch per measure.
// Which lap is selected is kept by laps.js; this only draws what it is given.

const METRICS_STORAGE_KEY = "betterthanbasic.lapGraphMetrics";

const lapGraphState = {
    graph: null,   // the latest graph data from the server
    request: 0,    // so a slow answer for an earlier selection is ignored
    metrics: new Set(JSON.parse(localStorage.getItem(METRICS_STORAGE_KEY) || '["power","hr"]')),
};

/** Shows {@code lap} (an entry of the /laps answer; null = the whole ride) in the graph. */
function showLapInGraph(lap) {
    el("lap-graph-title").textContent = lap
        ? `Lap ${lap.number} · ${formatClock(lap.startSeconds)} – ${formatClock(lap.startSeconds + lap.durationSeconds)}`
        : "Whole ride";
    el("lap-graph-reset").hidden = !lap;
    loadLapGraph(lap);
}

/** Fetches the graph data for {@code lap} at the graph's width, then draws it. */
async function loadLapGraph(lap) {
    const container = el("combined-chart");
    const request = ++lapGraphState.request;
    container.textContent = "Loading graph…";
    const params = { points: combinedPlotWidth(container) };
    if (lap) {
        params.from = lap.startSeconds.toFixed(3);
        params.to = (lap.startSeconds + lap.durationSeconds).toFixed(3);
    }
    try {
        const graph = await apiGet(rideApiPath("/graph"), params);
        if (request !== lapGraphState.request) return;
        lapGraphState.graph = graph;
        renderMetricToggles(graph);
        drawLapGraph();
    } catch (error) {
        if (request === lapGraphState.request) container.textContent = `Could not load the graph: ${error.message}`;
    }
}

/** One switch per measure the ride has, with that part's average and maximum. */
function renderMetricToggles(graph) {
    const box = el("metric-toggles");
    box.replaceChildren();
    for (const series of graph.series) {
        const style = seriesStyle(series.key);
        const on = lapGraphState.metrics.has(series.key);
        const label = document.createElement("label");
        label.className = "metric-toggle" + (on ? "" : " off");
        const input = document.createElement("input");
        input.type = "checkbox";
        input.checked = on;
        input.addEventListener("change", () => {
            if (input.checked) lapGraphState.metrics.add(series.key); else lapGraphState.metrics.delete(series.key);
            localStorage.setItem(METRICS_STORAGE_KEY, JSON.stringify([...lapGraphState.metrics]));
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
    const graph = lapGraphState.graph;
    if (!graph) return;
    const keys = graph.series.map((s) => s.key).filter((key) => lapGraphState.metrics.has(key));
    const title = el("lap-graph-title");
    if (keys.length > 1) title.dataset.tip = "Each line has its own scale – hover the graph to read the values.";
    else delete title.dataset.tip;
    renderCombinedChart(el("combined-chart"), graph, keys);
}
