"use strict";

// The wheelset of the ride, in the Equipment pane of the ride page. The server knows which wheelset was in
// use on the ride's bike when the ride started ("auto"); another one of that bike, or none, can be chosen here.

/** Shows the wheelset, {choice, automatic, wheels: [{id, name}]} as the server sends it; nothing without a bike. */
async function renderRideWheel({ bike, wheel: { choice, automatic, wheels } }) {
    await loadPart("ride-wheel", "Equipment/Wheel/ride-wheel.html");
    el("ride-wheel").hidden = bike.name == null;
    el("ride-wheel-empty").hidden = wheels.length > 0;
    const select = el("ride-wheels");
    select.hidden = wheels.length === 0;
    fillRideSelect(select, [
        { value: "auto", text: `Automatic (${automatic ?? "no wheelset"})` },
        ...wheels.map(({ id, name }) => ({ value: id, text: name })),
        { value: "none", text: "No wheelset" },
    ], choice);
    select.addEventListener("change", () => chooseRideWheel(select.value, select.selectedOptions[0].textContent));
}

async function chooseRideWheel(id, name) {
    try {
        await apiPost(rideApiPath("/equipment"), { athlete: currentAthleteId(), wheel: id });
        showToast(`Wheelset of this ride: ${name}, saved.`);
    } catch (error) {
        showToast(`Could not save the wheelset: ${error.message}`);
        loadRideEquipment(); // back to the saved choice
    }
}
