"use strict";

// The Equipment pane of the ride page: which bike the ride was ridden on (see Bike/), which of that bike's
// chains, wheelsets (see Wheel/) and tyres (see Tyre/), and whether it was indoor or outdoor (see IndoorOutdoor/), each in a
// dropdown. The server knows which chain was in use on the bike when the ride started ("auto"); another one, or
// none, can be chosen here instead.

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

/** Shows the chain, {choice, automatic, chains: [{id, name}]} as the server sends it; nothing without a bike. */
function renderRideChain({ bike, chain: { choice, automatic, chains } }) {
    el("ride-chain-part").hidden = bike.name == null;
    el("ride-chain-empty").hidden = chains.length > 0;
    const select = el("ride-chains");
    select.hidden = chains.length === 0;
    fillRideSelect(select, [
        { value: "auto", text: `Automatic (${automatic ?? "no chain"})` },
        ...chains.map(({ id, name }) => ({ value: id, text: name })),
        { value: "none", text: "No chain" },
    ], choice);
    select.onchange = () => chooseRideChain(select.value, select.selectedOptions[0].textContent);
}

async function loadRideEquipment() {
    try {
        await loadPart("pane-equipment", "Equipment/ride-equipment.html");
        const equipment = await apiGet(rideApiPath("/equipment"));
        renderRideChain(equipment);
        await renderRideWheel(equipment);
        await renderRideTyre(equipment);
        await renderRideBike(equipment.bike);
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
