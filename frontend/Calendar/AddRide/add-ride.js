"use strict";

// The + on a calendar day, shown while the pointer is over the day: it opens the page that enters a ride by hand on
// that day (ManualRide/), for a ride that was not recorded. Not on days after today, and not while the rides come
// from the athlete's own folder (a session), as a ride entered by hand is saved on the server.

/** Whether rides can be entered by hand: not during a session with own files. */
function canAddRides() {
    return !currentSession();
}

/** HTML for the + of the day {@code dateKey} ("YYYY-MM-DD"); none for a day after {@code todayKey}. */
function addRideButton(dateKey, todayKey) {
    if (dateKey > todayKey) return "";
    const date = parseKey(dateKey);
    const label = escapeHtml(`Add a ride by hand on ${longDate.format(date)}`);
    return `<a class="add-ride" href="${manualRideUrl(date)}" title="${label}" aria-label="${label}">${ICONS.add}</a>`;
}
