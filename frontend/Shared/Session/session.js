"use strict";

// "This session only": the athlete's rides are read from a folder on their own computer instead of
// being saved on the server. The browser sends each file once to be worked out; the server keeps only
// the numbers, in memory, until the session ends (End session, 2 hours unused, or the tab is closed).
// To show a ride in full, the ride page sends that one file again.
//
// To make the next session quick, the browser keeps each ride's summary (as worked out by the server)
// in its own storage (IndexedDB), by file path, size and last change: then only new or changed files
// are sent again. The folder itself is remembered too, so it is one click to read it again.
// Needs Shared/api.js and Shared/toast.js. Reading a folder needs Chrome or Edge (File System Access).

const SESSION_DB_NAME = "betterthanbasic";
/** What happened when the folder was read, shown by the athlete menu once the page is shown again. */
const SESSION_REPORT_KEY = "betterthanbasic.sessionReport";
const SESSION_FOLDERS = "folders"; // athlete id → the folder (a FileSystemDirectoryHandle)
const SESSION_SUMMARIES = "summaries"; // "athlete\npath\nsize\nlastModified" → {version, summary}
/** Kept summaries sent per request. */
const SESSION_SUMMARY_BATCH = 200;
/** How many folders deep the chosen folder is searched (the folder itself is 1), as on the server. */
const SESSION_MAX_DEPTH = 6;

/** Whether this browser can read a folder on the computer (Chrome, Edge and other Chromium browsers). */
function ownFolderSupported() {
    return typeof window.showDirectoryPicker === "function";
}

// ---------- The browser's own storage ----------

function openSessionDb() {
    return new Promise((resolve, reject) => {
        const request = indexedDB.open(SESSION_DB_NAME, 1);
        request.onupgradeneeded = () => {
            request.result.createObjectStore(SESSION_FOLDERS);
            request.result.createObjectStore(SESSION_SUMMARIES);
        };
        request.onsuccess = () => resolve(request.result);
        request.onerror = () => reject(request.error);
    });
}

/** Runs {@code action(store)} in one transaction and resolves to its request's result once it is done. */
async function inStore(storeName, mode, action) {
    const db = await openSessionDb();
    try {
        return await new Promise((resolve, reject) => {
            const transaction = db.transaction(storeName, mode);
            const request = action(transaction.objectStore(storeName));
            transaction.oncomplete = () => resolve(request ? request.result : undefined);
            transaction.onerror = () => reject(transaction.error);
            transaction.onabort = () => reject(transaction.error);
        });
    } finally {
        db.close();
    }
}

const rememberedFolder = (athleteId) => inStore(SESSION_FOLDERS, "readonly", (store) => store.get(athleteId));
const rememberFolder = (athleteId, handle) => inStore(SESSION_FOLDERS, "readwrite", (store) => store.put(handle, athleteId));

const summaryKey = (athleteId, path, file) => `${athleteId}\n${path}\n${file.size}\n${file.lastModified}`;
const athleteKeys = (athleteId) => IDBKeyRange.bound(`${athleteId}\n`, `${athleteId}\n\uffff`);

/** Every kept summary of the athlete: key → {version, summary}. */
async function keptSummaries(athleteId) {
    const db = await openSessionDb();
    try {
        return await new Promise((resolve, reject) => {
            const kept = new Map();
            const request = db.transaction(SESSION_SUMMARIES).objectStore(SESSION_SUMMARIES).openCursor(athleteKeys(athleteId));
            request.onsuccess = () => {
                const cursor = request.result;
                if (!cursor) return resolve(kept);
                kept.set(cursor.key, cursor.value);
                cursor.continue();
            };
            request.onerror = () => reject(request.error);
        });
    } finally {
        db.close();
    }
}

const keepSummary = (key, value) => inStore(SESSION_SUMMARIES, "readwrite", (store) => store.put(value, key));

/** Forgets kept summaries of the athlete's files that were not in the folder this time (deleted or changed). */
async function forgetOtherSummaries(athleteId, used) {
    const kept = await keptSummaries(athleteId);
    const stale = [...kept.keys()].filter((key) => !used.has(key));
    if (stale.length) {
        await inStore(SESSION_SUMMARIES, "readwrite", (store) => { for (const key of stale) store.delete(key); });
    }
}

// ---------- Reading the folder ----------

/** Asks for (or checks) permission to read the folder; asking needs a click just before. */
async function folderReadable(handle, ask) {
    const options = { mode: "read" };
    if (await handle.queryPermission(options) === "granted") return true;
    return ask && await handle.requestPermission(options) === "granted";
}

