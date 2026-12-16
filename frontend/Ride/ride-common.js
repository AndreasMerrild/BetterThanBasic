"use strict";

// Shared by the ride page's parts: which ride is shown, the tabs (panes) and small helpers.
// Loaded before every part; ride.js (loaded last) starts the page.

const rideId = new URLSearchParams(location.search).get("id");

/** This ride's API path, e.g. rideApiPath("/laps") → /api/activities/<id>/laps. */
function rideApiPath(suffix = "") {
    return `/api/activities/${encodeURIComponent(rideId)}${suffix}`;
}

// ---------- Panes (the tabs: Summary | Graphs | Laps | Equipment) ----------
// Each pane's own file registers itself, so a new tab only needs its folder, a tab button and a
// section in ride.html, and a registerPane() call.

/** name → { elementId, load(), onResize(visible) } */
const ridePanes = {};
/** Panes already loaded; ride.js loads a pane the first time its tab is shown. */
const loadedPanes = new Set();

/**
 * Adds a tab pane. {@code load} fetches and draws it the first time it is shown; {@code onResize}
 * runs (with whether the pane is showing) after the window changed size.
 */
function registerPane(name, { elementId, load, onResize = () => {} }) {
    ridePanes[name] = { elementId, load, onResize };
}

/** Makes a pane load again the next time it is shown (after its data changed, or it failed to load). */
function forgetPane(name) {
    loadedPanes.delete(name);
}

// ---------- The FTP / CP that IF and TSS are measured against ----------
// The server works it out per ride from the best efforts in the look-back (Athlete settings, 90 days
// by default) up to the ride, as FTP or CP following the zones setting; the head unit's FTP is the fallback.

/** Short label, e.g. "CP (90 d)" or "FTP (head unit)". */
function thresholdLabel(threshold) {
    if (!threshold) return "FTP / CP";
    if (threshold.source === "head unit") return "FTP (head unit)";
    return `${threshold.kind} (${threshold.days ? `${threshold.days} d` : "all rides"})`;
}

/** One sentence on what IF and TSS are measured against. */
function thresholdSentence(threshold) {
    if (!threshold) {
        return "IF and TSS need an FTP or CP: the rides before this one have no efforts to work one out from, "
            + "and the head unit stored no FTP.";
    }
    if (threshold.source === "head unit") {
        return `IF and TSS use the FTP from the head unit (${threshold.watts} W), as the rides before this one `
            + "have no efforts to work out your FTP/CP from.";
    }
    const name = threshold.kind === "CP" ? "Critical Power" : "FTP";
    const span = threshold.days ? `the ${threshold.days} days` : "all rides";
    return `IF and TSS use your ${name} of ${threshold.watts} W, from your best efforts in ${span} up to this ride.`;
}

/** "51 / 49" from the left leg's share in percent. */
function balanceText(left) {
    return left == null ? null : `${Math.round(left)} / ${Math.round(100 - left)}`;
}
