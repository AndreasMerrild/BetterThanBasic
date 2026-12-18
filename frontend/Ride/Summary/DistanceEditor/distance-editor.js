"use strict";

// Typing in the distance (e.g. an indoor ride): a pencil after the Distance value in the Summary
// pane that turns the row into a small form.

/**
 * Adds the pencil button to {@code dd}. {@code onSaved(result)} runs after the server stored the
 * new distance, with its answer ({ride: the ride's new summary, ...}).
 */
function addDistanceEditor(dd, metrics, onSaved) {
    const button = document.createElement("button");
    button.type = "button";
    button.className = "edit-value";
    button.title = "Change the distance (e.g. for an indoor ride)";
    button.setAttribute("aria-label", "Change the distance");
    button.innerHTML = ICONS.edit;
    button.addEventListener("click", () => openDistanceForm(dd, metrics, onSaved));
    dd.append(button);
}

function openDistanceForm(dd, metrics, onSaved) {
    const shown = [...dd.childNodes];
    const form = document.createElement("form");
    form.className = "distance-form";
    const input = document.createElement("input");
    input.type = "number";
    input.min = "0";
    input.max = "2000";
    input.step = "0.01";
    input.required = true;
    input.setAttribute("aria-label", "Distance in km");
    input.value = metrics.distanceKm == null ? "" : String(Math.round(metrics.distanceKm * 100) / 100);
    const unit = document.createElement("small");
    unit.textContent = "km";
    const save = document.createElement("button");
    save.type = "submit";
    save.className = "primary";
    save.textContent = "Save";
    const cancel = document.createElement("button");
    cancel.type = "button";
    cancel.textContent = "Cancel";
    const error = document.createElement("div");
    error.className = "distance-error";
    error.setAttribute("role", "alert");
    form.append(input, unit, save, cancel);
    if (metrics.distanceEdited) {
        const reset = document.createElement("button");
        reset.type = "button";
        reset.textContent = "Use recorded";
        reset.title = metrics.recordedDistanceKm == null ? "Go back to no distance"
            : `Go back to the recorded ${fixed(metrics.recordedDistanceKm, 2)} km`;
        reset.addEventListener("click", () => submitDistance(""));
        form.append(reset);
    }
    form.append(error);

    const close = () => dd.replaceChildren(...shown);
    cancel.addEventListener("click", close);
    form.addEventListener("keydown", (event) => {
        if (event.key === "Escape") close();
    });
    form.addEventListener("submit", (event) => {
        event.preventDefault();
        submitDistance(input.value);
    });

    async function submitDistance(km) {
        for (const control of form.elements) control.disabled = true;
        error.textContent = "";
        try {
            const response = await fetch(apiUrl(rideApiPath("/distance"), { km }), {
                method: "POST",
                headers: { ...WRITE_HEADERS, ...sessionHeaders() },
            });
            const result = await response.json().catch(() => ({}));
            if (!response.ok) throw new Error(result.error || `Server answered ${response.status}`);
            await forgetKeptRideSummary(rideId).catch(() => {}); // with own files: work it out again next session
            await onSaved(result);
        } catch (err) {
            error.textContent = `Not saved: ${err.message}`;
            for (const control of form.elements) control.disabled = false;
        }
    }

    dd.replaceChildren(form);
    input.focus();
    input.select();
}
