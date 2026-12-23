"use strict";

// Setting up a service: the steps to do there, as told by the server, and the fields with what that gives. It is
// done once for all athletes. The server never sends a saved secret back, only that there is one.

/** Puts setup.html (the template) in the page, once. */
const setupReady = loadPart("setup-part", "Setup/setup.html");

/**
 * The form to set up {@code service}, with {@code redirectAddress} filled in the first time.
 * {@code onSave({redirectAddress, clientId, clientSecret})} answers whether it was saved; without
 * {@code onCancel} there is no Cancel button.
 */
function setupForm(service, redirectAddress, onSave, onCancel) {
    const form = el("setup-template").content.firstElementChild.cloneNode(true);
    form.querySelector(".setup-steps").replaceChildren(...service.setupSteps.map((step) => {
        const item = document.createElement("li");
        item.textContent = step;
        return item;
    }));
    const link = form.querySelector(".setup-link a");
    link.href = service.developerSite;
    link.textContent = `Open ${service.name}'s developer site`;

    const { elements } = form;
    elements.redirectAddress.value = service.app?.redirectAddress ?? redirectAddress;
    elements.clientId.value = service.app?.clientId ?? "";
    elements.clientSecret.placeholder = service.app?.hasSecret ? "Saved. Leave empty to keep it" : "Leave empty if it has none";

    const save = form.querySelector("button[type=submit]");
    form.addEventListener("submit", async (event) => {
        event.preventDefault();
        save.disabled = true;
        const saved = await onSave(Object.fromEntries(new FormData(form)));
        if (!saved) save.disabled = false; // when saved, the panel was drawn again
    });
    const cancel = form.querySelector(".setup-cancel");
    cancel.hidden = !onCancel;
    cancel.addEventListener("click", onCancel);
    return form;
}
