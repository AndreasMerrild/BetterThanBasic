"use strict";

// How far a sync is, in the service's panel. The server counts; this turns what it tells into sentences.

/** Puts progress.html (the template) in the page, once. */
const progressReady = loadPart("progress-part", "Progress/progress.html");

/** The first line, for {running, waitSeconds, reached, added, failed, error}. */
function progressTitle(service, { running, waitSeconds, reached, added, failed, error }) {
    if (error) return `The sync stopped: ${error}`;
    if (!running) return added > 0 ? "Your rides are up to date." : failed > 0 ? "No new rides were saved." : "No new rides.";
    if (waitSeconds > 0) {
        const time = timeOfDay.format(Date.now() + waitSeconds * 1000);
        return `${service.name} allows no more requests right now. The sync goes on by itself at ${time} if this page `
            + "stays open. Otherwise, sync again later: it goes on where it was.";
    }
    return reached == null ? "Looking for new rides…" : `Looking at the rides of ${longDate.format(reached)}…`;
}

/** Shows {@code progress} from the server in the panel of the service. */
function showSyncProgress(service, progress) {
    const holder = document.querySelector(`.service[data-service="${CSS.escape(service.id)}"] .service-progress`);
    if (!holder.firstElementChild) {
        holder.append(el("progress-template").content.firstElementChild.cloneNode(true));
    }
    const { added = 0, exists = 0, failed = 0, problems = [] } = progress;
    holder.querySelector(".sync-progress-title").textContent = progressTitle(service, progress);
    holder.querySelector(".sync-progress-counts").textContent =
        `${added} new · ${exists} already here · ${failed} failed`;
    holder.querySelector(".sync-progress-problems").replaceChildren(...problems.map((problem) => {
        const item = document.createElement("li");
        item.textContent = problem;
        return item;
    }));
}
