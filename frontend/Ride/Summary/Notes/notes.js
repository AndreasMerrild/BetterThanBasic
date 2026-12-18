"use strict";

// The rider's own notes on the training: a card in the Summary pane, saved by itself while typing.

const NOTES_SAVE_DELAY_MS = 800; // save this long after the last keystroke

const notesState = { saved: "", timer: null, saving: null };

/** The notes card, twice as wide as the metric cards, holding {@code text}. */
function notesCard(text) {
    notesState.saved = text;
    const card = document.createElement("section");
    card.className = "summary-group summary-notes";
    const heading = document.createElement("h2");
    const title = document.createElement("label");
    title.htmlFor = "ride-notes";
    title.textContent = "Notes";
    const status = document.createElement("span");
    status.className = "notes-status";
    status.id = "notes-status";
    status.setAttribute("aria-live", "polite");
    heading.append(title, status);
    const area = document.createElement("textarea");
    area.id = "ride-notes";
    area.maxLength = 20000;
    area.placeholder = "How did it feel? Weather, legs, sleep, what went well…";
    area.value = text;
    area.addEventListener("input", () => {
        setNotesStatus("");
        clearTimeout(notesState.timer);
        notesState.timer = setTimeout(saveNotes, NOTES_SAVE_DELAY_MS);
    });
    area.addEventListener("blur", saveNotes);
    card.append(heading, area);
    return card;
}

function setNotesStatus(text, isError = false) {
    const status = el("notes-status");
    if (!status) return;
    status.textContent = text;
    status.classList.toggle("error", isError);
}

/** Sends the notes when they differ from what is saved; {@code keepalive} lets it finish while the page closes. */
async function saveNotes({ keepalive = false } = {}) {
    clearTimeout(notesState.timer);
    const area = el("ride-notes");
    if (!area || area.value === notesState.saved) return;
    if (notesState.saving) await notesState.saving.catch(() => {}); // one save at a time, in order
    const text = area.value;
    if (text === notesState.saved) return;
    setNotesStatus("Saving…");
    notesState.saving = fetch(apiUrl(rideApiPath("/notes")), {
        method: "POST",
        headers: { ...WRITE_HEADERS, ...sessionHeaders(), "Content-Type": "text/plain; charset=utf-8" },
        body: text,
        keepalive,
    }).then(async (response) => {
        const result = await response.json().catch(() => ({}));
        if (!response.ok) throw new Error(result.error || `Server answered ${response.status}`);
        notesState.saved = text;
        if (area.value === text) setNotesStatus("Saved");
    });
    try {
        await notesState.saving;
    } catch (error) {
        setNotesStatus(`Not saved: ${error.message}`, true);
    }
}

// Save what was typed in the last moment before leaving the page.
window.addEventListener("pagehide", () => saveNotes({ keepalive: true }));
