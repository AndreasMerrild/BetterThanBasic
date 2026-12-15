"use strict";

// Equipment page: the athlete's equipment from /api/equipment. Chains can be added and chosen, with the
// km already on them (see Chains/); tyres and wheels are still empty.

function showEquipment(equipment) {
    renderChains(equipment.chains, useChain, saveChainKm);
}

/** Fetches and draws the page's data; runs again after the athlete settings change. */
async function loadEquipment() {
    try {
        showEquipment(await apiGet("/api/equipment"));
    } catch (error) {
        showToast(`Could not load the equipment: ${error.message}`);
    }
}

/** Adds a chain with the km already on it ("" = none); answers whether that worked. */
async function addChain(name, km) {
    try {
        showEquipment(await apiPost("/api/equipment/chains", { athlete: currentAthleteId(), name, km }));
        return true;
    } catch (error) {
        showToast(`Could not add the chain: ${error.message}`);
        return false;
    }
}

async function useChain(id) {
    try {
        showEquipment(await apiPost("/api/equipment/chains/use", { athlete: currentAthleteId(), id }));
        document.querySelector("#chains input:checked").focus(); // the list was drawn again
    } catch (error) {
        showToast(`Could not choose the chain: ${error.message}`);
        loadEquipment(); // back to the chain that is still in use
    }
}

/** Saves the km already on a chain. The list is not drawn again, so the cursor stays where it is. */
async function saveChainKm(chain, km) {
    try {
        await apiPost("/api/equipment/chains/km", { athlete: currentAthleteId(), id: chain.id, km });
        showToast(`${chain.name}: ${km || 0} km saved.`);
    } catch (error) {
        showToast(`Could not save the km: ${error.message}`);
        loadEquipment(); // back to the saved km
    }
}

wireChainForm(addChain);
setupAthleteMenu(loadEquipment);
loadEquipment();
