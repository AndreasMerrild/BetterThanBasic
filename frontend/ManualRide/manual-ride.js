"use strict";

// Entering a ride by hand, for a ride that was not recorded: opened from the + on a calendar day as
// manual-ride.html?athlete=<id>#YYYY-MM-DD. The server checks and saves what is typed in, and works out the rest
// (IF, TSS, average speed, the training load); this page only sends the form and then opens the new ride's page.

const DAY_KEY = /^\d{4}-\d{2}-\d{2}$/;

const manualRideForm = el("manual-ride-form");

/** The day in the address (#YYYY-MM-DD), or today. */
function manualRideDay() {
    const hash = location.hash.slice(1);
    return DAY_KEY.test(hash) ? hash : dayKey(new Date());
}

/** Shows the chosen day in the title, and points the links back to the calendar at its week. */
function showManualRideDay() {
    const key = el("manual-ride-date").value;
    if (!DAY_KEY.test(key)) return;
    const date = parseKey(key);
    el("manual-ride-title").textContent = `New ride · ${longDate.format(date)}`;
    for (const id of ["back", "manual-ride-cancel", "calendar-link"]) el(id).href = calendarUrl(date);
}

/** Sends the form; once the ride is saved its own page is shown, in place of this one. */
async function saveManualRide(event) {
    event.preventDefault();
    const ride = Object.fromEntries(new FormData(manualRideForm)); // before disabling: disabled fields are left out
    const controls = [...manualRideForm.elements];
    for (const control of controls) control.disabled = true;
    el("manual-ride-error").textContent = "";
    try {
        const saved = await apiPost("/api/activities/manual", { athlete: currentAthleteId(), tz: TIME_ZONE }, ride);
        location.replace(rideUrl(saved.ride)); // replace: going back leads to the calendar, not to this form
    } catch (error) {
        el("manual-ride-error").textContent = `Not saved: ${error.message}`;
        for (const control of controls) control.disabled = false;
    }
}

function init() {
    const today = dayKey(new Date());
    const day = manualRideDay();
    el("manual-ride-date").value = day;
    el("manual-ride-date").max = today; // rides that have not happened yet cannot be entered
    // Today before the start time in the form (noon): start at the beginning of this hour, so not in the future.
    const now = new Date();
    const time = el("manual-ride-time");
    if (day === today && now.getHours() < Number(time.value.slice(0, 2))) {
        time.value = `${String(now.getHours()).padStart(2, "0")}:00`;
    }
    showManualRideDay();
    el("manual-ride-date").addEventListener("change", showManualRideDay);
    // Each number starts at 0 (not known): selecting it when the field is entered lets typing replace it.
    for (const input of manualRideForm.querySelectorAll("input[type=number]")) {
        input.addEventListener("focus", () => input.select());
    }
    manualRideForm.addEventListener("submit", saveManualRide);
    setupAthleteMenu(() => {}); // nothing on this page depends on the athlete's settings
}

init();
