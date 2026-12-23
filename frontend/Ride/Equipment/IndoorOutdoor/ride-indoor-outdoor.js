"use strict";

// Indoor or outdoor, in the Equipment pane of the ride page. The server knows the standard when the ride
// started ("auto"); indoor or outdoor can be chosen here instead, in a dropdown.

const INDOOR_OUTDOOR_NAMES = { auto: "Automatic", indoor: "Indoor", outdoor: "Outdoor" };

/** Shows the choice {choice, automatic}, as the server sends it, in the pane's #ride-indoor-outdoor. */
async function renderRideIndoorOutdoor({ choice, automatic }) {
    await loadPart("ride-indoor-outdoor", "Equipment/IndoorOutdoor/ride-indoor-outdoor.html");
    el("ride-indoor-outdoor-automatic").textContent = `Automatic (${INDOOR_OUTDOOR_NAMES[automatic]})`;
    const select = el("ride-indoor-outdoor-choice");
    select.value = choice;
    select.addEventListener("change", () => chooseRideIndoorOutdoor(select.value));
}

async function chooseRideIndoorOutdoor(choice) {
    try {
        const equipment = await apiPost(rideApiPath("/equipment"), { athlete: currentAthleteId(), indoorOutdoor: choice });
        const { automatic } = equipment.indoorOutdoor;
        renderRideWheel(equipment); // indoor rides do not count for the wheelset and tyres
        renderRideTyre(equipment);
        showToast(choice === "auto"
            ? `This ride: ${INDOOR_OUTDOOR_NAMES[automatic].toLowerCase()} (automatic), saved.`
            : `This ride: ${INDOOR_OUTDOOR_NAMES[choice].toLowerCase()}, saved.`);
    } catch (error) {
        showToast(`Could not save indoor or outdoor: ${error.message}`);
        loadRideEquipment(); // back to the saved choice
    }
}
