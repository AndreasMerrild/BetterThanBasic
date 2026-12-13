"use strict";

// The Athlete dropdown in the top bar: switch / add / rename athletes, open their settings and
// upload training files into their training folder.
// Needs Shared/AthleteSettings/athlete-settings.js and Shared/Upload/upload.js.

/** Opens another athlete's calendar. */
function switchAthlete(id) {
    localStorage.setItem(ATHLETE_STORAGE_KEY, id);
    location.href = `${PAGES.calendar}?${new URLSearchParams({ athlete: id })}`;
}

function menuItem(label, icon, onClick, checked) {
    const item = document.createElement("button");
    item.type = "button";
    item.setAttribute("role", checked === undefined ? "menuitem" : "menuitemradio");
    if (checked !== undefined) item.setAttribute("aria-checked", String(checked));
    const mark = document.createElement("span");
    mark.className = "menu-icon";
    mark.innerHTML = icon || ""; // icons are fixed markup from ICONS, never data
    const text = document.createElement("span");
    text.textContent = label; // athlete names are typed by the user, so they go in as text only
    item.append(mark, text);
    item.addEventListener("click", onClick);
    return item;
}

/**
 * Wires the Athlete dropdown in the top bar: switch / add / rename athletes, their settings and their
 * training folder, and uploading files into it. {@code onSettingsChanged} runs after the athlete
 * settings were saved (possibly with another training folder, so other rides) or after uploaded
 * rides were saved, and should fetch the page's data again.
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
        athletes = await getJson("/api/athletes");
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
        dropdown.append(document.createElement("hr"));
        dropdown.append(menuItem("Choose training folder…", ICONS.folder, () => {
            setOpen(false);
            openAthleteSettings(current, onSettingsChanged);
        }));
        dropdown.append(...uploadMenuItems(menuItem, () => setOpen(false), onSettingsChanged));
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
