"use strict";

// The "Equipment in use" card of the home page: the bike, chain, wheelset and tyres in use now. The server works out
// the distances and the days since the last waxing (/api/equipment/in-use); this only shows them.

/** Puts equipment-in-use.html in the page, once. */
const equipmentInUseReady = loadPart("equipment-in-use", "EquipmentInUse/equipment-in-use.html");

/** Fills one row; {@code part} is {name, …} or null when none is in use. */
function showPartInUse(id, part, km, note) {
    el(`in-use-${id}`).textContent = part ? part.name : "None in use"; // typed by the user, so only as text
    el(`in-use-${id}-km`).textContent = part ? `${fixed(km, 1)} km` : "";
    el(`in-use-${id}-note`).textContent = part ? note : "";
}

/** "waxed today", "waxed yesterday" or "waxed 8 days ago". */
function waxedAgo(days) {
    if (days === 0) return "waxed today";
    return days === 1 ? "waxed yesterday" : `waxed ${days} days ago`;
}

/** Fetches and shows the equipment in use; runs again after the athlete settings change. */
async function loadEquipmentInUse() {
    try {
        await equipmentInUseReady;
        const { bike, chain, wheel, tyre } = await apiGet("/api/equipment/in-use");
        el("in-use-empty").hidden = bike != null;
        el("in-use-equipment").hidden = bike == null;
        el("in-use-bike").textContent = bike ?? "";
        const sinceWax = chain?.sinceWax;
        showPartInUse("chain", chain, sinceWax ? sinceWax.km : chain?.totalKm,
            sinceWax ? `since last wax · ${waxedAgo(sinceWax.days)}` : "in total");
        showPartInUse("wheel", wheel, wheel?.totalKm, "in total");
        showPartInUse("tyre", tyre, tyre?.totalKm, "in total");
    } catch (error) {
        showToast(`Could not load the equipment in use: ${error.message}`);
    }
}
