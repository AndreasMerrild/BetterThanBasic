"use strict";

// The collapsible training load chart at the bottom of the calendar: one bar per week with its TSS,
// coloured by the TSB at the end of the week, and the CTL line. It follows the calendar: it shows the
// 24 weeks before and the 8 weeks after the week the calendar is on, and shades the weeks in view.
// The server works out every number, the TSB colour and the model for the weeks after today
// (/api/training-load); this only draws them.

const LOAD_CHART_OPEN_KEY = "betterthanbasic.loadChartOpen";
const LOAD_CHART_HEIGHT = 230;
const LOAD_CHART_MARGIN = { left: 48, right: 42, top: 20, bottom: 24 };
const TSB_BAND_COLORS = { green: "#3f9f80", yellow: "#e3b93c", red: "#9c3b3b" };
const CTL_COLOR = "#1f6b52";

const loadChart = {
    open: localStorage.getItem(LOAD_CHART_OPEN_KEY) !== "false", // open unless closed before
    reference: null,  // "YYYY-MM-DD" Monday the shown data is around
    wanted: null,     // the Monday the calendar is on now
    visible: null,    // ["YYYY-MM-DD", "YYYY-MM-DD"]: first and last Monday in view in the calendar
    data: null,       // the latest /api/training-load answer
    request: 0,       // so an answer for an older week is ignored
    onPickWeek: null, // called with a Monday (Date) when a bar is clicked
};

/**
 * Wires the panel's open/close button and redraws on resize. {@code onPickWeek(monday)} runs when a
 * week's bar is clicked; {@code onToggle()} after the panel opens or closes (the calendar's height changes).
 */
function setupLoadChart(onPickWeek, onToggle) {
    loadChart.onPickWeek = onPickWeek;
    el("load-chart-toggle").addEventListener("click", () => {
        loadChart.open = !loadChart.open;
        localStorage.setItem(LOAD_CHART_OPEN_KEY, String(loadChart.open));
        showLoadChartOpen();
        onToggle();
    });
    let resizeTimer;
    window.addEventListener("resize", () => {
        clearTimeout(resizeTimer);
        resizeTimer = setTimeout(drawLoadChart, 150);
    });
    showLoadChartOpen();
}

function showLoadChartOpen() {
    el("load-chart-body").hidden = !loadChart.open;
    el("load-chart-toggle").setAttribute("aria-expanded", String(loadChart.open));
    if (loadChart.open && loadChart.wanted) updateLoadChart(loadChart.wanted, loadChart.visible);
}

/**
 * Follows the calendar: {@code reference} is the Monday ("YYYY-MM-DD") the calendar is on and
 * {@code visible} the first and last Monday in view. Fetches when the reference week changed (or
 * {@code force}, after the rides changed), otherwise only redraws the shading of the weeks in view.
 */
function updateLoadChart(reference, visible, force = false) {
    loadChart.wanted = reference;
    loadChart.visible = visible;
    if (!loadChart.open) return;
    if (force || reference !== loadChart.reference) {
        fetchLoadChart(reference);
    } else {
        drawLoadChart();
    }
}

async function fetchLoadChart(reference) {
    const request = ++loadChart.request;
    try {
        const data = await apiGet("/api/training-load", { week: reference });
        if (request !== loadChart.request) return; // the calendar moved on meanwhile
        loadChart.reference = reference;
        loadChart.data = data;
        el("load-chart-note").textContent = "";
        el("load-chart-note").dataset.tip =
            `Weeks after today assume ${fixed(data.projection.weeklyTss)} TSS a week ` +
            `(your average of the last ${data.projection.basisDays} days).`;
        drawLoadChart();
    } catch (error) {
        if (request === loadChart.request) {
            delete el("load-chart-note").dataset.tip;
            el("load-chart-note").textContent = `Could not load the training load: ${error.message}`;
        }
    }
}

// ---------- Drawing (layout only) ----------

