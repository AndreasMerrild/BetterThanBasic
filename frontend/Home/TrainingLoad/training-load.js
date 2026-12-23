"use strict";

// The "Training load" graph of the home page: CTL, ATL and TSB per day for the last three months and, dashed,
// an estimate for the next two weeks. The server works out every number and which days are estimated
// (/api/training-load/daily); this only draws them.

const HOME_LOAD_HEIGHT = 280;
const HOME_LOAD_MARGIN = { left: 36, right: 40, top: 20, bottom: 24 };
const HOME_LOAD_LINES = [
    { key: "ctl", label: "CTL" },
    { key: "atl", label: "ATL" },
    { key: "tsb", label: "TSB" },
];

/** Puts training-load.html in the page, once, and wires the graph. */
const homeLoadReady = loadPart("home-load", "TrainingLoad/training-load.html").then(wireHomeLoad);

const homeLoad = {
    data: null,    // the latest /api/training-load/daily answer
    x: null,       // the x of a day's index, as last drawn
    shown: null,   // index of the day the tooltip shows, or null
    request: 0,    // so an answer for the athlete shown before is ignored
};

/** Fetches and shows the training load; runs again after the athlete settings change. */
async function loadHomeTrainingLoad() {
    const request = ++homeLoad.request;
    try {
        await homeLoadReady;
        const data = await apiGet("/api/training-load/daily");
        if (request !== homeLoad.request) return;
        homeLoad.data = data;
        showHomeLoad(data);
    } catch (error) {
        if (request === homeLoad.request) showToast(`Could not load the training load: ${error.message}`);
    }
}

function showHomeLoad(data) {
    el("home-load-title").dataset.tip =
        "CTL (fitness) is the 42-day and ATL (fatigue) the 7-day weighted average of your daily TSS. " +
        "TSB (form) is CTL minus ATL: below 0 you carry fatigue, above 0 you are rested. " +
        `The dashed lines estimate the next ${data.projection.days} days, assuming ` +
        `${fixed(data.projection.dailyTss)} TSS a day: your average of the last ${data.projection.basisDays} days.`;
    el("home-load-message").textContent = "No training load to show yet.";
    el("home-load-message").hidden = data.hasLoad;
    el("home-load-content").hidden = !data.hasLoad;
    if (!data.hasLoad) return;

    const today = data.days.find((day) => day.date === data.today);
    const end = data.days.at(-1);
    el("home-load-end").textContent = `${shortDate.format(parseKey(end.date))} (estimate)`;
    for (const { key } of HOME_LOAD_LINES) {
        el(`home-load-${key}-today`).textContent = loadNumber(today[key]);
        el(`home-load-${key}-end`).textContent = loadNumber(end[key]);
    }
    drawHomeLoad();
}

/** A load as a whole number, with a real minus sign and never "-0". */
function loadNumber(value) {
    const rounded = Math.round(value);
    return rounded < 0 ? `−${-rounded}` : String(Math.abs(rounded));
}

// ---------- Drawing (layout only) ----------

