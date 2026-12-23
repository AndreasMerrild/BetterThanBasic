"use strict";

// The bike of the ride, in the Equipment pane of the ride page. The server knows which bike was in use when
// the ride started ("auto"); another one can be chosen here instead, and then the parts to
// choose from are those of that bike.

/** Shows what can be chosen: {choice, automatic, bikes: [{id, name}]}, as the server sends it. */
async function renderRideBike({ choice, automatic, bikes }) {
    await loadPart("ride-bike", "Equipment/Bike/ride-bike.html");
    el("ride-bike-empty").hidden = bikes.length > 0;
    const select = el("ride-bikes");
    select.hidden = bikes.length === 0;
    fillRideSelect(select, [
        { value: "auto", text: `Automatic (${automatic ?? "no bike"})` },
        ...bikes.map(({ id, name }) => ({ value: id, text: name })),
    ], choice);
    select.addEventListener("change", () => chooseRideBike(select.value, select.selectedOptions[0].textContent));
}

async function chooseRideBike(id, name) {
    try {
        const equipment = await apiPost(rideApiPath("/equipment"), { athlete: currentAthleteId(), bike: id });
        renderRideChain(equipment); // the parts of this bike
        await renderRideWheel(equipment);
        await renderRideTyre(equipment);
        showToast(`Bike of this ride: ${name}, saved.`);
    } catch (error) {
        showToast(`Could not save the bike: ${error.message}`);
        loadRideEquipment(); // back to the saved choice
    }
}
