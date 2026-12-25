"use strict";

// Deleting the ride shown: the Delete ride button in the toolbar, and the popup that asks first. The server works out
// what the deletion does (/api/activities/<id>/deletion) and does it (…/delete); this only turns that into
// sentences, asks, and then goes back to the calendar, where the ride is gone. ride.js shows the button once the
// ride is loaded.

/** Puts ride-delete.html in the page, once. */
const rideDeleteReady = loadPart("ride-delete-part", "Delete/ride-delete.html");

/** "a", "a and b" or "a, b and c". */
function rideDeleteList(items) {
    return items.length < 2 ? items.join("") : `${items.slice(0, -1).join(", ")} and ${items.at(-1)}`;
}

/** The popup's {title, effects, warning, button}, from what the server says the deletion does. */
function rideDeletionText(deletion) {
    const files = rideDeleteList(deletion.files);
    if (deletion.inSession) {
        return {
            title: "Remove this ride from the session?",
            effects: [
                "The ride is removed from this session only.",
                `Its file ${files} stays in your folder, so the ride is back the next time you read the folder.`,
            ],
            warning: "Nothing is deleted from your computer.",
            button: "Remove ride",
        };
    }
    const effects = [deletion.files.length === 1
        ? `Its training file ${files} is deleted from the server.`
        : `Its ${deletion.files.length} training files ${files} (copies of the same ride) are deleted from the server.`];
    if (deletion.notes) effects.push("Your notes on it are deleted too.");
    const parts = [
        deletion.chain && `the chain ${deletion.chain}`,
        deletion.wheel && `the wheelset ${deletion.wheel}`,
        deletion.tyre && `the tyres ${deletion.tyre}`,
    ].filter(Boolean);
    if (parts.length && deletion.km > 0) {
        effects.push(`Its ${fixed(deletion.km, 1)} km no longer count for ${rideDeleteList(parts)}.`);
    }
    return { title: "Delete this ride?", effects, warning: "This cannot be undone.", button: "Delete ride" };
}

/**
 * Asks whether to delete, telling what {@code deletion} (from the server) does; answers true for the delete button.
 * Only one question is open at a time, as the button that asks is disabled until it is answered.
 */
async function confirmRideDeletion(deletion) {
    await rideDeleteReady;
    const dialog = el("ride-delete-dialog");
    const text = rideDeletionText(deletion);
    el("ride-delete-title").textContent = text.title;
    el("ride-delete-effects").replaceChildren(...text.effects.map((effect) => {
        const item = document.createElement("li");
        item.textContent = effect; // only as text: file and equipment names are the athlete's own
        return item;
    }));
    el("ride-delete-warning").textContent = text.warning;
    el("ride-delete-confirm").textContent = text.button;
    dialog.returnValue = "";
    dialog.showModal();
    return new Promise((resolve) => {
        dialog.addEventListener("close", () => resolve(dialog.returnValue === "delete"), { once: true });
    });
}

/** Asks first, then deletes the ride and goes back to the calendar, on the week the ride was in. */
async function deleteShownRide() {
    const button = el("delete-ride");
    button.disabled = true;
    try {
        const deletion = await apiGet(rideApiPath("/deletion"));
        if (!(await confirmRideDeletion(deletion))) return;
        await apiPost(rideApiPath("/delete"), { athlete: currentAthleteId() });
        location.replace(el("back").href); // replace: going back must not lead to the deleted ride's page
    } catch (error) {
        showToast(`Could not delete the ride: ${error.message}`);
    } finally {
        button.disabled = false;
    }
}

el("delete-ride").addEventListener("click", deleteShownRide);
