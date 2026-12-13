"use strict";

// Drawing helpers shared by the ride page's graphs (Graphs pane, W′ balance and the lap graph).
// Plain SVG, no dependencies. The server sends the data ready to draw
// (/api/activities/{id}/graph): power already smoothed, every series reduced to one point per
// pixel column, plus each series' average and maximum. These files only draw.

/** How each measure looks; the numbers themselves come from the server. */
const SERIES_STYLE = {
    power: { label: "Power", color: "#e34948" },
    hr: { label: "Heart rate", color: "#6250d6" }, // violet: stays apart from power red in the combined graph
    speed: { label: "Speed", color: "#2a78d6" },
    cadence: { label: "Cadence", color: "#199e70" },
    wbal: { label: "W′ balance", color: "#eb6834" },
};

/** The style of a series, with a grey fallback for a measure this page does not know yet. */
function seriesStyle(key) {
    return SERIES_STYLE[key] || { label: key, color: "#666" };
}

/** Seconds as a clock: 75 → "1:15", 3725 → "1:02:05". */
function formatClock(seconds) {
    const h = Math.floor(seconds / 3600);
    const m = Math.floor((seconds % 3600) / 60);
    const s = Math.floor(seconds % 60);
    return h > 0 ? `${h}:${String(m).padStart(2, "0")}:${String(s).padStart(2, "0")}`
        : `${m}:${String(s).padStart(2, "0")}`;
}

/** A round gridline spacing giving about {@code ticks} lines over {@code range}. */
function niceStep(range, ticks) {
    const rough = range / ticks;
    const power = 10 ** Math.floor(Math.log10(rough));
    return [1, 2, 2.5, 5, 10].map((f) => f * power).find((step) => step >= rough);
}

/** SVG path through the points; a null value (nothing recorded there) breaks the line. */
function linePath(t, values, x, y) {
    let d = "";
    let penDown = false;
    for (let i = 0; i < values.length; i++) {
        if (values[i] == null) {
            penDown = false;
            continue;
        }
        d += `${penDown ? "L" : "M"}${x(t[i]).toFixed(1)},${y(values[i]).toFixed(1)}`;
        penDown = true;
    }
    return d;
}

/** A hover tooltip box (class ride-tooltip), hidden until filled. */
function chartTooltip() {
    const tooltip = document.createElement("div");
    tooltip.className = "ride-tooltip";
    tooltip.hidden = true;
    return tooltip;
}

/** Fills a tooltip with the time and one row per series: colour key, value with unit, name. */
function fillChartTooltip(tooltip, seconds, rows) {
    tooltip.replaceChildren();
    const time = document.createElement("div");
    time.className = "ride-tooltip-time";
    time.textContent = formatClock(seconds);
    tooltip.append(time);
    for (const { series, style, value } of rows) {
        const row = document.createElement("div");
        row.className = "ride-tooltip-row";
        const key = document.createElement("span");
        key.className = "key";
        key.style.background = style.color;
        const strong = document.createElement("strong");
        strong.textContent = value == null ? "–" : `${fixed(value, series.digits)} ${series.unit}`;
        const label = document.createElement("span");
        label.textContent = style.label;
        row.append(key, strong, label);
        tooltip.append(row);
    }
}
