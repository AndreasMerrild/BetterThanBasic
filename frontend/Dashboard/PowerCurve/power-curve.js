"use strict";

// The power curve panel: best average power for each duration (log time axis), compared with the
// best ever when a period is chosen. Plain SVG.

const PERIOD_COLOR = "#e34948";   // the selected period
const ALL_TIME_COLOR = "#8c8c8c"; // best ever, for comparison

const CURVE = { height: 310, left: 52, right: 20, top: 24, bottom: 30 };
const AXIS_TICKS = [1, 5, 15, 30, 60, 120, 300, 600, 1200, 3600, 7200, 10800];

/** Short axis label: 5s, 1m, 20m, 1h. */
function shortDurationLabel(seconds) {
    if (seconds < 60) return `${seconds}s`;
    if (seconds < 3600) return `${seconds / 60}m`;
    return `${seconds / 3600}h`;
}

/**
 * Fills the whole panel: note, legend and curve. {@code periodName} labels the period's line
 * ("Last 90 days"); {@code comparing} adds the best ever as a dashed grey line.
 */
function renderPowerCurve(rows, comparing, periodName) {
    el("curve-title").dataset.tip = `Best average power for each duration in the period${comparing ? ", compared with your best ever (grey)" : ""}.`;
    renderLegend(comparing, periodName);
    renderCurve(rows, comparing, periodName);
}

function renderLegend(comparing, periodName) {
    const legend = el("legend");
    legend.replaceChildren();
    if (!comparing) return; // one line needs no legend: the panel title names it
    for (const [label, color, dashed] of [[periodName, PERIOD_COLOR, false], ["Best ever", ALL_TIME_COLOR, true]]) {
        const item = document.createElement("span");
        item.className = "legend-item";
        const key = document.createElement("span");
        key.className = "legend-key" + (dashed ? " dashed" : "");
        key.style.borderColor = color;
        const text = document.createElement("span");
        text.textContent = label;
        item.append(key, text);
        legend.append(item);
    }
}

