"use strict";

// The Tyres panel of the equipment page: the sets of tyres of the shown bike, choosing the one in use, their
// total km (the km stated plus the rides with them since, from the server), adding one and deleting one.

/** Puts tyres.html in the page, once. */
const tyresReady = loadPart("tyres-panel", "Tyres/tyres.html");

/**
 * Shows the sets of tyres [{id, name, km, kmSince, totalKm, ridden, inUse}]. {@code on} holds what to run:
 * {@code use(id)} when another set of tyres is chosen, {@code km(tyre, km)} when its total km are changed
 * (answering the saved set of tyres), {@code delete(tyre)} to delete it (after asking) and {@code add({name, km})},
 * which answers whether the set of tyres was added.
 */
async function renderTyres(tyres, on) {
    try {
        await tyresReady;
    } catch (error) {
        showToast(`Could not show the tyres: ${error.message}`);
        return;
    }
    el("tyres-empty").hidden = tyres.length > 0;
    el("tyres").replaceChildren(...tyres.map((tyre) => {
        const row = document.createElement("div");
        row.className = "tyre";
        const choice = document.createElement("label");
        choice.className = "tyre-choice";
        const input = document.createElement("input");
        input.type = "radio";
        input.name = "tyre-in-use";
        input.value = tyre.id;
        input.checked = tyre.inUse;
        input.addEventListener("change", () => on.use(tyre.id));
        const name = document.createElement("span");
        name.className = "tyre-name";
        name.textContent = tyre.name; // typed by the user, so it goes in as text only
        choice.append(input, name);
        if (tyre.inUse) {
            const badge = document.createElement("span");
            badge.className = "tyre-badge";
            badge.textContent = "In use";
            choice.append(badge);
        }
        const remove = document.createElement("button");
        remove.type = "button";
        remove.className = "tyre-delete";
        remove.textContent = "Delete";
        remove.setAttribute("aria-label", `Delete ${tyre.name}`);
        remove.addEventListener("click", () => on.delete(tyre));
        row.append(choice, chainKm(tyre, on.km, "set of tyres"), remove); // the same km field as a chain's
        return row;
    }));

    const form = el("tyre-form");
    form.hidden = false; // it works from here on
    form.onsubmit = async (event) => {
        event.preventDefault();
        const button = form.querySelector("button");
        button.disabled = true;
        if (await on.add({ name: el("tyre-name").value, km: el("tyre-start-km").value })) form.reset();
        button.disabled = false;
        el("tyre-name").focus();
    };
}
