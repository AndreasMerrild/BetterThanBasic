"use strict";

// One training in a calendar day; it links to that training's own page (Ride/ride.html). A ride entered by hand
// (not recorded) has a dashed icon.

const BIKE_ICON = '<svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="5.5" cy="16.5" r="3.5"/>'
    + '<circle cx="18.5" cy="16.5" r="3.5"/><path d="M5.5 16.5 9 9h6l3.5 7.5M9 9l3 7.5h-6.5M15 9l-1.5-3H11'
    + 'M13.5 6h2"/></svg>';

/** HTML for one ride of the /api/calendar answer. */
function workoutCard(a) {
    const start = new Date(a.start);
    const part = (value, unit) => (value == null ? "–" : `${value}${unit}`);
    const line1 = [
        formatDuration(a.durationSeconds),
        part(a.distanceKm > 0 ? fixed(a.distanceKm, 1) : null, " km"),
        part(fixed(a.tss), " TSS"),
    ].join(" / ");
    const line2 = [
        part(a.avgSpeedKmh > 0 ? fixed(a.avgSpeedKmh, 1) : null, " km/h"),
        part(fixed(a.avgPower), " W"),
        `<span class="hr">${part(fixed(a.avgHeartRate), "&#9829;")}</span>`,
    ].join(" / ");
    const explained = "Time / distance / TSS · avg speed / avg power / avg heart rate";
    return `<a class="workout${a.manual ? " manual" : ""}" href="${rideUrl(a)}"
            title="${a.manual ? `Entered by hand · ${explained}` : explained}">
        <span class="workout-icon">${BIKE_ICON}</span>
        <span class="workout-text">
            <div class="workout-name">Ride ${timeOfDay.format(start)}</div>
            <div class="workout-line">${line1}</div>
            <div class="workout-line">${line2}</div>
        </span>
    </a>`;
}
