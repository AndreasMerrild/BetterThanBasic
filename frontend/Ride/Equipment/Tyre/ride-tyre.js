"use strict";

// The tyres of the ride, in the Equipment pane of the ride page. The server knows which set of tyres was in
// use on the ride's bike when the ride started ("auto"); another one of that bike, or none, can be chosen here.
// The km of an indoor ride do not count for the set of tyres (the server decides); then a note says so.

/**
 * Shows the set of tyres, {choice, automatic, tyres: [{id, name}], counts} as the server sends it; nothing without
 * a bike.
 */
async function renderRideTyre({ bike, tyre: { choice, automatic, tyres, counts } }) {
    await loadPart("ride-tyre", "Equipment/Tyre/ride-tyre.html");
    el("ride-tyre").hidden = bike.name == null;
    el("ride-tyre-empty").hidden = tyres.length > 0;
    el("ride-tyre-indoor").hidden = counts || tyres.length === 0; // an indoor ride: the server leaves its km out
    const select = el("ride-tyres");
    select.hidden = tyres.length === 0;
    fillRideSelect(select, [
        { value: "auto", text: `Automatic (${automatic ?? "no tyres"})` },
        ...tyres.map(({ id, name }) => ({ value: id, text: name })),
        { value: "none", text: "No tyres" },
    ], choice);
    select.addEventListener("change", () => chooseRideTyre(select.value, select.selectedOptions[0].textContent));
}

async function chooseRideTyre(id, name) {
    try {
        await apiPost(rideApiPath("/equipment"), { athlete: currentAthleteId(), tyre: id });
        showToast(`Tyres of this ride: ${name}, saved.`);
    } catch (error) {
        showToast(`Could not save the tyres: ${error.message}`);
        loadRideEquipment(); // back to the saved choice
    }
}