/** Every .fit and .json file in the folder and its sub-folders: [{path: "2026/ride.fit", handle}]. */
async function listTrainingFiles(folder, prefix = "", depth = 1, found = []) {
    for await (const entry of folder.values()) {
        if (entry.name.startsWith(".")) continue;
        if (entry.kind === "directory") {
            if (depth < SESSION_MAX_DEPTH) await listTrainingFiles(entry, `${prefix}${entry.name}/`, depth + 1, found);
        } else if (/\.(fit|json)$/i.test(entry.name)) {
            found.push({ path: prefix + entry.name, handle: entry });
        }
    }
    return found;
}

/** The file at {@code path} ("2026/ride.fit") inside the folder. */
async function fileInFolder(folder, path) {
    const parts = path.split("/");
    let directory = folder;
    for (const part of parts.slice(0, -1)) directory = await directory.getDirectoryHandle(part);
    return (await directory.getFileHandle(parts[parts.length - 1])).getFile();
}

/** POSTs to a session address for the current athlete, with this tab's session. */
async function sessionPost(path, params, body, contentType = "application/octet-stream") {
    return readAnswer(await fetch(apiUrl(path, params), {
        method: "POST",
        headers: { ...WRITE_HEADERS, ...sessionHeaders(), "Content-Type": contentType },
        body,
    }));
}

let sessionLoading = false;

// Leaving the page stops the reading, so the browser asks first while files are still being sent.
window.addEventListener("beforeunload", (event) => {
    if (sessionLoading) {
        event.preventDefault();
        event.returnValue = "";
    }
});

/**
 * Starts a session with the rides in a folder on this computer: the remembered folder of the athlete
 * ({id, name}), or a newly chosen one when {@code chooseAnother} or there is none. Ends this tab's
 * earlier session first. {@code onLoaded} runs afterwards so the page can show the rides; the report
 * of what was read is kept for the athlete menu to show (see SESSION_REPORT_KEY).
 */
async function readOwnFolder(athlete, chooseAnother, onLoaded) {
    if (!ownFolderSupported()) {
        showToast("Reading rides from your own folder needs Chrome or Edge.\nIn this browser, upload them instead.");
        return;
    }
    if (sessionLoading) {
        showToast("Your folder is already being read. Wait for it to finish first.");
        return;
    }
    let folder = chooseAnother ? null : await rememberedFolder(athlete.id).catch(() => null);
    if (folder && !(await folderReadable(folder, true).catch(() => false))) folder = null;
    if (!folder) {
        try {
            folder = await window.showDirectoryPicker({ id: "betterthanbasic-rides", mode: "read" });
        } catch {
            return; // the athlete closed the folder picker
        }
        await rememberFolder(athlete.id, folder);
    }

    sessionLoading = true;
    try {
        await endSession();
        showToast(`Looking through ${folder.name}…`, { sticky: true });
        const files = await listTrainingFiles(folder);
        if (!files.length) {
            showToast(`No .fit or .json files found in ${folder.name}.`);
            return;
        }
        const started = await apiPost("/api/session/start", { athlete: athlete.id });
        sessionStorage.setItem(SESSION_STORAGE_KEY,
            JSON.stringify({ id: started.session, athlete: athlete.id, folder: folder.name }));
        sessionStorage.setItem(SESSION_REPORT_KEY, await sendFolder(athlete.id, folder, files, started.version));
    } catch (error) {
        sessionStorage.setItem(SESSION_REPORT_KEY, `Could not read ${folder.name}: ${error.message}\n(click to close)`);
    } finally {
        sessionLoading = false;
    }
    if (onLoaded) await onLoaded();
}

