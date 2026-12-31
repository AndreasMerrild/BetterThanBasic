"use strict";

// The Chains panel of the equipment page: the chains of the shown bike, choosing the one in use, their total
// km (the km stated plus the rides with them since, from the server), whether (and when last) they
// were waxed, adding one and deleting one.

/** The tick box with a date (see DatedTick/) for waxing. */
const WAXED = { tick: "waxed", date: "lastWaxed", label: "Waxed", dateLabel: "last waxed" };

/**
 * Shows the chains [{id, name, km, kmSince, totalKm, ridden, inUse, waxed, lastWaxed}]. {@code on} holds
 * what to run: {@code use(id)} when another chain is chosen, {@code km(chain, km)} when its total km are
 * changed (answering the saved chain), {@code wax(chain, {waxed, lastWaxed})} when its waxing is, and
 * {@code delete(chain)} to delete it (after asking).
 */
function renderChains(chains, on) {
    el("chains-empty").hidden = chains.length > 0;
    el("chains").replaceChildren(...chains.map((chain) => {
        const row = document.createElement("div");
        row.className = "chain";
        row.dataset.chainId = chain.id; // where SinceWax/ puts the km since waxing
        const choice = document.createElement("label");
        choice.className = "chain-choice";
        const input = document.createElement("input");
        input.type = "radio";
        input.name = "chain-in-use";
        input.value = chain.id;
        input.checked = chain.inUse;
        input.addEventListener("change", () => on.use(chain.id));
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
        const wax = datedTick(WAXED, chain, chain.name, (answer) => on.wax(chain, answer));
        const remove = document.createElement("button");
        remove.type = "button";
        remove.className = "chain-delete";
        remove.textContent = "Delete";
        remove.setAttribute("aria-label", `Delete ${chain.name}`);
        remove.addEventListener("click", () => on.delete(chain));
        row.append(choice, wax.element, chainKm(chain, on.km), remove);
        return row;
    }));
}

/**
 * The km on a chain (or another {@code kind} of part, e.g. a wheelset: Wheels/ and Tyres/ use this too) in total,
 * from the server: the km stated plus the rides with it since. A field that saves a changed total as the new
 * starting point; {@code onKm} answers the part as saved, or nothing.
 */
function chainKm(chain, onKm, kind = "chain") {
    const wrapper = document.createElement("label");
    wrapper.className = "chain-km";
    const input = document.createElement("input");
    input.type = "number";
    input.min = "0";
    input.max = "100000";
    input.step = "any";
    input.value = String(Math.round(chain.totalKm * 10) / 10);
    input.setAttribute("aria-label", `Total km on ${chain.name}`);
    input.title = totalKmNote(chain, kind);
    input.addEventListener("change", async () => {
        if (!input.reportValidity()) return;
        const saved = await onKm(chain, input.value);
        if (saved) input.title = totalKmNote(saved, kind);
    });
    wrapper.append(input, "km");
    return wrapper;
}

/** Where the total comes from: the km stated plus the rides since, or before that but chosen for it since. */
function totalKmNote({ km, kmSince, ridden }, kind) {
    const stated = `${fixed(km, 1)} km stated on ${longDate.format(new Date(kmSince))}`;
    const since = ridden.rides === 0 ? `no rides with this ${kind} since`
        : `plus ${fixed(ridden.km, 1)} km on ${ridden.rides} ${ridden.rides === 1 ? "ride" : "rides"} ridden or chosen for it since`;
    return `${stated}, ${since}. Type the total to start again from it.`;
}

/**
 * Wires the "Add chain" form; {@code onAdd} gets {name, km, waxed, lastWaxed} and answers whether the
 * chain was added.
 */
function wireChainForm(onAdd) {
    const form = el("chain-form");
    const name = el("chain-name");
    let wax;
    const clear = () => {
        form.reset();
        wax = datedTick(WAXED, {}, "The new chain");
        el("chain-start-wax").replaceChildren(wax.element);
    };
    clear();
    form.addEventListener("submit", async (event) => {
        event.preventDefault();
        const button = form.querySelector("button");
        button.disabled = true;
        if (await onAdd({ name: name.value, km: el("chain-start-km").value, ...wax.answer() })) clear();
        button.disabled = false;
        name.focus();
    });
}
