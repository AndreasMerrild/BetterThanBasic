"use strict";

// Uploading training files (.fit, .json): the server saves each one in the current athlete's
// training folder (in its year sub-folder when there is one), so it shows up like every other ride.
// Needs Shared/api.js, Shared/toast.js and Shared/icons.js.

const UPLOAD_RETRIES = 3; // extra attempts when the connection fails or the server has a hiccup

/** FIT files and GoldenCheetah JSON ride files. */
const isTrainingFile = (file) => /\.(fit|json)$/i.test(file.name);
const pause = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

/** Sends one training file; resolves to {name, status: "added"|"exists"|"failed", error?}. Retries on network errors. */
async function uploadTrainingFile(file) {
    let lastError = "";
    for (let attempt = 0; attempt <= UPLOAD_RETRIES; attempt++) {
        if (attempt > 0) await pause(1000 * attempt);
        try {
            const response = await fetch(apiUrl("/api/upload", { name: file.name }), {
                method: "POST",
                headers: { ...WRITE_HEADERS, "Content-Type": "application/octet-stream" },
                body: file,
            });
            const result = await response.json().catch(() => ({}));
            if (response.ok && result.status) return result;
            lastError = result.error || `Server answered ${response.status}`;
            if (response.status < 500) break; // the file itself was refused: retrying will not help
        } catch (error) {
            lastError = `Could not reach the server (${error.message}). Is it still running?`;
        }
    }
    return { name: file.name, status: "failed", error: lastError };
}

let uploadInProgress = false;

// Leaving the page stops the upload loop, so the browser asks first while files are still being sent.
window.addEventListener("beforeunload", (event) => {
    if (uploadInProgress) {
        event.preventDefault();
        event.returnValue = "";
    }
});

/**
 * Uploads many files one after another (the server handles one at a time anyway), showing progress,
 * then lets the page fetch its data again once and shows a full report that stays until clicked.
 */
async function uploadTrainingFiles(chosen, onUploaded) {
    if (uploadInProgress) {
        showToast("An upload is already running. Wait for it to finish first.");
        return;
    }
    const files = chosen.filter(isTrainingFile);
    const ignored = chosen.length - files.length;
    if (files.length === 0) {
        showToast(`No .fit or .json files found among the ${chosen.length} selected file(s).`);
        return;
    }
    uploadInProgress = true;
    const counts = { added: 0, exists: 0, failed: 0 };
    const failures = [];
    try {
        for (let i = 0; i < files.length; i++) {
            showToast(`Uploading ${i + 1} of ${files.length} (keep this page open)\n`
                + `${counts.added} added · ${counts.exists} already in the folder · ${counts.failed} failed\n${files[i].name}`,
            { sticky: true });
            const result = await uploadTrainingFile(files[i]);
            counts[result.status] = (counts[result.status] || 0) + 1;
            if (result.status === "failed") failures.push(result);
        }
        if (counts.added > 0 && onUploaded) {
            showToast("Updating trainings…", { sticky: true });
            await onUploaded();
        }
    } finally {
        uploadInProgress = false;
    }

    const lines = [
        `Upload finished: ${files.length} training file${files.length === 1 ? "" : "s"}`,
        `${counts.added} saved in the training folder · ${counts.exists} already there (skipped) · ${counts.failed} failed`,
    ];
    if (ignored) lines.push(`${ignored} other file${ignored === 1 ? "" : "s"} ignored (not .fit or .json)`);
    for (const f of failures.slice(0, 10)) lines.push(`✗ ${f.name}: ${f.error}`);
    if (failures.length > 10) lines.push(`…and ${failures.length - 10} more failed`);
    lines.push("(click to close)");
    showToast(lines.join("\n"), { sticky: true });
}

/** A hidden file input that uploads what is chosen; {@code folder} picks a whole folder instead of files. */
function uploadInput(folder, onUploaded) {
    const input = document.createElement("input");
    input.type = "file";
    input.multiple = true;
    input.hidden = true;
    if (folder) input.webkitdirectory = true;
    else input.accept = ".fit,.FIT,.json,.JSON";
    input.addEventListener("change", async () => {
        const files = [...input.files];
        input.value = ""; // so choosing the same files again still triggers a change
        if (files.length) await uploadTrainingFiles(files, onUploaded);
    });
    document.body.append(input);
    return input;
}

/**
 * The upload items of the Athlete menu: "Upload training files…" and "Upload a folder…".
 * {@code menuItem} makes one menu entry, {@code close} closes the menu, and {@code onUploaded}
 * fetches the page's data again after new rides were saved.
 */
function uploadMenuItems(menuItem, close, onUploaded) {
    const files = uploadInput(false, onUploaded);
    const folder = uploadInput(true, onUploaded);
    return [
        menuItem("Upload training files (.fit, .json)…", ICONS.upload, () => { close(); files.click(); }),
        menuItem("Upload a folder…", ICONS.folder, () => { close(); folder.click(); }),
    ];
}