function drawLoadChart() {
    const box = el("load-chart");
    const data = loadChart.data;
    if (!data || !loadChart.open || box.clientWidth === 0) return;

    const weeks = data.weeks;
    const m = LOAD_CHART_MARGIN;
    const width = box.clientWidth;
    const height = LOAD_CHART_HEIGHT;
    const plotWidth = width - m.left - m.right;
    const plotHeight = height - m.top - m.bottom;
    const slot = plotWidth / weeks.length;
    const xSlot = (i) => m.left + i * slot;

    const tssMax = Math.max(1, ...weeks.map((w) => w.tss + w.projectedTss));
    const tssStep = niceStep(tssMax, 4);
    const tssTop = Math.ceil(tssMax / tssStep) * tssStep;
    const yTss = (v) => m.top + plotHeight * (1 - v / tssTop);
    const ctlMax = Math.max(1, ...weeks.map((w) => w.ctl));
    const ctlStep = niceStep(ctlMax, 4);
    const ctlTop = Math.ceil(ctlMax / ctlStep) * ctlStep;
    const yCtl = (v) => m.top + plotHeight * (1 - v / ctlTop);

    const parts = [];

    // Weeks in view in the calendar.
    const [firstVisible, lastVisible] = loadChart.visible || [];
    const inView = weeks.map((w, i) => (w.monday >= firstVisible && w.monday <= lastVisible ? i : -1)).filter((i) => i >= 0);
    if (inView.length) {
        const x = xSlot(inView[0]);
        parts.push(`<rect class="lc-in-view" x="${x}" y="${m.top}" width="${slot * inView.length}" height="${plotHeight}"/>`);
    }

    // The modelled part, from today on.
    const todayIndex = weeks.findIndex((w) => w.monday <= data.today && data.today < dayKey(addDays(parseKey(w.monday), 7)));
    const todayX = todayIndex < 0 ? null
        : xSlot(todayIndex) + slot * ((parseKey(data.today).getDay() + 6) % 7 + 1) / 7;
    const lastX = xSlot(weeks.length);
    const modelFrom = todayX ?? (data.today < weeks[0].monday ? m.left : null);
    if (modelFrom != null && modelFrom < lastX) {
        parts.push(`<rect class="lc-model" x="${modelFrom}" y="${m.top}" width="${lastX - modelFrom}" height="${plotHeight}"/>`);
        parts.push(`<text class="lc-model-label" x="${lastX - 4}" y="${m.top + 11}" text-anchor="end">Modelled</text>`);
    }

    // Gridlines and axes: TSS a week on the left, CTL on the right.
    for (let v = 0; v <= tssTop + 1e-9; v += tssStep) {
        const y = yTss(v).toFixed(1);
        parts.push(`<line class="lc-grid" x1="${m.left}" x2="${lastX}" y1="${y}" y2="${y}"/>`);
        parts.push(`<text class="lc-axis" x="${m.left - 6}" y="${y}" dy="0.32em" text-anchor="end">${v}</text>`);
    }
    for (let v = 0; v <= ctlTop + 1e-9; v += ctlStep) {
        parts.push(`<text class="lc-axis lc-axis-ctl" x="${lastX + 6}" y="${yCtl(v).toFixed(1)}" dy="0.32em">${v}</text>`);
    }
    parts.push(`<text class="lc-axis-title" transform="translate(12 ${m.top + plotHeight / 2}) rotate(-90)" text-anchor="middle">TSS / week</text>`);
    parts.push(`<text class="lc-axis-title lc-axis-ctl" transform="translate(${width - 8} ${m.top + plotHeight / 2}) rotate(90)" text-anchor="middle">CTL</text>`);

    // Bars: ridden TSS, with the modelled TSS of days after today on top.
    const barWidth = Math.max(2, slot * 0.72);
    weeks.forEach((w, i) => {
        const x = (xSlot(i) + (slot - barWidth) / 2).toFixed(1);
        const color = TSB_BAND_COLORS[w.tsbBand];
        if (w.tss > 0) {
            parts.push(`<rect x="${x}" y="${yTss(w.tss).toFixed(1)}" width="${barWidth.toFixed(1)}"
                height="${(yTss(0) - yTss(w.tss)).toFixed(1)}" fill="${color}"/>`);
        }
        if (w.projectedTss > 0) {
            const top = yTss(w.tss + w.projectedTss);
            parts.push(`<rect class="lc-projected" x="${x}" y="${top.toFixed(1)}" width="${barWidth.toFixed(1)}"
                height="${(yTss(w.tss) - top).toFixed(1)}" fill="${color}" stroke="${color}"/>`);
        }
    });

    // CTL at the end of each week: solid where ridden, dashed where modelled.
    const points = weeks.map((w, i) => [xSlot(i) + slot / 2, yCtl(w.ctl), w.projected]);
    const path = (list) => list.map(([x, y], i) => `${i ? "L" : "M"}${x.toFixed(1)},${y.toFixed(1)}`).join("");
    const firstModelled = points.findIndex((p) => p[2]);
    const ridden = firstModelled < 0 ? points : points.slice(0, firstModelled + 1);
    const modelled = firstModelled < 0 ? [] : points.slice(Math.max(0, firstModelled - 1));
    if (ridden.length > 1 && firstModelled !== 0) parts.push(`<path class="lc-ctl" d="${path(ridden)}"/>`);
    if (modelled.length > 1) parts.push(`<path class="lc-ctl lc-ctl-model" d="${path(modelled)}"/>`);

    // Today.
    if (todayX != null) {
        parts.push(`<line class="lc-today" x1="${todayX}" x2="${todayX}" y1="${m.top - 4}" y2="${m.top + plotHeight}"/>`);
        parts.push(`<text class="lc-today-label" x="${todayX + 3}" y="${m.top - 6}">Today</text>`);
    }

    // Week numbers, thinned out when the bars get narrow.
    const every = slot >= 24 ? 1 : slot >= 12 ? 2 : 4;
    weeks.forEach((w, i) => {
        if (i % every) return;
        const label = w.isoWeek === 1 ? `${parseKey(w.monday).getFullYear() + (parseKey(w.monday).getMonth() === 11 ? 1 : 0)}` : w.isoWeek;
        parts.push(`<text class="lc-axis${w.isoWeek === 1 ? " lc-year" : ""}" x="${(xSlot(i) + slot / 2).toFixed(1)}"
            y="${height - 8}" text-anchor="middle">${label}</text>`);
    });

    // Hover / click targets, one per week.
    weeks.forEach((w, i) => {
        parts.push(`<rect class="lc-hit" data-index="${i}" x="${xSlot(i).toFixed(1)}" y="${m.top}"
            width="${slot.toFixed(1)}" height="${plotHeight}"/>`);
    });

    box.innerHTML = `<svg width="${width}" height="${height}" role="img"
        aria-label="Weekly TSS coloured by TSB, with CTL">${parts.join("")}</svg>
        <div class="lc-tooltip" id="lc-tooltip" hidden></div>`;
    wireLoadChartHover(box, weeks, slot);
}

