"use strict";

// Equipment page: the athlete's equipment from /api/equipment. Chains can be added and chosen, with the
// km already on them and their last waxing (see Chains/); each
// waxed chain shows its km since that waxing (see SinceWax/); rides are indoor or outdoor by default
// (see IndoorOutdoor/); tyres and wheels are still empty.

function showEquipment(equipment) {
    renderChains(equipment.chains, { use: useChain, km: saveChainKm, wax: saveChainWax });
    renderSinceWax(equipment.chains);
    renderIndoorOutdoor(equipment.indoorOutdoor, setIndoorOutdoorStandard);
}

/** Fetches and draws the page's data; runs again after the athlete settings change. */
async function loadEquipment() {
    try {
        showEquipment(await apiGet("/api/equipment"));
    } catch (error) {
        showToast(`Could not load the equipment: ${error.message}`);
    }
}

/** POSTs a change for the current athlete; the time zone lets the server tell whether a date is in the future. */
function postChange(path, params) {
    return apiPost(path, { athlete: currentAthleteId(), tz: TIME_ZONE, ...params });
}

/** Adds a chain {name, km, waxed, lastWaxed}; answers whether that worked. */
async function addChain(chain) {
    try {
        showEquipment(await postChange("/api/equipment/chains", chain));
        return true;
    } catch (error) {
        showToast(`Could not add the chain: ${error.message}`);
        return false;
    }
}

async function useChain(id) {
    try {
        showEquipment(await postChange("/api/equipment/chains/use", { id }));
        document.querySelector("#chains input[type=radio]:checked").focus(); // the list was drawn again
    } catch (error) {
        showToast(`Could not choose the chain: ${error.message}`);
        loadEquipment(); // back to the chain that is still in use
    }
}

/**
 * Saves the total km on a chain, the new starting point that later rides are added to. The list is not
 * drawn again, so the cursor stays where it is. Answers the chain as saved, or nothing when that failed.
 */
async function saveChainKm(chain, km) {
    try {
        const equipment = await postChange("/api/equipment/chains/km", { id: chain.id, km });
        showToast(`${chain.name}: ${km || 0} km saved.`);
        return equipment.chains.find((saved) => saved.id === chain.id);
    } catch (error) {
        showToast(`Could not save the km: ${error.message}`);
        loadEquipment(); // back to the saved km
    }
}

/** Saves whether a chain is waxed and when it last was; like the km, without drawing the list again. */
async function saveChainWax(chain, { waxed, lastWaxed }) {
    try {
        const equipment = await postChange("/api/equipment/chains/wax", { id: chain.id, waxed, lastWaxed });
        renderSinceWax(equipment.chains); // the km count from the new date
        showToast(waxed
            ? `${chain.name}: last waxed ${longDate.format(parseKey(lastWaxed))}, saved.`
            : `${chain.name}: not waxed, saved.`);
    } catch (error) {
        showToast(`Could not save the waxing: ${error.message}`);
        loadEquipment(); // back to the saved waxing
    }
}

/** Makes rides indoor or outdoor by default from now on. */
async function setIndoorOutdoorStandard(standard) {
    try {
        await postChange("/api/equipment/indoor-outdoor", { standard });
        showToast(`Rides from now on are ${standard}, saved.`);
    } catch (error) {
        showToast(`Could not save indoor or outdoor: ${error.message}`);
        loadEquipment(); // back to the saved standard
    }
}

wireChainForm(addChain);
setupAthleteMenu(loadEquipment);
loadEquipment();
