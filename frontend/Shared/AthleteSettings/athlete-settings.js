"use strict";

// The Athlete settings dialog: weight, FTP or CP, and how far back they look.

/**
 * The current athlete's settings: {weightKg (null when not set), dashboardThreshold, zonesThreshold,
 * thresholdDays (0 = no limit), thresholdDayChoices}.
 */
function loadAthleteSettings() {
    return getJson(`/api/athletes/settings?${new URLSearchParams({ athlete: currentAthleteId() })}`);
}

/** A pair of radio buttons choosing "CP" or "FTP". */
function thresholdChoice(name, legendText, help, value) {
    const fieldset = document.createElement("fieldset");
    const legend = document.createElement("legend");
    legend.textContent = legendText;
    legend.dataset.tip = help;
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
    weightText.dataset.tip = "Used for power to weight (W/kg). Leave empty if you don't want to set it.";
    weightLabel.append(weightText, weight);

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
    daysText.dataset.tip = "Only efforts from this many of the latest days of the dashboard period count, so old bests don't keep FTP and CP high. No limit works like GoldenCheetah's CP chart.";
    daysLabel.append(daysText, days);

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

    form.append(title, weightLabel, dashboard, zones, daysLabel, error, buttons);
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
    weight.focus();
}
