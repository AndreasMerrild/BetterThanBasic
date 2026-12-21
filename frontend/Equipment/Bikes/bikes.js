"use strict";

// The Bikes panel of the equipment page: choosing the bike whose equipment is shown, its name, putting it in
// use for new rides, and adding one. Bikes are the main group: all equipment but indoor/outdoor belongs to one.

/** Puts bikes.html in the page, once. */
const bikesReady = loadPart("bikes", "Bikes/bikes.html");

/**
 * Shows the bikes [{id, name, inUse}] with {@code shown} (one of them, or undefined without bikes) chosen.
 * {@code on} holds what to run: {@code show(id)} when another bike is chosen, {@code use(bike)} to put the
 * shown one in use, {@code rename(bike, name)} when its name is changed, {@code delete(bike)} to delete it
 * (after asking) and {@code add(name)}, which answers
 * whether the bike was added.
 */
async function renderBikes(bikes, shown, on) {
    try {
        await bikesReady;
    } catch (error) {
        showToast(`Could not show the bikes: ${error.message}`);
        return;
    }
    el("bikes-empty").hidden = bikes.length > 0;
    const focused = document.activeElement?.dataset.bikeId; // the buttons are drawn again
    el("bike-choices").replaceChildren(...bikes.map((bike) => {
        const button = el("bike-choice").content.firstElementChild.cloneNode(true);
        button.dataset.bikeId = bike.id;
        button.setAttribute("aria-pressed", String(bike === shown));
        button.querySelector(".bike-label").textContent = bike.name; // typed by the user, so only as text
        button.querySelector(".bike-badge").hidden = !bike.inUse;
        button.addEventListener("click", () => on.show(bike.id));
        return button;
    }));
    if (focused) document.querySelector(`#bike-choices [data-bike-id="${CSS.escape(focused)}"]`)?.focus();

    el("bike-details").hidden = !shown;
    if (shown) {
        const name = el("bike-name");
        name.value = shown.name;
        name.onchange = () => {
            if (name.reportValidity()) on.rename(shown, name.value);
        };
        el("bike-use").hidden = shown.inUse;
        el("bike-used").hidden = !shown.inUse;
        el("bike-use").onclick = () => on.use(shown);
        el("bike-delete").onclick = () => on.delete(shown);
    }

    el("bike-form").hidden = false; // it works from here on
    el("bike-form").onsubmit = async (event) => {
        event.preventDefault();
        const button = el("bike-form").querySelector("button");
        button.disabled = true;
        if (await on.add(el("new-bike-name").value)) el("bike-form").reset();
        button.disabled = false;
    };
}
