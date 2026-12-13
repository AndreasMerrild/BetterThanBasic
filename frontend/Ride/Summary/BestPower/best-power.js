"use strict";

// The Best power panel in the Summary pane: best average power for each duration, in the whole
// ride and in each lap.

function renderBestPower(best) {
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
            const value = column.watts[String(seconds)];
            cell.textContent = value == null ? "–" : `${fixed(value)} W`;
            if (value == null) cell.classList.add("muted");
        }
    }
}
