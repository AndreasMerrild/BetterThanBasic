"use strict";

// The Summary pane: cards of metrics (Time, Power, Heart rate …), time in power zones, the rider's
// notes, and the W′ balance and Best power panels. Those have their own folders next to this file.

const shownValue = (value, digits = 0) => (value == null ? null : fixed(value, digits));
const kilojoules = (joules) => (joules == null ? null : fixed(joules / 1000, 1));

/**
 * The metric groups: title, then rows of [label, value or null, unit, edit], where edit (optional)
 * adds a way to change the value to the row's dd element; then an explanation for the tool tip on the
 * title, and a status (e.g. why the values are missing) shown under the rows, both optional.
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
            ["Distance", shownValue(m.distanceKm, 2), "km", (dd) => addDistanceEditor(dd, m, onDistanceSaved)],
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
        ], null, w.reason]);
    }
    return groups;
}

function renderSummaryGroups(analysis) {
    const box = el("summary-groups");
    box.replaceChildren();
    for (const [title, rows, tip, status] of summaryGroups(analysis)) {
        const card = document.createElement("section");
        card.className = "summary-group";
        const heading = document.createElement("h2");
        heading.textContent = title;
        if (tip) heading.dataset.tip = tip;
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
        if (status) {
            const p = document.createElement("div");
            p.className = "group-note";
            p.textContent = status;
            list.append(p);
        }
        card.append(heading, list);
        box.append(card);
    }
    box.append(timeInZonesCard(analysis.powerZones), notesCard(analysis.notes || ""));
}

/** After a new distance: the stat tiles, the laps' "Whole ride" row and this summary all use it. */
async function onDistanceSaved(result) {
    renderStats(result.ride);
    forgetPane("laps");
    await saveNotes(); // don't let the reload below bring back older notes
    await loadSummary();
}

async function loadSummary() {
    el("summary-status").textContent = "Loading summary…";
    try {
        // The W′ graph is drawn at the pane's width, so ask for that many points.
        const points = combinedPlotWidth(el("pane-summary")) - 40;
        const analysis = await apiGet(rideApiPath("/analysis"), { points });
        el("summary-status").textContent = "";
        renderSummaryGroups(analysis);
        showWPrimeBalance(analysis.wPrime);
        renderBestPower(analysis.bestPower);
    } catch (error) {
        el("summary-status").textContent = `Could not load the summary: ${error.message}`;
        forgetPane("summary"); // try again next time the tab is opened
    }
}

registerPane("summary", {
    elementId: "pane-summary",
    load: loadSummary,
    onResize: (visible) => visible && drawWPrimeBalance(),
});
