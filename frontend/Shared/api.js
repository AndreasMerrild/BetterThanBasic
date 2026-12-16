"use strict";

// Talking to the server for the current athlete, and links between the pages.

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

/** GETs {@code url} and returns the JSON answer, or throws the server's error message. */
async function getJson(url) {
    const response = await fetch(url);
    const body = await response.json().catch(() => ({}));
    if (!response.ok) throw new Error(body.error || `Server answered ${response.status}`);
    return body;
}

/**
 * GETs an API answer for the current athlete. All numbers (totals, bests, averages, ...) are worked
 * out by the server; the pages only format and draw them.
 */
function apiGet(path, params = {}) {
    return getJson(apiUrl(path, params));
}

/** POSTs a change; {@code params} go in the address. */
async function apiPost(path, params) {
    const response = await fetch(`${path}?${new URLSearchParams(params)}`, { method: "POST", headers: WRITE_HEADERS });
    const result = await response.json().catch(() => ({}));
    if (!response.ok) throw new Error(result.error || `Server answered ${response.status}`);
    return result;
}

/** Puts a part's own html file (our own markup, never data) in the element with this id. */
async function loadPart(elementId, url) {
    const response = await fetch(url);
    if (!response.ok) throw new Error(`Server answered ${response.status}`);
    document.getElementById(elementId).innerHTML = await response.text();
}

/** Makes the server look through the current athlete's training folder again (new, changed or deleted files). */
async function reloadTrainings() {
    const response = await fetch(apiUrl("/api/reload"), { method: "POST" });
    if (!response.ok) throw new Error(`Server answered ${response.status}`);
}

// ---------- Links between the pages ----------
// Every page lives one folder deep (Home/, Calendar/, Dashboard/, Ride/), so "../" reaches the others.

const PAGES = {
    home: "../Home/home.html",
    calendar: "../Calendar/calendar.html",
    dashboard: "../Dashboard/dashboard.html",
    ride: "../Ride/ride.html",
};

/** Link to a training's own page (a ride id is its start time in epoch ms). */
function rideUrl(rideOrId) {
    const id = typeof rideOrId === "object" ? rideOrId.id : rideOrId;
    return `${PAGES.ride}?${new URLSearchParams({ athlete: currentAthleteId(), id })}`;
}

/** Link back to the calendar, opened on the week of {@code date}. */
function calendarUrl(date) {
    return `${PAGES.calendar}?${new URLSearchParams({ athlete: currentAthleteId() })}#${dayKey(date)}`;
}