function wireLoadChartHover(box, weeks, slot) {
    const tooltip = el("lc-tooltip");
    for (const hit of box.querySelectorAll(".lc-hit")) {
        const week = weeks[Number(hit.dataset.index)];
        hit.addEventListener("mouseenter", () => {
            tooltip.innerHTML = loadChartTooltipHtml(week);
            tooltip.hidden = false;
            const x = Number(hit.getAttribute("x"));
            const left = x + slot + 8 + tooltip.offsetWidth > box.clientWidth ? x - tooltip.offsetWidth - 8 : x + slot + 8;
            tooltip.style.left = `${Math.max(0, left)}px`;
            tooltip.style.top = `${LOAD_CHART_MARGIN.top}px`;
        });
        hit.addEventListener("mouseleave", () => { tooltip.hidden = true; });
        hit.addEventListener("click", () => loadChart.onPickWeek && loadChart.onPickWeek(parseKey(week.monday)));
    }
}

function loadChartTooltipHtml(w) {
    const monday = parseKey(w.monday);
    const total = w.tss + w.projectedTss;
    const tss = w.projectedTss > 0 && w.tss > 0
        ? `${fixed(total)} <span class="lc-muted">(${fixed(w.tss)} ridden)</span>` : fixed(total);
    const status = w.projected ? (w.tss > 0 ? "Partly modelled" : "Modelled") : "Ridden";
    const row = (label, value) => `<tr><td>${label}</td><td>${value}</td></tr>`;
    return `<div class="lc-tooltip-title">Week ${w.isoWeek} – ${escapeHtml(dateOnlyLong(monday))}</div>
        <div class="lc-tooltip-status">${status}</div>
        <table>
            ${row("CTL", fixed(w.ctl, 1))}
            ${row("ATL", fixed(w.atl, 1))}
            ${row("TSB", `<span class="lc-swatch" style="background:${TSB_BAND_COLORS[w.tsbBand]}"></span>${fixed(w.tsb, 1)}`)}
            ${row("TSS", tss)}
            ${w.rides ? row("Duration", formatDuration(w.durationSeconds)) : ""}
            ${w.rides ? row("Trainings", w.rides) : ""}
        </table>
        <div class="lc-muted">Click to show this week</div>`;
}

const loadChartDate = new Intl.DateTimeFormat(undefined, { day: "numeric", month: "short", year: "numeric" });
const dateOnlyLong = (date) => loadChartDate.format(date);
