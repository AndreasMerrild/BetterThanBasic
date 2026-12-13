"use strict";

// Dashboard: best average power for each duration over a chosen period, compared with the best ever.
// The server works out every number (period filtering, totals, bests, percentages, records and the
// FTP estimate) via /api/dashboard. This file asks for the chosen period and hands the answer to
// the parts in the folders next to it: PeriodPicker, Tiles, PowerCurve, BestNumbers, PowerZones and
// TrainingLoad.

const state = {
    period: { kind: "all" }, // see PeriodPicker/period-picker.js
    view: null,              // the latest /api/dashboard answer
    request: 0,              // so a slow answer for an older period is ignored
};

function setPeriod(period) {
    state.period = period;
    history.replaceState(null, "", periodToHash(period));
    load();
}

async function load() {
    const request = ++state.request;
    el("status").textContent = "Loading…";
    try {
        const view = await apiGet("/api/dashboard", periodParams(state.period));
        if (request !== state.request) return; // a newer period was chosen meanwhile
        state.view = view;
        // The server may have tidied the period (e.g. swapped from/to), so show what it used.
        state.period = periodFromServer(view.period);
        history.replaceState(null, "", periodToHash(state.period));
        el("status").textContent = `${view.rideCount} rides, ${view.ridesWithPower} with power`;
        render();
    } catch (error) {
        if (request === state.request) el("status").textContent = `Could not load the dashboard: ${error.message}`;
    }
}

function render() {
    const view = state.view;
    if (!view) return;
    const comparing = state.period.kind !== "all";
    renderPeriodPicker(state.period);
    renderTiles(view);
    renderPowerCurve(view.bests, comparing, periodLabel(state.period));
    renderBestNumbers(view.bests, comparing);
    renderZones(view.zones, view.thresholdWindow);
    renderTrainingLoad(view.trainingLoad);
}

function wireEvents() {
    wirePeriodPicker(setPeriod);
    // Back/forward or an edited address (#days=90 ...) changes the period without reloading the page.
    window.addEventListener("hashchange", () => {
        state.period = periodFromHash();
        load();
    });
    let resizeTimer;
    window.addEventListener("resize", () => {
        clearTimeout(resizeTimer);
        resizeTimer = setTimeout(render, 150);
    });
    setupAthleteMenu(load);
}

state.period = periodFromHash();
wireEvents();
load();