/** Sends the folder's rides to the session: kept summaries first, then the files that need reading. Returns a report. */
async function sendFolder(athleteId, folder, files, version) {
    const kept = await keptSummaries(athleteId);
    const used = new Set();
    const keyOf = new Map();
    const toSend = [];
    const keptByPath = {};
    for (const entry of files) {
        const file = await entry.handle.getFile();
        const key = summaryKey(athleteId, entry.path, file);
        keyOf.set(entry.path, key);
        entry.file = file;
        const summary = kept.get(key);
        if (summary && summary.version === version) {
            keptByPath[entry.path] = summary.summary;
            used.add(key);
        } else {
            toSend.push(entry);
        }
    }

    const byPath = new Map(files.map((entry) => [entry.path, entry]));
    const keptPaths = Object.keys(keptByPath);
    let reused = keptPaths.length;
    for (let i = 0; i < keptPaths.length; i += SESSION_SUMMARY_BATCH) {
        showToast(`Using what was read before: ${Math.min(i + SESSION_SUMMARY_BATCH, keptPaths.length)} of ${keptPaths.length} rides`,
            { sticky: true });
        const batch = Object.fromEntries(keptPaths.slice(i, i + SESSION_SUMMARY_BATCH).map((path) => [path, keptByPath[path]]));
        const answer = await sessionPost("/api/session/summaries", { version }, JSON.stringify(batch), "application/json");
        for (const path of answer.needFiles) {
            used.delete(keyOf.get(path));
            toSend.push(byPath.get(path));
            reused--;
        }
    }

    const counts = { added: 0, exists: 0, failed: 0 };
    const failures = [];
    for (let i = 0; i < toSend.length; i++) {
        const entry = toSend[i];
        showToast(`Reading ${i + 1} of ${toSend.length} files from ${folder.name} (keep this page open)\n`
            + `${counts.added} rides · ${counts.exists} already there · ${counts.failed} not read\n${entry.path}`,
        { sticky: true });
        let result;
        try {
            result = await sessionPost("/api/session/files", { name: entry.path }, entry.file);
        } catch (error) {
            result = { status: "failed", error: error.message };
        }
        counts[result.status] = (counts[result.status] || 0) + 1;
        if (result.status === "failed") failures.push(`✗ ${entry.path}: ${result.error}`);
        if (result.summary) {
            const key = keyOf.get(entry.path);
            await keepSummary(key, { version: result.version, summary: result.summary }).catch(() => {});
            used.add(key);
        }
    }
    await forgetOtherSummaries(athleteId, used).catch(() => {});

    const { rides } = await getJson(apiUrl("/api/session"));
    const lines = [
        `${rides} ride${rides === 1 ? "" : "s"} read from ${folder.name}, for this session only.`,
        `${reused} from what was read before · ${toSend.length} file${toSend.length === 1 ? "" : "s"} sent`
            + ` · ${counts.failed} not read`,
        "Nothing is saved on the server; the rides are forgotten when the session ends.",
    ];
    lines.push(...failures.slice(0, 10));
    if (failures.length > 10) lines.push(`…and ${failures.length - 10} more not read`);
    lines.push("(click to close)");
    return lines.join("\n");
}

/** Ends this tab's session: the server forgets its rides, and the pages show the saved rides again. */
async function endSession() {
    if (!currentSession()) return;
    await sessionPost("/api/session/end", {}).catch(() => {}); // already ended is fine
    forgetSession();
}

/**
 * Forgets the kept summary of a ride in the session (after its distance was typed in, it is worked out
 * again), so the next session sends that file instead.
 */
async function forgetKeptRideSummary(id) {
    const session = currentSession();
    if (!session) return;
    const { file } = await apiGet("/api/session/ride", { id });
    if (!file) return;
    const prefix = `${session.athlete}\n${file}\n`;
    const stale = [...(await keptSummaries(session.athlete)).keys()].filter((key) => key.startsWith(prefix));
    await inStore(SESSION_SUMMARIES, "readwrite", (store) => { for (const key of stale) store.delete(key); });
}

/** Resolves once the athlete clicked the message (a click is needed before the browser may ask). */
function waitForClick(text) {
    return new Promise((resolve) => {
        const toast = showToast(text, { sticky: true });
        toast.addEventListener("click", resolve, { once: true });
    });
}

/**
 * On the ride page in a session: sends this ride's file from the athlete's folder, so the server can
 * show it in full. Nothing to do outside a session, or when the server still has it read.
 */
async function sendSessionRideFile(id) {
    const session = currentSession();
    if (!session) return;
    const ride = await apiGet("/api/session/ride", { id });
    if (ride.open) return;
    if (!ride.file) throw new Error("This ride is not in the session");
    const folder = await rememberedFolder(session.athlete);
    if (!folder) throw new Error("The folder is not remembered; choose it again from the Athlete menu");
    while (!(await folderReadable(folder, false))) {
        await waitForClick(`Click here to let this page read ${folder.name} again, to show this ride.`);
        if (await folderReadable(folder, true)) break;
    }
    await sessionPost("/api/session/open", { id }, await fileInFolder(folder, ride.file));
}
