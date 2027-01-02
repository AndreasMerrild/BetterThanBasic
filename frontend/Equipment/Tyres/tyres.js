"use strict";

// The Tyres panel of the equipment page: the sets of tyres of the shown bike, choosing the one in use, their
// total km (the km stated plus the rides with them since, from the server), whether they are tubeless
// and how long ago the sealant was added, adding one and deleting one.

/** Puts tyres.html in the page, once. */
const tyresReady = loadPart("tyres-panel", "Tyres/tyres.html");

/** The tick box with a date (see DatedTick/) for tubeless. */
const TUBELESS = { tick: "tubeless", date: "sealantDate", label: "Tubeless", dateLabel: "sealant added" };
/** The tubeless tick box in the form for new tyres; null until the form is first shown. */
let newTyreTubeless = null;

/** Empties the form for new tyres. */
function clearTyreForm() {
    el("tyre-form").reset();
    newTyreTubeless = datedTick(TUBELESS, {}, "The new tyres");
    el("tyre-start-tubeless").replaceChildren(newTyreTubeless.element);
}

/** The tubeless tick box, saving with {@code onTubeless}, and after it how long ago the sealant was added. */
function tubelessWithAge(tyre, onTubeless) {
    const age = document.createElement("span");
    age.className = "tyre-sealant-age";
    const showAge = ({ sealantDays }) => { age.textContent = sealantDays == null ? "" : daysAgo(sealantDays); };
    showAge(tyre);
    const tubeless = datedTick(TUBELESS, tyre, tyre.name, async (answer) => {
        const saved = await onTubeless(tyre, answer);
        if (saved) showAge(saved);
    });
    return [tubeless.element, age];
}

/**
 * Shows the sets of tyres [{id, name, km, kmSince, totalKm, ridden, inUse, wheel, tubeless, sealantDate,
 * sealantDays}], wheel being the name of the wheelset they are on, or null.
 * {@code on} holds what to run: {@code use(id)} when another set of tyres is chosen, {@code km(tyre, km)} when its
 * total km are changed (answering the saved set of tyres), {@code tubeless(tyre, {tubeless, sealantDate})} when that
 * is changed (likewise), {@code delete(tyre)} to delete it (after asking) and
 * {@code add({name, km, tubeless, sealantDate})}, which answers whether the set of tyres was added.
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
        if (tyre.wheel != null) {
            const wheel = document.createElement("span");
            wheel.className = "tyre-wheel";
            wheel.textContent = `on ${tyre.wheel}`; // also typed by the user
            name.append(wheel);
        }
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
        row.append(choice, ...tubelessWithAge(tyre, on.tubeless), chainKm(tyre, on.km, "set of tyres"), remove);
        return row;
    }));

    const form = el("tyre-form");
    if (!newTyreTubeless) clearTyreForm();
    form.hidden = false; // it works from here on
    form.onsubmit = async (event) => {
        event.preventDefault();
        const button = form.querySelector("button");
        button.disabled = true;
        const tyre = { name: el("tyre-name").value, km: el("tyre-start-km").value, ...newTyreTubeless.answer() };
        if (await on.add(tyre)) clearTyreForm();
        button.disabled = false;
        el("tyre-name").focus();
    };
}
