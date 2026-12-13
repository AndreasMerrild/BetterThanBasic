"use strict";

// The Graphs pane: one chart per measure over the whole ride (drawn by ride-charts.js).

let graphRequest = 0; // so a slow answer for an older width is ignored

/** Asks the server for graph data with one point per pixel of the available width, then draws it. */
async function loadGraphs() {
    const container = el("ride-charts");
    const request = ++graphRequest;
    if (!container.querySelector("svg")) container.textContent = "Loading graphs…";
    try {
        const graph = await apiGet(rideApiPath("/graph"), { points: chartPlotWidth(container) });
        if (request === graphRequest) renderRideCharts(container, graph);
    } catch (error) {
        if (request === graphRequest) container.textContent = `Could not load graphs: ${error.message}`;
    }
}

registerPane("graphs", {
    elementId: "ride-charts",
    load: loadGraphs,
    // A new width needs a matching number of points; a hidden pane is drawn again when shown.
    onResize: (visible) => (visible ? loadGraphs() : forgetPane("graphs")),
});
