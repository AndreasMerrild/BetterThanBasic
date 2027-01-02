"use strict";

// The popup that asks whether a bike or one of its parts should really be deleted. The server works out what the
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
        const { chains, wheels, tyres } = deletion;
        if (chains.length + wheels.length + tyres.length === 0) effects.push("It has no chains, wheelsets or tyres.");
        if (chains.length > 0) {
            effects.push(chains.length === 1 ? `Its chain ${chains[0]} is deleted too, with its km and waxing.`
                : `Its chains ${nameList(chains)} are deleted too, with their km and waxing.`);
        }
        if (wheels.length > 0) {
            effects.push(wheels.length === 1 ? `Its wheelset ${wheels[0]} is deleted too, with its km.`
                : `Its wheelsets ${nameList(wheels)} are deleted too, with their km.`);
        }
        if (tyres.length > 0) effects.push(`Its tyres ${nameList(tyres)} are deleted too, with their km and tubeless setup.`);
        if (deletion.inUse) effects.push("It is the bike in use: new rides will have no bike until you put another one in use.");
    } else {
        const km = Math.round(deletion.totalKm * 10) / 10;
        const extra = { chain: " and its waxing", "set of tyres": " and its tubeless setup" }[deletion.kind] ?? "";
        effects.push(`Its ${km} km${extra} are deleted.`);
        if (deletion.tyre != null) effects.push(`The tyres on it, ${deletion.tyre}, are kept.`);
        if (deletion.wheel != null) effects.push(`The wheelset it is on, ${deletion.wheel}, is kept and has no tyres then.`);
        if (deletion.inUse) {
            effects.push(`It is the ${deletion.kind} in use on ${deletion.bike}: new rides there will have no ${deletion.kind} `
                + "until you put another one in use.");
        }
    }
    effects.push(deletion.rides === 0 ? `No rides counted for it.`
        : `${deletion.rides === 1 ? "The ride that counted for it is" : `The ${deletion.rides} rides that counted for it are`} `
          + `kept, but ${ridesAfterwards(deletion.kind, deletion.afterwards)}.`);
    return effects;
}

/** Counts the questions asked, so an answer always belongs to the question it was given for. */
let deletionQuestions = 0;

/**
 * Asks whether to delete, telling what {@code deletion} (from the server) does; answers true for Delete. The
 * browser tells that the popup closed a moment later: when another question was asked meanwhile, that late
 * message must not count as an answer to it, nor give this question the other one's answer.
 */
async function confirmDeletion(deletion) {
    await deleteDialogReady;
    const dialog = el("delete-dialog");
    if (dialog.open) dialog.close("cancel"); // an earlier question that is still open is not answered with Delete
    const question = String(++deletionQuestions);
    dialog.dataset.question = question;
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
        const closed = () => {
            if (dialog.dataset.question !== question) { // another question was asked since: this one was not answered
                dialog.removeEventListener("close", closed);
                resolve(false);
            } else if (!dialog.open) { // not the late message of an earlier question, as this one is still open
                dialog.removeEventListener("close", closed);
                resolve(dialog.returnValue === "delete");
            }
        };
        dialog.addEventListener("close", closed);
    });
}
