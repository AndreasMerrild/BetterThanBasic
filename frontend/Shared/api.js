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

// ---------- "This session only" ----------
// While this tab has a session open (see Shared/Session/session.js), every request carries its id,
// and the server answers with the rides read from the athlete's own folder instead of the saved ones.
// The id lives in sessionStorage, so it is gone when the tab is closed.

const SESSION_STORAGE_KEY = "betterthanbasic.session";
const SESSION_ENDED_KEY = "betterthanbasic.sessionEnded";

/** The session open in this tab for the current athlete: {id, athlete, folder}, or null. */
function currentSession() {
    try {
        const session = JSON.parse(sessionStorage.getItem(SESSION_STORAGE_KEY));
        return session && session.athlete === currentAthleteId() ? session : null;
    } catch {
        return null;
    }
}

function forgetSession() {
    sessionStorage.removeItem(SESSION_STORAGE_KEY);
}

/** The header naming this tab's session, or none. */
function sessionHeaders() {
    const session = currentSession();
    return session ? { "X-BetterThanBasic-Session": session.id } : {};
}

/**
 * Reads a JSON answer, or throws the server's error message. When the server no longer knows this
 * tab's session (it ended after being idle, or the server restarted) the page is shown again with
 * the saved rides, and the athlete menu says why.
 */
async function readAnswer(response) {
    const body = await response.json().catch(() => ({}));
    if (response.status === 410 && currentSession()) {
        forgetSession();
        sessionStorage.setItem(SESSION_ENDED_KEY, "1");
        location.reload();
    }
    if (!response.ok) throw new Error(body.error || `Server answered ${response.status}`);
    return body;
}

/** GETs {@code url} and returns the JSON answer, or throws the server's error message. */
async function getJson(url) {
    return readAnswer(await fetch(url, { headers: sessionHeaders() }));
}

/**
 * GETs an API answer for the current athlete. All numbers (totals, bests, averages, ...) are worked
 * out by the server; the pages only format and draw them.
 */
function apiGet(path, params = {}) {
    return getJson(apiUrl(path, params));
}

/** POSTs a change; {@code params} go in the address, {@code body} (if any) is sent as JSON, e.g. for secrets. */
async function apiPost(path, params, body) {
    return readAnswer(await fetch(`${path}?${new URLSearchParams(params)}`, {
        method: "POST",
        headers: { ...WRITE_HEADERS, ...sessionHeaders() },
        body: body === undefined ? undefined : JSON.stringify(body),
    }));
}

/** Puts a part's own html file (our own markup, never data) in the element with this id. */
async function loadPart(elementId, url) {
    const response = await fetch(url);
    if (!response.ok) throw new Error(`Server answered ${response.status}`);
    document.getElementById(elementId).innerHTML = await response.text();
}

/** Makes the server look through the current athlete's saved training files again (new, changed or deleted files). */
async function reloadTrainings() {
    await readAnswer(await fetch(apiUrl("/api/reload"), { method: "POST", headers: sessionHeaders() }));
}

// ---------- Links between the pages ----------
// Every page lives one folder deep (Home/, Calendar/, Dashboard/, Ride/), so "../" reaches the others.

const PAGES = {
    home: "../Home/home.html",
    calendar: "../Calendar/calendar.html",
    dashboard: "../Dashboard/dashboard.html",
    ride: "../Ride/ride.html",
    manualRide: "../ManualRide/manual-ride.html",
    sync: "../Sync/sync.html",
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

/** Link to the page that enters a ride by hand (one that was not recorded), on the day {@code date}. */
function manualRideUrl(date) {
    return `${PAGES.manualRide}?${new URLSearchParams({ athlete: currentAthleteId() })}#${dayKey(date)}`;
}
