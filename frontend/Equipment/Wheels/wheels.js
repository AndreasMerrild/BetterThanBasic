"use strict";

// The Wheels panel of the equipment page: the wheelsets of the shown bike, choosing the one in use, their
// total km (the km stated plus the rides with them since, from the server), the tyres on each (see
// WheelTyre/), adding one and deleting one.

/** Puts wheels.html in the page, once. */
const wheelsReady = loadPart("wheels-panel", "Wheels/wheels.html");

/**
 * Shows the wheelsets [{id, name, km, kmSince, totalKm, ridden, inUse, tyre}], with {@code tyres} (those of the same
 * bike) to choose the ones on each from. {@code on} holds what to run: {@code tyre(wheel, id)} for that ("" for none),
 * {@code use(id)} when another wheelset is chosen, {@code km(wheel, km)} when its total km are changed
 * (answering the saved wheelset), {@code delete(wheel)} to delete it (after asking) and {@code add({name, km})},
 * which answers whether the wheelset was added.
 */
async function renderWheels(wheels, tyres, on) {
    try {
        await Promise.all([wheelsReady, wheelTyreReady]);
    } catch (error) {
        showToast(`Could not show the wheels: ${error.message}`);
        return;
    }
    el("wheels-empty").hidden = wheels.length > 0;
    el("wheels").replaceChildren(...wheels.map((wheel) => {
        const row = document.createElement("div");
        row.className = "wheel";
        row.dataset.wheelId = wheel.id;
        const choice = document.createElement("label");
        choice.className = "wheel-choice";
        const input = document.createElement("input");
        input.type = "radio";
        input.name = "wheel-in-use";
        input.value = wheel.id;
        input.checked = wheel.inUse;
        input.addEventListener("change", () => on.use(wheel.id));
        const name = document.createElement("span");
        name.className = "wheel-name";
        name.textContent = wheel.name; // typed by the user, so it goes in as text only
        choice.append(input, name);
        if (wheel.inUse) {
            const badge = document.createElement("span");
            badge.className = "wheel-badge";
            badge.textContent = "In use";
            choice.append(badge);
        }
        const remove = document.createElement("button");
        remove.type = "button";
        remove.className = "wheel-delete";
        remove.textContent = "Delete";
        remove.setAttribute("aria-label", `Delete ${wheel.name}`);
        remove.addEventListener("click", () => on.delete(wheel));
        row.append(choice, wheelTyre(wheel, tyres, (id) => on.tyre(wheel, id)),
            chainKm(wheel, on.km, "wheelset"), remove); // the same km field as a chain's
        return row;
    }));

    const form = el("wheel-form");
    form.hidden = false; // it works from here on
    form.onsubmit = async (event) => {
        event.preventDefault();
        const button = form.querySelector("button");
        button.disabled = true;
        if (await on.add({ name: el("wheel-name").value, km: el("wheel-start-km").value })) form.reset();
        button.disabled = false;
        el("wheel-name").focus();
    };
}
