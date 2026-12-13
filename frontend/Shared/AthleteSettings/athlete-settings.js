"use strict";

// The Athlete settings dialog: training folder, weight, FTP or CP, and how far back they look.

/**
 * The current athlete's settings: {weightKg (null when not set), dashboardThreshold, zonesThreshold,
 * thresholdDays (0 = no limit), thresholdDayChoices, dataDirectory, dataDirectoryFound}.
 */
function loadAthleteSettings() {
    return getJson(`/api/athletes/settings?${new URLSearchParams({ athlete: currentAthleteId() })}`);
}

/** {path, parent, folders: [{name, path}], trainingFiles} of a folder on the server's computer; no path = the drives. */
function loadFolder(path) {
    return getJson(`/api/folders?${new URLSearchParams(path ? { path } : {})}`);
}

/**
 * The training folder field of the Athlete settings: a text field (a path can be pasted) and a
 * Browse button that opens a small folder picker under it. Existing files are never changed; uploads are added to it.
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
    help.textContent = "The .fit and .json files in this folder (and its sub-folders) are read directly and never changed. Files uploaded through the Athlete menu are saved here (in the year sub-folder, e.g. 2026, when there is one). Files you add yourself show up after Reload.";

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
