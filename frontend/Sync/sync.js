"use strict";

// Sync page: fetches the athlete's rides from their accounts at other services. The server knows the services
// and does all the work (/api/sync); this shows a panel for each (see Service/) and passes on what is chosen:
// setting up the service once (see Setup/), logging in there (see FinishLogin/ for when the browser cannot come
// back by itself), and fetching the new rides step by step (see Progress/).

/** The athlete the page was opened for; another tab choosing another athlete does not change a running sync. */
const syncAthlete = currentAthleteId();

/** POSTs something about one service. */
function postSync(action, service, body) {
    return apiPost(`/api/sync/${action}`, { athlete: syncAthlete, service: service.id }, body);
}

function showServices({ services, redirectAddress }) {
    return renderServices(services, redirectAddress, {
        saveSetup: saveServiceSetup,
        connect: connectService,
        finishLogin: finishServiceLogin,
        sync: syncService,
        disconnect: disconnectService,
    });
}

/** Fetches and draws the page's data; runs again after the athlete settings change. */
async function loadSync() {
    try {
        await showServices(await apiGet("/api/sync", { athlete: syncAthlete }));
    } catch (error) {
        showToast(`Could not load the services: ${error.message}`);
    }
}

/** Saves {clientId, clientSecret, redirectAddress}; answers whether that worked. */
async function saveServiceSetup(service, setup) {
    try {
        await showServices(await postSync("app", service, setup));
        showToast(`${service.name} is set up, saved.`);
        return true;
    } catch (error) {
        showToast(`Could not save the setup: ${error.message}`);
        return false;
    }
}

/** Opens the service's own page to log in on; it sends the browser back here. */
async function connectService(service) {
    try {
        location.href = (await postSync("connect", service)).address;
    } catch (error) {
        showToast(`Could not connect: ${error.message}`);
    }
}

/** Finishes the login with the address of the page the browser could not open. */
async function finishServiceLogin(service, address) {
    try {
        await showServices(await postSync("finish", service, { address }));
    } catch (error) {
        showToast(`Could not connect: ${error.message}`);
    }
}

async function disconnectService(service) {
    if (!confirm(`Disconnect from ${service.name}? The rides that were fetched stay.`)) return;
    try {
        await showServices(await postSync("disconnect", service));
    } catch (error) {
        showToast(`Could not disconnect: ${error.message}`);
    }
}

/**
 * Fetches the new rides. The server does one small step per request and tells how far it is, so the rest of the
 * program keeps working meanwhile; {@code onProgress} shows it. When the page is closed on the way, the next sync
 * goes on where this one was.
 */
async function syncService(service, onProgress) {
    let progress = null;
    try {
        progress = await postSync("start", service);
        while (progress.running) {
            onProgress(progress);
            if (progress.waitSeconds > 0) await pause(progress.waitSeconds * 1000);
            progress = await postSync("step", service);
        }
        await loadSync(); // when it was last synced
        onProgress(progress);
    } catch (error) {
        await loadSync(); // e.g. no longer connected
        onProgress({ ...progress, running: false, error: error.message });
    }
}

setupAthleteMenu(loadSync);
loadSync();
