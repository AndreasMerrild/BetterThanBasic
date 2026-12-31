"use strict";

// A tick box with a date next to it, shown only while it is ticked: whether a chain is waxed and when it last was,
// or whether tyres are tubeless and when the sealant was put in.

/** Puts dated-tick.html (the template) in the page, once; datedTick() works from then on. */
const datedTickReady = loadPart("dated-tick-parts", "DatedTick/dated-tick.html");

/**
 * A tick box with its date. {@code kind} is {tick, date, label, dateLabel}: the names of both values in {@code part}
 * (e.g. "waxed" and "lastWaxed") and the texts shown. The date starts as today when the part has none, and one that
 * is missing or in the future is not valid. {@code onChange} (left out in a form, which is sent as a whole) runs
 * with each new answer. Returns {element, answer}, where answer() is e.g. {waxed, lastWaxed}, the date being
 * "YYYY-MM-DD", or "" when the box is not ticked. {@code name} is that of the part, for messages.
 */
function datedTick(kind, part, name, onChange) {
    const element = el("dated-tick-template").content.firstElementChild.cloneNode(true);
    const [box, date] = element.querySelectorAll("input");
    const [boxText, dateText] = element.querySelectorAll("span");
    const dateLabel = element.querySelector(".dated-tick-date");
    const today = dayKey(new Date());
    boxText.textContent = kind.label;
    dateText.textContent = kind.dateLabel;
    box.setAttribute("aria-label", `${name}: ${kind.label}`);
    date.setAttribute("aria-label", `${name}: ${kind.dateLabel}`);
    box.checked = part[kind.tick] ?? false;
    date.max = today;
    date.value = part[kind.date] || today;

    const answer = () => ({ [kind.tick]: box.checked, [kind.date]: box.checked ? date.value : "" });
    const showDate = () => {
        dateLabel.hidden = !box.checked;
        date.disabled = !box.checked; // so a form does not check a date that is not shown
    };
    showDate();
    box.addEventListener("change", () => {
        showDate();
        if (onChange) onChange(answer());
    });
    if (onChange) saveDateWhenDone(date, name, () => onChange(answer()));
    return { element, answer };
}

/**
 * Runs {@code save} when a new date was chosen: right away from the calendar, but a typed one only on
 * Enter or on leaving the field, as "31" passes through "3". A date that is not valid is put back.
 */
function saveDateWhenDone(date, name, save) {
    let saved = date.value;
    let typing = false;
    const finish = () => {
        typing = false;
        if (!date.checkValidity()) {
            showToast(`${name}: ${date.validationMessage}`);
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
