"use strict";

// The "Equipment in use" card of the home page: the bike, chain, wheelset and tyres in use now. The server works out
// the distances and the days since the last waxing and sealant (/api/equipment/in-use); this only shows them.

/** Puts equipment-in-use.html in the page, once. */
const equipmentInUseReady = loadPart("equipment-in-use", "EquipmentInUse/equipment-in-use.html");

/** Fills one row; {@code part} is {name, …} or null when none is in use. */
function showPartInUse(id, part, km, note) {
    el(`in-use-${id}`).textContent = part ? part.name : "None in use"; // typed by the user, so only as text
    el(`in-use-${id}-km`).textContent = part ? `${fixed(km, 1)} km` : "";
    el(`in-use-${id}-note`).textContent = part ? note : "";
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
            sinceWax ? `since last wax · waxed ${daysAgo(sinceWax.days)}` : "in total");
        showPartInUse("wheel", wheel, wheel?.totalKm, "in total");
        showPartInUse("tyre", tyre, tyre?.totalKm,
            tyre?.sealantDays == null ? "in total" : `in total · sealant added ${daysAgo(tyre.sealantDays)}`);
    } catch (error) {
        showToast(`Could not load the equipment in use: ${error.message}`);
    }
}
