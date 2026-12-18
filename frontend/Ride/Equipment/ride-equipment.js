"use strict";

// The Equipment pane of the ride page: whether this ride was indoor or outdoor (see IndoorOutdoor/), and
// which chain it was ridden with, each in a dropdown. The server knows which chain was in use when the
// ride started ("auto"); another one, or none, can be chosen here instead.

/** Fills a dropdown with [{value, text}] and selects {@code chosen}. Texts typed by the user go in as text only. */
function fillRideSelect(select, options, chosen) {
    select.replaceChildren(...options.map(({ value, text }) => {
        const option = document.createElement("option");
        option.value = value;
        option.textContent = text;
        return option;
    }));
    select.value = chosen;
}

/** Shows what can be chosen: {choice, automatic, chains: [{id, name}]}, as the server sends it. */
function renderRideEquipment({ choice, automatic, chains }) {
    el("ride-chain-empty").hidden = chains.length > 0;
    const select = el("ride-chains");
    select.hidden = chains.length === 0;
    fillRideSelect(select, [
        { value: "auto", text: `Automatic (${automatic ?? "no chain"})` },
        ...chains.map(({ id, name }) => ({ value: id, text: name })),
        { value: "none", text: "No chain (for example another bike)" },
    ], choice);
    select.onchange = () => chooseRideChain(select.value, select.selectedOptions[0].textContent);
}

async function loadRideEquipment() {
    try {
        await loadPart("pane-equipment", "Equipment/ride-equipment.html");
        const equipment = await apiGet(rideApiPath("/equipment"));
        renderRideEquipment(equipment);
        await renderRideIndoorOutdoor(equipment.indoorOutdoor);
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
