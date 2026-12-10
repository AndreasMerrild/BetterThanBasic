"use strict";

// Helpers shared by the calendar (app.js) and the ride page (ride.js).

const el = (id) => document.getElementById(id);

// ---------- Dates (all local time) ----------

function startOfWeek(date) {
    const d = new Date(date.getFullYear(), date.getMonth(), date.getDate());
    d.setDate(d.getDate() - ((d.getDay() + 6) % 7));
    return d;
}

function addDays(date, days) {
    const d = new Date(date);
    d.setDate(d.getDate() + days);
    return d;
}

/** "YYYY-MM-DD" for a local date. */
function dayKey(date) {
    const pad = (n) => String(n).padStart(2, "0");
    return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

function parseKey(key) {
    const [y, m, d] = key.split("-").map(Number);
    return new Date(y, m - 1, d);
}

const shortDate = new Intl.DateTimeFormat(undefined, { day: "numeric", month: "short" });
const longDate = new Intl.DateTimeFormat(undefined, { weekday: "long", day: "numeric", month: "long", year: "numeric" });
const timeOfDay = new Intl.DateTimeFormat(undefined, { hour: "2-digit", minute: "2-digit" });
const monthYear = new Intl.DateTimeFormat(undefined, { month: "long", year: "numeric" });

// ---------- Numbers ----------

function formatDuration(seconds) {
    if (seconds == null) return null;
    const h = Math.floor(seconds / 3600);
    const m = Math.floor((seconds % 3600) / 60);
    return h > 0 ? `${h}h:${String(m).padStart(2, "0")}m` : `${m}m:${String(Math.round(seconds % 60)).padStart(2, "0")}s`;
}

function fixed(value, digits = 0) {
    return value == null ? null : value.toFixed(digits);
}

function escapeHtml(text) {
    return String(text).replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
}

// ---------- Athlete + data ----------

const ATHLETE_STORAGE_KEY = "betterthanbasic.athlete";

/**
 * The athlete whose data the page shows: ?athlete= in the address wins (so ride links keep pointing
 * at the right person), otherwise the last one chosen in the menu, otherwise the default athlete.
 */
function currentAthleteId() {
    const fromUrl = new URLSearchParams(location.search).get("athlete");
    if (fromUrl) {
        localStorage.setItem(ATHLETE_STORAGE_KEY, fromUrl);
        return fromUrl;
    }
    return localStorage.getItem(ATHLETE_STORAGE_KEY) || "default";
}

/** The viewer's time zone, so the server groups rides by the right local day. */
const TIME_ZONE = Intl.DateTimeFormat().resolvedOptions().timeZone;

/** An API address for the current athlete, e.g. apiUrl("/api/calendar", { weeks: 4 }). */
function apiUrl(path, params = {}) {
    return `${path}?${new URLSearchParams({ athlete: currentAthleteId(), tz: TIME_ZONE, ...params })}`;
}

/** Header for requests that change data (the server refuses changes without it). */
const WRITE_HEADERS = { "X-BetterThanBasic-Upload": "1" };

/**
 * GETs an API answer for the current athlete. All numbers (totals, bests, averages, ...) are worked
 * out by the server; the pages only format and draw them.
 */
async function apiGet(path, params = {}) {
    const response = await fetch(apiUrl(path, params));
    const body = await response.json().catch(() => ({}));
    if (!response.ok) throw new Error(body.error || `Server answered ${response.status}`);
    return body;
}

/** Makes the server look through the current athlete's training folder again (new, changed or deleted files). */
async function reloadTrainings() {
    const response = await fetch(apiUrl("/api/reload"), { method: "POST" });
    if (!response.ok) throw new Error(`Server answered ${response.status}`);
}

/** Link to a training's own page (a ride id is its start time in epoch ms). */
function rideUrl(rideOrId) {
    const id = typeof rideOrId === "object" ? rideOrId.id : rideOrId;
    return `ride.html?${new URLSearchParams({ athlete: currentAthleteId(), id })}`;
}

/** Link back to the calendar, opened on the week of {@code date}. */
function calendarUrl(date) {
    return `index.html?${new URLSearchParams({ athlete: currentAthleteId() })}#${dayKey(date)}`;
}

// ---------- Messages ----------

/** A message box in the bottom-right corner; click it to close. */
function showToast(text, { sticky = false } = {}) {
    let toast = el("toast");
    if (!toast) {
        toast = document.createElement("div");
        toast.id = "toast";
        toast.className = "toast";
        toast.setAttribute("role", "status");
        toast.title = "Click to close";
        toast.addEventListener("click", () => { toast.hidden = true; });
        document.body.append(toast);
    }
    clearTimeout(toast.timer);
    toast.textContent = text;
    toast.hidden = false;
    if (!sticky) toast.timer = setTimeout(() => { toast.hidden = true; }, 8000);
    return toast;
}

// ---------- Athlete menu ----------

async function apiPost(path, params) {
    const response = await fetch(`${path}?${new URLSearchParams(params)}`, { method: "POST", headers: WRITE_HEADERS });
    const result = await response.json().catch(() => ({}));
    if (!response.ok) throw new Error(result.error || `Server answered ${response.status}`);
    return result;
}

/** Opens another athlete's calendar. */
function switchAthlete(id) {
    localStorage.setItem(ATHLETE_STORAGE_KEY, id);
    location.href = `index.html?${new URLSearchParams({ athlete: id })}`;
}

const ICONS = {
    check: '<svg viewBox="0 0 24 24"><path d="M9 16.2 4.8 12l-1.4 1.4L9 19 21 7l-1.4-1.4z"/></svg>',
    add: '<svg viewBox="0 0 24 24"><path d="M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z"/></svg>',
    edit: '<svg viewBox="0 0 24 24"><path d="M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04a1 1 0 0 0 0-1.41l-2.34-2.34a1 1 0 0 0-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z"/></svg>',
    folder: '<svg viewBox="0 0 24 24"><path d="M10 4H4a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-8l-2-2z"/></svg>',
    settings: '<svg viewBox="0 0 24 24"><path d="M19.4 13a7.6 7.6 0 0 0 0-2l2.1-1.6-2-3.5-2.5 1a7.4 7.4 0 0 0-1.7-1L15 3.3h-4l-.4 2.6a7.4 7.4 0 0 0-1.7 1l-2.5-1-2 3.5L6.6 11a7.6 7.6 0 0 0 0 2l-2.1 1.6 2 3.5 2.5-1c.5.4 1.1.7 1.7 1l.4 2.6h4l.4-2.6c.6-.3 1.2-.6 1.7-1l2.5 1 2-3.5zM12 15.5a3.5 3.5 0 1 1 0-7 3.5 3.5 0 0 1 0 7z"/></svg>',
};

// ---------- Athlete settings ----------

/**
 * The current athlete's settings: {weightKg (null when not set), dashboardThreshold, zonesThreshold,
 * thresholdDays (0 = no limit), thresholdDayChoices}.
 */
async function loadAthleteSettings() {
    const response = await fetch(`/api/athletes/settings?${new URLSearchParams({ athlete: currentAthleteId() })}`);
    const body = await response.json().catch(() => ({}));
    if (!response.ok) throw new Error(body.error || `Server answered ${response.status}`);
    return body;
}

/** {path, parent, folders: [{name, path}], trainingFiles} of a folder on the server's computer; no path = the drives. */
async function loadFolder(path) {
    const response = await fetch(`/api/folders?${new URLSearchParams(path ? { path } : {})}`);
    const body = await response.json().catch(() => ({}));
    if (!response.ok) throw new Error(body.error || `Server answered ${response.status}`);
    return body;
}

/**
 * The training folder field of the Athlete settings: a text field (a path can be pasted) and a
 * Browse button that opens a small folder picker under it. The files in the folder are only read.
 * Returns {element, input}.
 */
function trainingFolderField(current) {
    const wrapper = document.createElement("div");
    wrapper.className = "field";
    const label = document.createElement("label");
    label.className = "field-label";
    label.htmlFor = "data-directory";
    label.textContent = "Training folder";
    const row = document.createElement("div");
    row.className = "folder-row";
    const input = document.createElement("input");
    input.type = "text";
    input.id = "data-directory";
    input.name = "dataDirectory";
    input.placeholder = "e.g. D:\\Rides or /home/me/Rides";
    input.value = current || "";
    input.spellcheck = false;
    const browse = document.createElement("button");
    browse.type = "button";
    browse.textContent = "Browse…";
    row.append(input, browse);
    const help = document.createElement("span");
    help.className = "field-help";
    help.textContent = "The .fit and .json files in this folder (and its sub-folders) are read directly; they are never copied or changed. New files show up after Reload.";

    const picker = document.createElement("div");
    picker.className = "folder-picker";
    picker.hidden = true;
    const where = document.createElement("div");
    where.className = "folder-where";
    const list = document.createElement("ul");
    list.className = "folder-list";
    const pickerButtons = document.createElement("div");
    pickerButtons.className = "folder-buttons";
    const up = document.createElement("button");
    up.type = "button";
    up.textContent = "Up";
    const choose = document.createElement("button");
    choose.type = "button";
    choose.className = "primary";
    choose.textContent = "Use this folder";
    pickerButtons.append(up, choose);
    picker.append(where, list, pickerButtons);

    let shown = null;
    const show = async (path) => {
        let folder;
        try {
            folder = await loadFolder(path);
        } catch (failure) {
            if (path) return show(null); // e.g. a typed folder that does not exist: start from the drives
            where.textContent = `Could not list folders: ${failure.message}`;
            return;
        }
        shown = folder;
        where.textContent = folder.path
            ? `${folder.path} · ${folder.trainingFiles} training file${folder.trainingFiles === 1 ? "" : "s"} here`
            : "Choose a drive or your home folder";
        up.disabled = !folder.path;
        choose.disabled = !folder.path;
        list.replaceChildren(...folder.folders.map((child) => {
            const item = document.createElement("li");
            const open = document.createElement("button");
            open.type = "button";
            open.textContent = child.name; // folder names come from the disk, so only as text
            open.addEventListener("click", () => show(child.path));
            item.append(open);
            return item;
        }));
        if (!folder.folders.length) {
            const empty = document.createElement("li");
            empty.className = "folder-empty";
            empty.textContent = "No sub-folders";
            list.append(empty);
        }
    };
    browse.addEventListener("click", () => {
        picker.hidden = !picker.hidden;
        if (!picker.hidden) show(input.value.trim() || null);
    });
    up.addEventListener("click", () => shown && show(shown.parent));
    choose.addEventListener("click", () => {
        if (!shown || !shown.path) return;
        input.value = shown.path;
        picker.hidden = true;
    });

    wrapper.append(label, row, help, picker);
    return { element: wrapper, input };
}

/** A pair of radio buttons choosing "CP" or "FTP". */
function thresholdChoice(name, legendText, help, value) {
    const fieldset = document.createElement("fieldset");
    const legend = document.createElement("legend");
    legend.textContent = legendText;
    fieldset.append(legend);
    for (const [option, label] of [["FTP", "FTP (Functional Threshold Power)"], ["CP", "Critical Power"]]) {
        const row = document.createElement("label");
        row.className = "choice";
        const input = document.createElement("input");
        input.type = "radio";
        input.name = name;
        input.value = option;
        input.checked = value === option;
        const text = document.createElement("span");
        text.textContent = label;
        row.append(input, text);
        fieldset.append(row);
    }
    const note = document.createElement("p");
    note.className = "field-help";
    note.textContent = help;
    fieldset.append(note);
    return fieldset;
}

/**
 * Opens the Athlete settings dialog for {@code athlete} ({id, name}). {@code onSaved} runs after the
 * settings were saved, so the page can show numbers that depend on them again.
 */
async function openAthleteSettings(athlete, onSaved) {
    let settings;
    try {
        settings = await loadAthleteSettings();
    } catch (error) {
        showToast(`Could not load the athlete settings: ${error.message}`);
        return;
    }

    const dialog = document.createElement("dialog");
    dialog.className = "settings-dialog";
    const form = document.createElement("form");
    form.method = "dialog";

    const title = document.createElement("h2");
    title.textContent = `Athlete settings · ${athlete.name}`;

    const weightLabel = document.createElement("label");
    weightLabel.className = "field";
    const weightText = document.createElement("span");
    weightText.className = "field-label";
    weightText.textContent = "Weight (kg)";
    const weight = document.createElement("input");
    weight.type = "number";
    weight.name = "weightKg";
    weight.min = "20";
    weight.max = "250";
    weight.step = "0.1";
    weight.placeholder = "e.g. 72.5";
    weight.value = settings.weightKg == null ? "" : String(settings.weightKg);
    const weightHelp = document.createElement("span");
    weightHelp.className = "field-help";
    weightHelp.textContent = "Used for power to weight (W/kg). Leave empty if you don't want to set it.";
    weightLabel.append(weightText, weight, weightHelp);

    const dashboard = thresholdChoice("dashboardThreshold", "Shown on the dashboard",
        "FTP is 95% of your best 20 min. Critical Power is the 2-parameter curve touching your best 2–3:20 and 12–20 min efforts (GoldenCheetah's envelope method).",
        settings.dashboardThreshold);
    const zones = thresholdChoice("zonesThreshold", "Used for training zones",
        "The threshold your power zones are worked out from.", settings.zonesThreshold);

    // How far back FTP and Critical Power (and so the zones) look within the chosen dashboard period.
    const daysLabel = document.createElement("label");
    daysLabel.className = "field";
    const daysText = document.createElement("span");
    daysText.className = "field-label";
    daysText.textContent = "FTP and Critical Power use";
    const days = document.createElement("select");
    days.name = "thresholdDays";
    for (const choice of settings.thresholdDayChoices || [42, 90, 180, 365, 0]) {
        const option = document.createElement("option");
        option.value = String(choice);
        option.textContent = choice === 0 ? "The whole chosen period (no limit)" : `The last ${choice} days`;
        option.selected = choice === settings.thresholdDays;
        days.append(option);
    }
    const daysHelp = document.createElement("span");
    daysHelp.className = "field-help";
    daysHelp.textContent = "Only efforts from this many of the latest days of the dashboard period count, so old bests don't keep FTP and CP high. No limit works like GoldenCheetah's CP chart.";
    daysLabel.append(daysText, days, daysHelp);

    const error = document.createElement("p");
    error.className = "form-error";
    error.hidden = true;

    const buttons = document.createElement("div");
    buttons.className = "dialog-buttons";
    const cancel = document.createElement("button");
    cancel.type = "button";
    cancel.textContent = "Cancel";
    cancel.addEventListener("click", () => dialog.close());
    const save = document.createElement("button");
    save.type = "submit";
    save.className = "primary";
    save.textContent = "Save";
    buttons.append(cancel, save);

    const folder = trainingFolderField(settings.dataDirectory);

    form.append(title, folder.element, weightLabel, dashboard, zones, daysLabel, error, buttons);
    dialog.append(form);
    document.body.append(dialog);
    dialog.addEventListener("close", () => dialog.remove());

    form.addEventListener("submit", async (event) => {
        event.preventDefault();
        if (!form.reportValidity()) return;
        const data = new FormData(form);
        save.disabled = true;
        error.hidden = true;
        try {
            await apiPost("/api/athletes/settings", {
                athlete: athlete.id,
                weightKg: data.get("weightKg"),
                dashboardThreshold: data.get("dashboardThreshold"),
                zonesThreshold: data.get("zonesThreshold"),
                thresholdDays: data.get("thresholdDays"),
                dataDirectory: data.get("dataDirectory"),
            });
            dialog.close();
            showToast("Athlete settings saved.");
            if (onSaved) await onSaved();
        } catch (failure) {
            error.textContent = `Could not save: ${failure.message}`;
            error.hidden = false;
        } finally {
            save.disabled = false;
        }
    });
    dialog.showModal();
    (settings.dataDirectory ? weight : folder.input).focus();
}

function menuItem(label, icon, onClick, checked) {
    const item = document.createElement("button");
    item.type = "button";
    item.setAttribute("role", checked === undefined ? "menuitem" : "menuitemradio");
    if (checked !== undefined) item.setAttribute("aria-checked", String(checked));
    const mark = document.createElement("span");
    mark.className = "menu-icon";
    mark.innerHTML = icon || ""; // icons are fixed markup from ICONS above, never data
    const text = document.createElement("span");
    text.textContent = label; // athlete names are typed by the user, so they go in as text only
    item.append(mark, text);
    item.addEventListener("click", onClick);
    return item;
}

/**
 * Wires the Athlete dropdown in the top bar: switch / add / rename athletes, their settings and their
 * training folder. {@code onSettingsChanged} runs after the athlete settings were saved (possibly
 * with another training folder, so other rides) and should fetch the page's data again.
 */
async function setupAthleteMenu(onSettingsChanged) {
    const button = el("athlete-button");
    const dropdown = el("athlete-dropdown");

    const setOpen = (open) => {
        dropdown.hidden = !open;
        button.setAttribute("aria-expanded", String(open));
    };
    button.addEventListener("click", (event) => {
        event.stopPropagation();
        setOpen(dropdown.hidden);
    });
    document.addEventListener("click", (event) => {
        if (!dropdown.contains(event.target)) setOpen(false);
    });
    document.addEventListener("keydown", (event) => {
        if (event.key === "Escape") setOpen(false);
    });

    let athletes = [];
    try {
        const response = await fetch("/api/athletes");
        if (!response.ok) throw new Error(`Server answered ${response.status}`);
        athletes = await response.json();
    } catch (error) {
        showToast(`Could not load athletes: ${error.message}`);
    }
    const current = athletes.find((a) => a.id === currentAthleteId());
    if (!current && athletes.length) { // e.g. a remembered athlete that no longer exists
        switchAthlete(athletes[0].id);
        return;
    }
    el("athlete-name").textContent = current ? current.name : "Athlete";

    const label = document.createElement("div");
    label.className = "menu-label";
    label.textContent = "Switch athlete";
    dropdown.append(label);
    for (const athlete of athletes) {
        const isCurrent = athlete.id === current.id;
        dropdown.append(menuItem(athlete.name, isCurrent ? ICONS.check : "", () => {
            setOpen(false);
            if (!isCurrent) switchAthlete(athlete.id);
        }, isCurrent));
    }
    dropdown.append(menuItem("Add athlete…", ICONS.add, async () => {
        setOpen(false);
        const name = prompt("Name of the new athlete:");
        if (!name || !name.trim()) return;
        try {
            switchAthlete((await apiPost("/api/athletes", { name })).id);
        } catch (error) {
            showToast(`Could not add athlete: ${error.message}`);
        }
    }));
    if (current) {
        dropdown.append(menuItem(`Rename ${current.name}…`, ICONS.edit, async () => {
            setOpen(false);
            const name = prompt("New name:", current.name);
            if (!name || !name.trim() || name === current.name) return;
            try {
                await apiPost("/api/athletes/rename", { athlete: current.id, name });
                location.reload();
            } catch (error) {
                showToast(`Could not rename athlete: ${error.message}`);
            }
        }));
        dropdown.append(menuItem("Athlete settings…", ICONS.settings, () => {
            setOpen(false);
            openAthleteSettings(current, onSettingsChanged);
        }));
    }
    if (current) {
        dropdown.append(document.createElement("hr"));
        dropdown.append(menuItem("Choose training folder…", ICONS.folder, () => {
            setOpen(false);
            openAthleteSettings(current, onSettingsChanged);
        }));
        remindAboutTrainingFolder(current, onSettingsChanged);
    }
}

/** Tells the athlete when no training folder is chosen yet, or it cannot be found (e.g. an unplugged drive). */
async function remindAboutTrainingFolder(athlete, onSettingsChanged) {
    let settings;
    try {
        settings = await loadAthleteSettings();
    } catch {
        return; // the settings dialog shows the error when it is opened
    }
    if (settings.dataDirectoryFound) return;
    const toast = showToast(settings.dataDirectory
        ? `The training folder of ${athlete.name} was not found:\n${settings.dataDirectory}\nClick here to choose another.`
        : `Choose the folder with ${athlete.name}'s training files (.fit, .json).\nClick here to open Athlete settings.`,
    { sticky: true });
    const text = toast.textContent;
    toast.addEventListener("click", () => {
        // The toast box is shared, so only open the settings while it still shows this reminder.
        if (toast.textContent === text) openAthleteSettings(athlete, onSettingsChanged);
    }, { once: true });
}
