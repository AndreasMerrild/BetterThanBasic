"use strict";

// The Chains panel of the equipment page: the athlete's chains, choosing the one in use, stating the
// km already on them, and adding one.

/**
 * Shows the chains [{id, name, km, inUse}]; {@code onUse} runs with the id of a newly chosen chain and
 * {@code onKm} with a chain and the km typed in for it.
 */
function renderChains(chains, onUse, onKm) {
    el("chains-empty").hidden = chains.length > 0;
    el("chains").replaceChildren(...chains.map((chain) => {
        const row = document.createElement("div");
        row.className = "chain";
        const choice = document.createElement("label");
        choice.className = "chain-choice";
        const input = document.createElement("input");
        input.type = "radio";
        input.name = "chain-in-use";
        input.value = chain.id;
        input.checked = chain.inUse;
        input.addEventListener("change", () => onUse(chain.id));
        const name = document.createElement("span");
        name.className = "chain-name";
        name.textContent = chain.name; // typed by the user, so it goes in as text only
        choice.append(input, name);
        if (chain.inUse) {
            const badge = document.createElement("span");
            badge.className = "chain-badge";
            badge.textContent = "In use";
            choice.append(badge);
        }
        row.append(choice, chainKm(chain, onKm));
        return row;
    }));
}

/** The km already on a chain, in a field that saves when it is changed. */
function chainKm(chain, onKm) {
    const wrapper = document.createElement("label");
    wrapper.className = "chain-km";
    const input = document.createElement("input");
    input.type = "number";
    input.min = "0";
    input.max = "100000";
    input.step = "any";
    input.value = String(chain.km);
    input.setAttribute("aria-label", `Km already on ${chain.name}`);
    input.title = "Km already on the chain";
    input.addEventListener("change", () => {
        if (input.reportValidity()) onKm(chain, input.value);
    });
    wrapper.append(input, "km");
    return wrapper;
}

/** Wires the "Add chain" form; {@code onAdd} gets the name and km and answers whether the chain was added. */
function wireChainForm(onAdd) {
    const form = el("chain-form");
    const name = el("chain-name");
    form.addEventListener("submit", async (event) => {
        event.preventDefault();
        const button = form.querySelector("button");
        button.disabled = true;
        if (await onAdd(name.value, el("chain-start-km").value)) form.reset();
        button.disabled = false;
        name.focus();
    });
}