function renderCurve(rows, comparing, periodName) {
    const container = el("curve");
    container.replaceChildren();
    if (rows.length === 0) {
        container.textContent = "No rides with power data in this period.";
        return;
    }
    const width = Math.max(360, container.clientWidth);
    const plotWidth = width - CURVE.left - CURVE.right;
    const plotBottom = CURVE.height - CURVE.bottom;
    const durations = rows.map((row) => row.seconds);
    const first = durations[0];
    const last = Math.max(durations[durations.length - 1], first + 1);
    const x = (seconds) => CURVE.left + (Math.log(seconds / first) / Math.log(last / first)) * plotWidth;

    // Scale: the highest value drawn, rounded up to a gridline.
    const highest = Math.max(...rows.map((row) => (comparing ? row.bestEver.watts : row.best ? row.best.watts : 0)));
    const step = [50, 100, 200, 250, 500].find((s) => highest / s <= 6) || 500;
    const top = Math.max(step, Math.ceil(highest / step) * step);
    const y = (value) => plotBottom - (value / top) * (plotBottom - CURVE.top);

    let grid = "";
    for (let w = 0; w <= top; w += step) {
        grid += `<line class="grid" x1="${CURVE.left}" x2="${width - CURVE.right}" y1="${y(w)}" y2="${y(w)}"/>`
            + `<text class="tick" x="${CURVE.left - 8}" y="${y(w) + 4}" text-anchor="end">${w}</text>`;
    }
    for (const seconds of AXIS_TICKS.filter((s) => s >= first && s <= durations[durations.length - 1])) {
        grid += `<line class="grid" x1="${x(seconds)}" x2="${x(seconds)}" y1="${CURVE.top}" y2="${plotBottom}"/>`
            + `<text class="tick" x="${x(seconds)}" y="${plotBottom + 18}" text-anchor="middle">${shortDurationLabel(seconds)}</text>`;
    }
    const line = (pick) => rows.filter(pick).map((row, i) => `${i ? "L" : "M"}${x(row.seconds).toFixed(1)},${y(pick(row).watts).toFixed(1)}`).join("");
    const dots = rows.filter((row) => row.best).map((row) =>
        `<circle cx="${x(row.seconds)}" cy="${y(row.best.watts)}" r="3" fill="${PERIOD_COLOR}"/>`).join("");

    container.innerHTML = `
        <svg width="${width}" height="${CURVE.height}" viewBox="0 0 ${width} ${CURVE.height}" role="img"
             aria-label="Best power for each duration">
            ${grid}
            <text class="tick" x="${CURVE.left - 8}" y="${CURVE.top - 12}" text-anchor="end">W</text>
            <line class="baseline" x1="${CURVE.left}" x2="${width - CURVE.right}" y1="${plotBottom}" y2="${plotBottom}"/>
            ${comparing ? `<path d="${line((row) => row.bestEver)}" fill="none" stroke="${ALL_TIME_COLOR}" stroke-width="2" stroke-dasharray="5 4"/>` : ""}
            <path d="${line((row) => row.best)}" fill="none" stroke="${PERIOD_COLOR}" stroke-width="2" stroke-linejoin="round"/>
            ${dots}
            <line class="crosshair" y1="${CURVE.top}" y2="${plotBottom}" visibility="hidden"/>
            <circle class="hover-dot" r="5" fill="${PERIOD_COLOR}" visibility="hidden"/>
            <rect class="hit" x="${CURVE.left}" y="0" width="${plotWidth}" height="${plotBottom}" fill="transparent"/>
        </svg>
        <div class="curve-tooltip" hidden></div>`;

    // Hover: the crosshair snaps to the nearest duration and the tooltip lists the values.
    const svg = container.querySelector("svg");
    const crosshair = svg.querySelector(".crosshair");
    const dot = svg.querySelector(".hover-dot");
    const tooltip = container.querySelector(".curve-tooltip");
    const hit = svg.querySelector(".hit");
    hit.addEventListener("pointermove", (event) => {
        const px = event.clientX - svg.getBoundingClientRect().left;
        const row = rows.reduce((near, r) => (Math.abs(x(r.seconds) - px) < Math.abs(x(near.seconds) - px) ? r : near));
        const cx = x(row.seconds);
        crosshair.setAttribute("x1", cx);
        crosshair.setAttribute("x2", cx);
        crosshair.setAttribute("visibility", "visible");
        if (row.best) {
            dot.setAttribute("cx", cx);
            dot.setAttribute("cy", y(row.best.watts));
            dot.setAttribute("visibility", "visible");
        } else {
            dot.setAttribute("visibility", "hidden");
        }
        tooltip.replaceChildren();
        const title = document.createElement("div");
        title.className = "curve-tooltip-title";
        title.textContent = formatDurationLabel(row.seconds);
        tooltip.append(title);
        const lines = [[periodName, PERIOD_COLOR, row.best]];
        if (comparing) lines.push(["Best ever", ALL_TIME_COLOR, row.bestEver]);
        for (const [label, color, value] of lines) {
            const item = document.createElement("div");
            item.className = "curve-tooltip-row";
            const key = document.createElement("span");
            key.className = "key";
            key.style.background = color;
            const strong = document.createElement("strong");
            strong.textContent = value ? watts(value.watts) : "–";
            const text = document.createElement("span");
            text.textContent = value ? `${label} · ${dateOnly.format(new Date(value.rideStart))}` : label;
            item.append(key, strong, text);
            tooltip.append(item);
        }
        tooltip.hidden = false;
        const flip = cx > width - tooltip.offsetWidth - 30;
        tooltip.style.left = `${flip ? cx - tooltip.offsetWidth - 12 : cx + 12}px`;
        tooltip.style.top = `${Math.max(0, (row.best ? y(row.best.watts) : CURVE.top) - tooltip.offsetHeight / 2)}px`;
    });
    hit.addEventListener("pointerleave", () => {
        crosshair.setAttribute("visibility", "hidden");
        dot.setAttribute("visibility", "hidden");
        tooltip.hidden = true;
    });
}