function drawHomeLoad() {
    const chart = el("home-load-chart");
    const data = homeLoad.data;
    if (!data?.hasLoad || chart.clientWidth === 0) return;
    hideHomeLoadDay();

    const days = data.days;
    const m = HOME_LOAD_MARGIN;
    const width = chart.clientWidth;
    const right = width - m.right;
    const bottom = HOME_LOAD_HEIGHT - m.bottom;
    const x = (i) => m.left + (right - m.left) * i / (days.length - 1);
    homeLoad.x = x;

    const values = days.flatMap((day) => HOME_LOAD_LINES.map(({ key }) => day[key]));
    const low = Math.min(0, ...values);
    const high = Math.max(1, ...values);
    const step = Math.max(1, niceStep(high - low, 5));
    const from = Math.floor(low / step) * step;
    const to = Math.ceil(high / step) * step;
    const y = (v) => bottom - (bottom - m.top) * (v - from) / (to - from);

    const parts = [];
    const todayIndex = days.findIndex((day) => day.date === data.today);
    const todayX = x(todayIndex);
    parts.push(`<rect class="hl-estimate" x="${todayX}" y="${m.top}" width="${right - todayX}" height="${bottom - m.top}"/>`);

    for (let v = from; v <= to + 1e-9; v += step) {
        parts.push(`<line class="${v === 0 ? "hl-zero" : "hl-grid"}" x1="${m.left}" x2="${right}" y1="${y(v)}" y2="${y(v)}"/>`);
        parts.push(`<text class="hl-axis" x="${m.left - 6}" y="${y(v)}" dy="0.32em" text-anchor="end">${v < 0 ? `−${-v}` : v}</text>`);
    }

    // A date under every Monday, thinned out when there is little room.
    const mondays = days.map((_, i) => i).filter((i) => parseKey(days[i].date).getDay() === 1);
    const every = Math.ceil(56 / (x(7) - x(0)));
    mondays.filter((_, n) => n % every === 0).forEach((i) => {
        parts.push(`<text class="hl-axis" x="${x(i)}" y="${HOME_LOAD_HEIGHT - 7}" text-anchor="middle">${escapeHtml(shortDate.format(parseKey(days[i].date)))}</text>`);
    });

    parts.push(`<line class="hl-today" x1="${todayX}" x2="${todayX}" y1="${m.top - 4}" y2="${bottom}"/>`);
    parts.push(`<text class="hl-axis" x="${todayX - 5}" y="${m.top - 7}" text-anchor="end">Today</text>`);
    parts.push(`<text class="hl-axis" x="${todayX + 5}" y="${m.top - 7}">Estimate</text>`);

    // Solid up to today, dashed from today on.
    const path = (key, first, last) => days.slice(first, last + 1)
        .map((day, i) => `${i ? "L" : "M"}${x(first + i).toFixed(1)},${y(day[key]).toFixed(1)}`).join("");
    for (const { key } of HOME_LOAD_LINES) {
        parts.push(`<path class="hl-line hl-${key}" d="${path(key, 0, todayIndex)}"/>`);
        parts.push(`<path class="hl-line hl-line-estimate hl-${key}" d="${path(key, todayIndex, days.length - 1)}"/>`);
    }

    // Names at the line ends, pushed apart where the lines end close together.
    const labels = HOME_LOAD_LINES.map(({ key, label }) => ({ label, at: y(days.at(-1)[key]) })).sort((a, b) => a.at - b.at);
    labels.forEach((item, i) => { if (i) item.at = Math.max(item.at, labels[i - 1].at + 13); });
    const over = Math.max(0, labels.at(-1).at - bottom);
    for (const { label, at } of labels) {
        parts.push(`<text class="hl-label" x="${right + 6}" y="${at - over}" dy="0.32em">${label}</text>`);
    }

    parts.push(`<line class="hl-cross" id="home-load-cross" y1="${m.top}" y2="${bottom}" visibility="hidden"/>`);
    chart.innerHTML = `<svg width="${width}" height="${HOME_LOAD_HEIGHT}" aria-hidden="true">${parts.join("")}</svg>`;
}

// ---------- Reading one day: pointer or arrow keys ----------

function wireHomeLoad() {
    const chart = el("home-load-chart");
    const showNearest = (event) => {
        if (!homeLoad.x) return;
        const slot = homeLoad.x(1) - homeLoad.x(0);
        showHomeLoadDay(Math.round((event.clientX - chart.getBoundingClientRect().left - homeLoad.x(0)) / slot));
    };
    chart.addEventListener("pointermove", showNearest);
    chart.addEventListener("pointerdown", showNearest);
    chart.addEventListener("pointerleave", hideHomeLoadDay);
    chart.addEventListener("blur", hideHomeLoadDay);
    chart.addEventListener("keydown", (event) => {
        const move = { ArrowLeft: -1, ArrowRight: 1 }[event.key];
        if (!move || !homeLoad.data) return;
        event.preventDefault();
        const today = homeLoad.data.days.findIndex((day) => day.date === homeLoad.data.today);
        showHomeLoadDay(homeLoad.shown == null ? today : homeLoad.shown + move);
    });
    let resizeTimer;
    window.addEventListener("resize", () => {
        clearTimeout(resizeTimer);
        resizeTimer = setTimeout(drawHomeLoad, 150);
    });
}

function showHomeLoadDay(index) {
    const days = homeLoad.data.days;
    const i = Math.min(days.length - 1, Math.max(0, index));
    const day = days[i];
    const x = homeLoad.x(i);
    homeLoad.shown = i;

    const cross = el("home-load-cross");
    cross.setAttribute("x1", x);
    cross.setAttribute("x2", x);
    cross.setAttribute("visibility", "visible");

    const rows = HOME_LOAD_LINES.map(({ key, label }) =>
        `<div><span class="home-load-key home-load-key-${key}"></span><b>${loadNumber(day[key])}</b> ${label}</div>`).join("");
    const tooltip = el("home-load-tooltip");
    tooltip.innerHTML = `<div class="home-load-tooltip-title">${escapeHtml(longDate.format(parseKey(day.date)))}</div>
        ${rows}<div class="home-load-tooltip-note">${loadNumber(day.tss)} TSS${day.projected ? " assumed (estimate)" : ""}</div>`;
    tooltip.hidden = false;
    const fitsRight = x + 12 + tooltip.offsetWidth <= el("home-load-chart").clientWidth;
    tooltip.style.left = `${Math.max(0, fitsRight ? x + 12 : x - 12 - tooltip.offsetWidth)}px`;
}

function hideHomeLoadDay() {
    homeLoad.shown = null;
    el("home-load-tooltip").hidden = true;
    el("home-load-cross")?.setAttribute("visibility", "hidden");
}
