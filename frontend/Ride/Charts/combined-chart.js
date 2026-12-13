"use strict";

// One graph holding several measures (the lap graph and the W′ balance graph). They have different
// units, so each line gets its own scale fitted to the graph's height. With one measure the axis
// shows its numbers; with several, the hover readout gives every value at that moment.

const COMBINED = { height: 300, left: 48, right: 16, top: 16, bottom: 28 };

/** The width available for the combined plot, so the server can send one point per pixel. */
function combinedPlotWidth(container) {
    return Math.max(280, Math.floor(container.clientWidth)) - COMBINED.left - COMBINED.right;
}

/** Spacing for time labels in a part of {@code span} seconds (15 s ... 2 h), about 8 labels at most. */
function partTimeStep(span) {
    return [15, 30, 60, 120, 300, 600, 900, 1800, 3600, 7200].find((s) => span / s <= 8) || 7200;
}

/**
 * Draws the measures named in {@code keys} from the server's graph data (whole ride or one part
 * of it, see graph.from / graph.to) into one graph.
 */
function renderCombinedChart(container, graph, keys) {
    container.replaceChildren();
    const shown = graph.series.filter((s) => keys.includes(s.key));
    if (graph.t.length === 0 || graph.series.length === 0) {
        container.textContent = "Nothing was recorded in this part of the ride.";
        return;
    }
    if (shown.length === 0) {
        container.textContent = "Choose at least one metric above.";
        return;
    }
    const plotWidth = combinedPlotWidth(container);
    const width = plotWidth + COMBINED.left + COMBINED.right;
    const plotBottom = COMBINED.height - COMBINED.bottom;
    const from = graph.from;
    const span = Math.max(graph.to - graph.from, 1);
    const x = (seconds) => COMBINED.left + ((seconds - from) / span) * plotWidth;
    const t = graph.t;

    // Each line's own scale: heart rate from a raised floor, the others from zero, or from below zero
    // when the line goes there (W′ balance can).
    const lines = shown.map((series) => {
        const style = seriesStyle(series.key);
        let floor = series.key === "hr" ? Math.max(0, Math.floor((series.min - 10) / 20) * 20) : 0;
        const step = niceStep(Math.max(series.shownMax - Math.min(floor, series.shownMin), 1), 4);
        if (series.shownMin < floor) floor = Math.floor(series.shownMin / step) * step;
        const top = floor + Math.max(1, Math.ceil((series.shownMax - floor) / step)) * step;
        const y = (v) => plotBottom - ((v - floor) / (top - floor)) * (plotBottom - COMBINED.top);
        return { series, style, floor, step, top, y };
    });

    let grid = "";
    if (lines.length === 1) { // one measure: its own numbers on the axis
        const { floor, step, top, y, series } = lines[0];
        for (let v = floor; v <= top + 1e-9; v += step) {
            grid += `<line class="grid" x1="${COMBINED.left}" x2="${width - COMBINED.right}" y1="${y(v)}" y2="${y(v)}"/>`
                + `<text class="tick" x="${COMBINED.left - 6}" y="${y(v) + 4}" text-anchor="end">${v}</text>`;
        }
        grid += `<text class="tick" x="${COMBINED.left - 6}" y="${COMBINED.top - 6}" text-anchor="end">${series.unit}</text>`;
    } else { // several measures: plain guide lines, values in the hover readout
        for (let i = 0; i <= 4; i++) {
            const yy = COMBINED.top + (i / 4) * (plotBottom - COMBINED.top);
            grid += `<line class="grid" x1="${COMBINED.left}" x2="${width - COMBINED.right}" y1="${yy}" y2="${yy}"/>`;
        }
    }
    const step = partTimeStep(span);
    for (let s = Math.ceil(from / step) * step; s <= graph.to; s += step) {
        grid += `<text class="tick" x="${x(s)}" y="${plotBottom + 18}" text-anchor="middle">${formatClock(s).replace(/:00$/, "")}</text>`;
    }
    const laps = graph.lapStarts.map((at) =>
        `<line class="lap" x1="${x(at)}" x2="${x(at)}" y1="${COMBINED.top}" y2="${plotBottom}"/>`).join("");
    const paths = lines.map(({ series, style, y }) =>
        `<path d="${linePath(t, series.values, x, y)}" fill="none" stroke="${style.color}" stroke-width="2"
               stroke-linejoin="round" stroke-linecap="round"/>`).join("");
    const dots = lines.map(({ style }) => `<circle class="hover-dot" r="4" fill="${style.color}" visibility="hidden"/>`).join("");

    container.innerHTML = `
        <svg width="${width}" height="${COMBINED.height}" viewBox="0 0 ${width} ${COMBINED.height}" role="img"
             aria-label="${lines.map((l) => l.style.label).join(", ")} over ${graph.from > 0 || graph.to < graph.durationSeconds ? "the lap" : "the ride"}">
            ${grid}${laps}
            <line class="baseline" x1="${COMBINED.left}" x2="${width - COMBINED.right}" y1="${plotBottom}" y2="${plotBottom}"/>
            ${paths}
            <line class="crosshair" y1="${COMBINED.top}" y2="${plotBottom}" visibility="hidden"/>
            ${dots}
            <rect class="hit" x="${COMBINED.left}" y="0" width="${plotWidth}" height="${plotBottom}" fill="transparent"/>
        </svg>`;

    const svg = container.querySelector("svg");
    const crosshair = svg.querySelector(".crosshair");
    const dotEls = [...svg.querySelectorAll(".hover-dot")];
    const tooltip = chartTooltip();
    container.append(tooltip);

    const hit = svg.querySelector(".hit");
    hit.addEventListener("pointermove", (event) => {
        const box = svg.getBoundingClientRect();
        // Each point covers an equal slice of the shown time, so the pointer's position picks the point.
        const share = (event.clientX - box.left - COMBINED.left) / plotWidth;
        const i = Math.min(t.length - 1, Math.max(0, Math.floor(share * t.length)));
        const px = x(t[i]);
        crosshair.setAttribute("x1", px);
        crosshair.setAttribute("x2", px);
        crosshair.setAttribute("visibility", "visible");

        lines.forEach(({ series, y }, n) => {
            const value = series.values[i];
            if (value != null) {
                dotEls[n].setAttribute("cx", px);
                dotEls[n].setAttribute("cy", y(value));
                dotEls[n].setAttribute("visibility", "visible");
            } else {
                dotEls[n].setAttribute("visibility", "hidden");
            }
        });
        fillChartTooltip(tooltip, t[i], lines.map(({ series, style }) => ({ series, style, value: series.values[i] })));
        tooltip.hidden = false;
        const left = px;
        const flip = left > width - tooltip.offsetWidth - 24;
        tooltip.style.left = `${flip ? left - tooltip.offsetWidth - 14 : left + 14}px`;
        tooltip.style.top = `${Math.max(0, event.clientY - box.top - tooltip.offsetHeight / 2)}px`;
    });
    hit.addEventListener("pointerleave", () => {
        tooltip.hidden = true;
        crosshair.setAttribute("visibility", "hidden");
        for (const dot of dotEls) dot.setAttribute("visibility", "hidden");
    });
}
