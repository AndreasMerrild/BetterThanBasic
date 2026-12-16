"use strict";

// The "Km since last waxing" part of the equipment page. The server adds up the rides (sinceWax in
// /api/equipment); this only shows the result.

const waxDay = new Intl.DateTimeFormat(undefined, { day: "numeric", month: "short", year: "numeric" });

/** Puts since-wax.html in the page, once. */
const sinceWaxReady = loadPart("since-wax", "SinceWax/since-wax.html");

/** Shows the waxed chains among [{name, lastWaxed, sinceWax: {km, rides}}]; sinceWax is null for the others. */
async function renderSinceWax(chains) {
    try {
        await sinceWaxReady;
    } catch (error) {
        showToast(`Could not show the km since waxing: ${error.message}`);
        return;
    }
    const waxed = chains.filter((chain) => chain.sinceWax);
    el("since-wax-empty").hidden = waxed.length > 0;
    el("since-wax-table").hidden = waxed.length === 0;
    el("since-wax-rows").replaceChildren(...waxed.map((chain) => {
        const row = el("since-wax-row").content.cloneNode(true);
        row.querySelector(".since-wax-chain").textContent = chain.name;
        row.querySelector(".since-wax-date").textContent = waxDay.format(parseKey(chain.lastWaxed));
        row.querySelector(".since-wax-rides").textContent = chain.sinceWax.rides;
        row.querySelector(".since-wax-km").textContent = `${fixed(chain.sinceWax.km, 1)} km`;
        return row;
    }));
}
