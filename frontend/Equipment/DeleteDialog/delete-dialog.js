"use strict";

// The popup that asks whether a bike or chain should really be deleted. The server works out what the
// deletion would do (/api/equipment/deletion); this turns those numbers into sentences and asks.

/** Puts delete-dialog.html in the page, once. */
const deleteDialogReady = loadPart("delete-dialog-part", "DeleteDialog/delete-dialog.html");

/** "1 ride" or "3 rides". */
function rideCount(count) {
    return `${count} ${count === 1 ? "ride" : "rides"}`;
}

/** "A", "A and B" or "A, B and C". */
function nameList(names) {
    return names.length < 2 ? names.join("") : `${names.slice(0, -1).join(", ")} and ${names.at(-1)}`;
}

/**
 * What happens to the rides that counted for it, from [{name, rides}] (name null for none): "will have no chain"
 * when they all go the same way, else e.g. "2 rides will have no bike and 1 ride will count for Gravel".
 */
function ridesAfterwards(kind, afterwards) {
    const outcome = (name) => (name == null ? `will have no ${kind}` : `will count for ${name}`);
    if (afterwards.length === 1) return outcome(afterwards[0].name);
    return nameList(afterwards.map(({ name, rides }) => `${rideCount(rides)} ${outcome(name)}`));
}

/** The sentences of the popup, from what the server says the deletion does. */
function deletionEffects(deletion) {
    const effects = [];
    if (deletion.kind === "bike") {
        effects.push(deletion.chains.length === 0 ? "It has no chains."
            : `Its ${deletion.chains.length === 1 ? "chain" : "chains"} ${nameList(deletion.chains)} `
              + `${deletion.chains.length === 1 ? "is" : "are"} deleted too, with their km and waxing.`);
        if (deletion.inUse) effects.push("It is the bike in use: new rides will have no bike until you put another one in use.");
    } else {
        effects.push(`Its ${Math.round(deletion.totalKm * 10) / 10} km and its waxing are deleted.`);
        if (deletion.inUse) {
            effects.push(`It is the chain in use on ${deletion.bike}: new rides there will have no chain until you put another one in use.`);
        }
    }
    effects.push(deletion.rides === 0 ? `No rides counted for it.`
        : `${deletion.rides === 1 ? "The ride that counted for it is" : `The ${deletion.rides} rides that counted for it are`} `
          + `kept, but ${ridesAfterwards(deletion.kind, deletion.afterwards)}.`);
    return effects;
}

/** Asks whether to delete, telling what {@code deletion} (from the server) does; answers true for Delete. */
async function confirmDeletion(deletion) {
    await deleteDialogReady;
    const dialog = el("delete-dialog");
    el("delete-dialog-title").textContent = `Delete the ${deletion.kind} ${deletion.name}?`; // only as text
    el("delete-dialog-effects").replaceChildren(...deletionEffects(deletion).map((effect) => {
        const item = document.createElement("li");
        item.textContent = effect;
        return item;
    }));
    el("delete-dialog-confirm").textContent = `Delete ${deletion.kind}`;
    dialog.returnValue = "";
    dialog.showModal();
    return new Promise((resolve) => {
        dialog.addEventListener("close", () => resolve(dialog.returnValue === "delete"), { once: true });
    });
}
