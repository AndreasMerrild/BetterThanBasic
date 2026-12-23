"use strict";

// Today's CTL, ATL and TSB under the power zones, each with an arrow for its trend over the last week.
// The server works out every number and the trend (/api/dashboard → trainingLoad); this only lays them out.

const TRAINING_LOAD_ROWS = [
    { key: "ctl", label: "CTL", name: "Fitness", title: "Chronic training load: 42-day exponentially weighted average of daily TSS" },
    { key: "atl", label: "ATL", name: "Fatigue", title: "Acute training load: 7-day exponentially weighted average of daily TSS" },
    { key: "tsb", label: "TSB", name: "Form", title: "Training stress balance: CTL minus ATL" },
];

const TREND_ARROWS = { up: "▲", down: "▼", flat: "▶" };

/** A change as "+3" / "−2" / "±0", rounded like the values. */
function signedChange(change) {
    const rounded = Math.round(change);
    if (rounded === 0) return "±0";
    return rounded > 0 ? `+${rounded}` : `−${Math.abs(rounded)}`;
}

function renderTrainingLoad(load) {
    el("training-load-title").dataset.tip =
        `Today, with the change since ${load.trendDays} days ago. Not tied to the chosen period.`;
    const table = el("training-load");
    table.replaceChildren();
    const body = table.createTBody();
    for (const row of TRAINING_LOAD_ROWS) {
        const value = load[row.key];
        const tr = body.insertRow();
        tr.title = row.title;

        const name = tr.insertCell();
        const label = document.createElement("span");
        label.className = "load-label";
        label.textContent = row.label;
        name.append(label, document.createTextNode(` ${row.name}`));

        const number = tr.insertCell();
        number.className = "num load-value";
        number.textContent = fixed(value.value);

        const trend = tr.insertCell();
        trend.className = `num load-trend trend-${value.trend}`;
        trend.title = `${fixed(value.weekAgo)} ${load.trendDays} days ago`;
        const arrow = document.createElement("span");
        arrow.className = "trend-arrow";
        arrow.setAttribute("aria-label", value.trend);
        arrow.textContent = TREND_ARROWS[value.trend];
        trend.append(arrow, document.createTextNode(` ${signedChange(value.change)}`));
    }
}
