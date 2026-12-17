"use strict";

// The Chains panel of the equipment page: the athlete's chains, choosing the one in use, stating the
// km already on them and whether (and when last) they were waxed, and adding one.

/**
 * Shows the chains [{id, name, km, inUse, waxed, lastWaxed}]. {@code on} holds what to run:
 * {@code use(id)} when another chain is chosen, {@code km(chain, km)} when its km are changed and
 * {@code wax(chain, {waxed, lastWaxed})} when its waxing is.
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
        const wax = waxFields(chain, chain.name, (answer) => on.wax(chain, answer));
        row.append(choice, wax.element, chainKm(chain, on.km));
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

/**
 * A "Waxed" tick box with the date of last waxing next to it, shown only while it is ticked. The date
 * starts as today, and one that is missing or in the future is not valid. {@code onChange} (left out in
 * the form, which is sent as a whole) runs with each new answer. Returns {element, answer}, where
 * answer() is {waxed, lastWaxed}, lastWaxed being "YYYY-MM-DD", or "" when it is not waxed.
 */
function waxFields({ waxed = false, lastWaxed = null }, chainName, onChange) {
    const today = dayKey(new Date());
    const box = document.createElement("input");
    box.type = "checkbox";
    box.checked = waxed;
    box.setAttribute("aria-label", `${chainName} is waxed`);
    const date = document.createElement("input");
    date.type = "date";
    date.required = true;
    date.min = "2000-01-01";
    date.max = today;
    date.value = lastWaxed || today;
    date.setAttribute("aria-label", `${chainName} was last waxed on`);

    const boxLabel = document.createElement("label");
    boxLabel.className = "chain-waxed";
    boxLabel.append(box, "Waxed");
    const dateLabel = document.createElement("label");
    dateLabel.className = "chain-last-waxed";
    dateLabel.append("last waxed", date);
    const element = document.createElement("div");
    element.className = "chain-wax";
    element.append(boxLabel, dateLabel);

    const answer = () => ({ waxed: box.checked, lastWaxed: box.checked ? date.value : "" });
    const showDate = () => {
        dateLabel.hidden = !box.checked;
        date.disabled = !box.checked; // so a form does not check a date that is not shown
    };
    showDate();
    box.addEventListener("change", () => {
        showDate();
        if (onChange) onChange(answer());
    });
    if (onChange) saveDateWhenDone(date, chainName, () => onChange(answer()));
    return { element, answer };
}

/**
 * Runs {@code save} when a new date was chosen: right away from the calendar, but a typed one only on
 * Enter or on leaving the field, as "31" passes through "3". A date that is not valid is put back.
 */
function saveDateWhenDone(date, chainName, save) {
    let saved = date.value;
    let typing = false;
    const finish = () => {
        typing = false;
        if (!date.checkValidity()) {
            showToast(`${chainName}: ${date.validationMessage}`);
            date.value = saved;
        } else if (date.value !== saved) {
            saved = date.value;
            save();
        }
    };
    date.addEventListener("pointerdown", () => { typing = false; });
    date.addEventListener("keydown", (event) => {
        if (event.key === "Enter") finish();
        else typing = true;
    });
    date.addEventListener("change", () => { if (!typing) finish(); });
    date.addEventListener("blur", finish);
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
        wax = waxFields({}, "The new chain");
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
