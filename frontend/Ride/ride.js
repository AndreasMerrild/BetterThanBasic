"use strict";

// Ride page: one training's numbers and graphs. Opened as ride.html?id=<ride id>.
// The server provides the ride's summary, its neighbours and the ready-to-draw graph data.
// This file only runs the page: the title, Previous/Next, the tabs, resizing and keys. The parts
// live in the folders next to it (Stats, Summary, Graphs, Laps, Equipment) and register their tab themselves
// (see ride-common.js); Delete holds the Delete ride button. Loaded last, so every part is there when it starts.

/** Points a previous/next button at a neighbouring training, or disables it at either end. */
function linkNeighbour(elementId, neighbourId) {
    const link = el(elementId);
    if (neighbourId != null) {
        link.dataset.base = rideUrl(neighbourId);
        link.href = link.dataset.base + location.hash; // stay on the same tab
        link.classList.remove("disabled");
    } else {
        delete link.dataset.base;
        link.removeAttribute("href");
        link.classList.add("disabled");
    }
}

/** Fetches the ride's summary and neighbours, and fills in everything above the tabs. */
async function loadRide() {
    const { ride, previousId, nextId } = await apiGet(rideApiPath());
    const start = new Date(ride.start);
    document.title = `BetterThanBasic · Ride ${dayKey(start)}`;
    el("ride-title").textContent = `Ride · ${timeOfDay.format(start)} · ${longDate.format(start)}`;
    el("ride-sub").textContent = ride.manual ? "Entered by hand" : ride.device || "";
    el("back").href = calendarUrl(start);
    el("calendar-link").href = calendarUrl(start);
    linkNeighbour("prev-ride", previousId);
    linkNeighbour("next-ride", nextId);
    renderStats(ride);
    el("delete-ride").hidden = false; // Delete/ride-delete.js; only for a ride that is there
}

// ---------- Tabs ----------

/** The tab in the address (#graphs, #laps, #equipment); none = Summary, the default. */
function currentPane() {
    const name = location.hash.slice(1);
    return name in ridePanes && name !== "summary" ? name : "summary";
}

/** Shows one pane, loads its data the first time, and keeps Previous/Next on the same tab. */
function showPane(name) {
    for (const [pane, { elementId }] of Object.entries(ridePanes)) {
        const selected = pane === name;
        el(elementId).hidden = !selected;
        const tab = el(`tab-${pane}`);
        tab.setAttribute("aria-selected", String(selected));
        tab.tabIndex = selected ? 0 : -1;
    }
    history.replaceState(null, "", name === "summary" ? location.pathname + location.search : `#${name}`);
    for (const id of ["prev-ride", "next-ride"]) {
        const link = el(id);
        if (link.dataset.base) link.href = link.dataset.base + location.hash;
    }
    if (!loadedPanes.has(name)) {
        loadedPanes.add(name);
        ridePanes[name].load();
    }
}

for (const tab of document.querySelectorAll(".ride-tabs [role=tab]")) {
    tab.addEventListener("click", () => showPane(tab.dataset.pane));
}

// ---------- Page events ----------

// After new settings or uploads, fetch the ride and its neighbours again.
setupAthleteMenu(() => loadRide());

let resizeTimer;
window.addEventListener("resize", () => {
    clearTimeout(resizeTimer);
    // Graphs are drawn with one point per pixel, so each pane decides what a new width needs.
    resizeTimer = setTimeout(() => {
        for (const { elementId, onResize } of Object.values(ridePanes)) onResize(!el(elementId).hidden);
    }, 200);
});

document.addEventListener("keydown", (event) => {
    // Arrow keys move the cursor while typing (notes, distance), so only switch rides outside text fields.
    if (event.target.closest("input, textarea, select, [contenteditable]")) return;
    if (event.altKey || event.ctrlKey || event.metaKey || event.shiftKey) return;
    const target = { ArrowLeft: "prev-ride", ArrowRight: "next-ride" }[event.key];
    if (target && el(target).href) location.href = el(target).href;
});

async function init() {
    try {
        await loadRide();
    } catch (error) {
        el("ride-title").textContent = error.message === "No such training" ? "Training not found"
            : `Could not load the training: ${error.message}`;
        return;
    }
    try {
        // With rides from the athlete's own folder, the server needs this ride's file to show it in full.
        await sendSessionRideFile(rideId);
    } catch (error) {
        showToast(`Could not read this ride's file from your folder: ${error.message}`, { sticky: true });
    }
    showPane(currentPane());
}

init();
