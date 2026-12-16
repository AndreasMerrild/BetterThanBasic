"use strict";

// The Equipment pane of the ride page: which chain this ride was ridden with. The server knows which
// chain was in use when the ride started ("auto"); another one, or none, can be chosen here instead.

/** Shows what can be chosen: {choice, automatic, chains: [{id, name}]}, as the server sends it. */
function renderRideEquipment({ choice, automatic, chains }) {
    const choices = [
        { id: "auto", name: "Automatic", note: automatic ? `${automatic}, in use when the ride started` : "no chain was in use when the ride started" },
        ...chains,
        { id: "none", name: "No chain", note: "for example another bike" },
    ];
    el("ride-chain-empty").hidden = chains.length > 0;
    el("ride-chains").hidden = chains.length === 0;
    el("ride-chains").replaceChildren(...choices.map(({ id, name, note = "" }) => {
        const label = el("ride-chain-choice").content.cloneNode(true);
        const input = label.querySelector("input");
        input.value = id;
        input.checked = id === choice;
        input.addEventListener("change", () => chooseRideChain(id, name));
        label.querySelector(".ride-chain-name").textContent = name; // typed by the user, so only as text
        label.querySelector(".ride-chain-note").textContent = note;
        return label;
    }));
}

async function loadRideEquipment() {
    try {
        await loadPart("pane-equipment", "Equipment/ride-equipment.html");
        renderRideEquipment(await apiGet(rideApiPath("/equipment")));
    } catch (error) {
        el("pane-equipment").textContent = `Could not load the equipment: ${error.message}`;
        forgetPane("equipment"); // try again next time the tab is opened
    }
}

async function chooseRideChain(id, name) {
    try {
        await apiPost(rideApiPath("/equipment"), { athlete: currentAthleteId(), chain: id });
        showToast(`Chain of this ride: ${name}, saved.`);
    } catch (error) {
        showToast(`Could not save the chain: ${error.message}`);
        loadRideEquipment(); // back to the saved choice
    }
}

registerPane("equipment", { elementId: "pane-equipment", load: loadRideEquipment });
