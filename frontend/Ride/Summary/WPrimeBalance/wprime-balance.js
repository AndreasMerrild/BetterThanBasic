"use strict";

// The W′ balance panel in the Summary pane: how much of W′ was left through the ride.

let wPrimeData = null; // the "wPrime" part of the latest /analysis answer

/** Shows the panel for {@code wPrime} (hidden when CP and W′ are not known for this ride). */
function showWPrimeBalance(wPrime) {
    wPrimeData = wPrime;
    drawWPrimeBalance();
}

/** Draws the graph again, e.g. at a new width. */
function drawWPrimeBalance() {
    const w = wPrimeData;
    el("wbal-panel").hidden = !(w && w.available);
    if (el("wbal-panel").hidden) return;
    el("wbal-title").dataset.tip = `How much of your W′ (${fixed(w.wPrimeJoules / 1000, 1)} kJ) was left through the ride, `
        + `with CP ${w.criticalPowerWatts} W. Below 0 means efforts went beyond what your best efforts so far predict.`;
    renderCombinedChart(el("wbal-chart"), w.graph, ["wbal"]);
}
