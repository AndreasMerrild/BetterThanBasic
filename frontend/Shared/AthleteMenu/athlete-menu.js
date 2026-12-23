"use strict";

// The Athlete dropdown in the top bar: switch / add / rename athletes, open their settings,
// upload their training files and open the sync page.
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
 * Wires the Athlete dropdown in the top bar: switch / add / rename athletes, their settings, and
 * uploading their training files. {@code onSettingsChanged} runs after the athlete settings were
 * saved or after uploaded rides were saved, and should fetch the page's data again.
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
        dropdown.append(...ownFolderMenuItems(current, () => setOpen(false)));
        if (!currentSession()) { // rides of a session stay on the athlete's computer
            dropdown.append(document.createElement("hr"));
            dropdown.append(...uploadMenuItems(menuItem, () => setOpen(false), onSettingsChanged));
            dropdown.append(menuItem("Sync with other services…", ICONS.sync, () => {
                location.href = `${PAGES.sync}?${new URLSearchParams({ athlete: current.id })}`;
            }));
        }
    }
    showSessionState();
}

/** Shows in the top bar whether the rides come from the athlete's own folder, and why a session ended. */
function showSessionState() {
    const session = currentSession();
    const button = el("athlete-button");
    let badge = button.querySelector(".session-badge");
    if (session && !badge) {
        badge = document.createElement("span");
        badge.className = "session-badge";
        button.insertBefore(badge, button.querySelector(".caret"));
    }
    if (badge) badge.hidden = !session;
    if (session) {
        badge.textContent = "own files";
        button.title = `Rides read from ${session.folder} on this computer, for this session only`;
    }
    const report = sessionStorage.getItem(SESSION_REPORT_KEY);
    if (report) { // what happened when the folder was read, from before the page was shown again
        sessionStorage.removeItem(SESSION_REPORT_KEY);
        showToast(report, { sticky: true });
    }
    if (sessionStorage.getItem(SESSION_ENDED_KEY)) {
        sessionStorage.removeItem(SESSION_ENDED_KEY);
        showToast("Your session with your own files has ended, so its rides are forgotten.\n"
            + "Showing the saved rides. Read your folder again from the Athlete menu.", { sticky: true });
    }
}

/**
 * The "own files" items of the Athlete menu: read rides from a folder on this computer for this
 * session only (see Shared/Session/session.js), read it again, or end the session. The page is shown
 * again afterwards, as the rides (and so the menu) change.
 */
function ownFolderMenuItems(athlete, close) {
    const session = currentSession();
    const reload = () => location.reload();
    if (!session) {
        return [menuItem("Use rides from a folder on this computer…", ICONS.folder, () => {
            close();
            readOwnFolder(athlete, false, reload);
        })];
    }
    return [
        menuItem(`Read ${session.folder} again`, ICONS.folder, () => {
            close();
            readOwnFolder(athlete, false, reload);
        }),
        menuItem("Read another folder…", ICONS.folder, () => {
            close();
            readOwnFolder(athlete, true, reload);
        }),
        menuItem("End session (show the saved rides)", "", async () => {
            close();
            await endSession();
            reload();
        }),
    ];
}
