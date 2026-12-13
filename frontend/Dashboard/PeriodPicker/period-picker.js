"use strict";

// The period buttons in the dashboard's toolbar (Last 7 days … All time, Custom…), and how a
// period is written in the address and asked of the server.
// A period is {kind:"days", days} | {kind:"all"} | {kind:"custom", from, to} (from/to: "YYYY-MM-DD").

function periodLabel(period) {
    if (period.kind === "days") return `Last ${period.days} days`;
    if (period.kind === "custom") return `${dateOnly.format(parseKey(period.from))} – ${dateOnly.format(parseKey(period.to))}`;
    return "All time";
}

/** Reads the period from the address (#days=42, #from=2025-01-01&to=2025-03-31, or nothing = all time). */
function periodFromHash() {
    const params = new URLSearchParams(location.hash.slice(1));
    const days = Number(params.get("days"));
    if (days > 0) return { kind: "days", days };
    const from = params.get("from");
    const to = params.get("to");
    const isDate = (text) => /^\d{4}-\d{2}-\d{2}$/.test(text || "");
    if (isDate(from) && isDate(to)) return { kind: "custom", from, to };
    return { kind: "all" };
}

function periodToHash(period) {
    if (period.kind === "days") return `#days=${period.days}`;
    if (period.kind === "custom") return `#from=${period.from}&to=${period.to}`;
    return "#all";
}

/** The query parameters for /api/dashboard. */
function periodParams(period) {
    if (period.kind === "days") return { period: period.days };
    if (period.kind === "custom") return { from: period.from, to: period.to };
    return { period: "all" };
}

/** The period the server answered with (it may have tidied it, e.g. swapped from/to). */
function periodFromServer(period) {
    if (period.kind === "custom") return { kind: "custom", from: period.from, to: period.to };
    if (period.kind === "days") return { kind: "days", days: period.days };
    return { kind: "all" };
}

/** Marks the chosen period's button and shows its dates in the custom form. */
function renderPeriodPicker(period) {
    el("period-label").textContent = periodLabel(period);
    for (const button of el("periods").querySelectorAll("button")) {
        const days = button.dataset.days;
        const active = (period.kind === "days" && Number(days) === period.days)
            || (period.kind === "all" && days === "all") || (period.kind === "custom" && days === "custom");
        button.classList.toggle("active", active);
        button.setAttribute("aria-pressed", String(active));
    }
    el("custom-range").hidden = period.kind !== "custom" && el("custom-range").dataset.open !== "true";
    if (period.kind === "custom") {
        el("custom-from").value = period.from;
        el("custom-to").value = period.to;
    }
}

/** Wires the buttons and the custom form; {@code onChoose(period)} runs when a period is picked. */
function wirePeriodPicker(onChoose) {
    el("periods").addEventListener("click", (event) => {
        const button = event.target.closest("button");
        if (!button) return;
        const days = button.dataset.days;
        if (days === "custom") {
            const form = el("custom-range");
            form.dataset.open = "true";
            form.hidden = false;
            if (!el("custom-from").value) el("custom-from").value = dayKey(addDays(new Date(), -30));
            if (!el("custom-to").value) el("custom-to").value = dayKey(new Date());
            el("custom-from").focus();
        } else {
            el("custom-range").dataset.open = "false";
            onChoose(days === "all" ? { kind: "all" } : { kind: "days", days: Number(days) });
        }
    });
    el("custom-range").addEventListener("submit", (event) => {
        event.preventDefault();
        onChoose({ kind: "custom", from: el("custom-from").value, to: el("custom-to").value });
    });
}
