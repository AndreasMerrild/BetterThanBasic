"use strict";

// The km since last waxing, shown in each waxed chain's row of the Chains panel, right after its km.
// The server adds up the rides (sinceWax in /api/equipment); this only shows the result.

/** Puts since-wax.html (the template) in the page, once. */
const sinceWaxReady = loadPart("since-wax-parts", "SinceWax/since-wax.html");

/**
 * Shows the km since waxing at the end of each chain's row (found by its data-chain-id) among
 * [{id, sinceWax: {km, rides}}]; sinceWax is null for a chain that is not waxed, which gets an empty space.
 * Runs again after a change, without drawing the chain rows again.
 */
async function renderSinceWax(chains) {
    try {
        await sinceWaxReady;
    } catch (error) {
        showToast(`Could not show the km since waxing: ${error.message}`);
        return;
    }
    for (const chain of chains) {
        const row = document.querySelector(`#chains .chain[data-chain-id="${CSS.escape(chain.id)}"]`);
        if (!row) continue;
        row.querySelector(".since-wax")?.remove();
        const part = el("since-wax-template").content.firstElementChild.cloneNode(true);
        if (chain.sinceWax) {
            const { km, rides } = chain.sinceWax;
            part.querySelector(".since-wax-km").textContent = `${fixed(km, 1)} km`;
            part.querySelector(".since-wax-rides").textContent = `(${rides} ${rides === 1 ? "ride" : "rides"})`;
        } else {
            part.classList.add("since-wax-none"); // an empty space, so the rows still line up
        }
        row.querySelector(".chain-km").after(part); // right after the km
    }
}
