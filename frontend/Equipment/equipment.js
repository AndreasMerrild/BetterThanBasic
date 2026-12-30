"use strict";

// Equipment page: the athlete's equipment from /api/equipment, grouped by bike (see Bikes/). Only the equipment
// of the bike chosen there is shown: its chains can be added and chosen, with their total km and last waxing
// (see Chains/), and each waxed chain shows its km since that waxing (see SinceWax/); its wheelsets and
// tyres work the same, without waxing, but tyres can be tubeless (see Wheels/ and Tyres/). All of it can be
// deleted after a popup tells what that does (see DeleteDialog/).
// Whether rides are indoor or outdoor by default (see IndoorOutdoor/) does not depend on the bike.

/** The equipment as the server last sent it. */
let latestEquipment = null;
/** The id of the bike whose equipment is shown; null = the one in use. */
let shownBikeId = null;

/** The bike whose equipment is shown: the chosen one, else the one in use; undefined when there are no bikes. */
function shownBike() {
    const { bikes } = latestEquipment;
    return bikes.find((bike) => bike.id === shownBikeId) ?? bikes.find((bike) => bike.inUse) ?? bikes[0];
}

function showEquipment(equipment) {
    latestEquipment = equipment;
    const bike = shownBike();
    renderBikes(equipment.bikes, bike,
        { show: showBike, use: useBike, rename: renameBike, add: addBike, delete: deleteBike });
    el("bike-equipment").hidden = !bike;
    el("bike-heading-name").textContent = bike ? bike.name : ""; // typed by the user, so only as text
    const chains = bike ? bike.chains : [];
    renderChains(chains, { use: useChain, km: saveChainKm, wax: saveChainWax, delete: deleteChain });
    renderSinceWax(chains);
    renderWheels(bike ? bike.wheels : [], wheelActions);
    renderTyres(bike ? bike.tyres : [], tyreActions);
    renderIndoorOutdoor(equipment.indoorOutdoor, setIndoorOutdoorStandard);
}

/** Fetches and draws the page's data; runs again after the athlete settings change. */
async function loadEquipment() {
    try {
        await datedTickReady;
        showEquipment(await apiGet("/api/equipment"));
    } catch (error) {
        showToast(`Could not load the equipment: ${error.message}`);
    }
}

/** POSTs a change for the current athlete; the time zone lets the server tell whether a date is in the future. */
function postChange(path, params) {
    return apiPost(path, { athlete: currentAthleteId(), tz: TIME_ZONE, ...params });
}

/** The parts in {@code list} ("chains", "wheels" or "tyres") of every bike, as another one may be shown by now. */
function allParts(list) {
    return latestEquipment.bikes.flatMap((bike) => bike[list]);
}

/**
 * Saves a tick box with its date (see DatedTick/), {@code answer}, of a part in {@code list}. The list is not drawn
 * again, so the cursor stays where it is. Answers the part as saved, or nothing when that failed.
 */
async function saveDatedTick(list, action, part, answer, message) {
    try {
        latestEquipment = await postChange(`/api/equipment/${list}/${action}`, { id: part.id, ...answer });
        showToast(`${part.name}: ${message}, saved.`);
        return allParts(list).find((saved) => saved.id === part.id);
    } catch (error) {
        showToast(`${part.name} could not be saved: ${error.message}`);
        loadEquipment(); // back to what is saved
    }
}

// ---------- Bikes ----------

/** Shows the equipment of this bike; which bike is in use does not change. */
function showBike(id) {
    shownBikeId = id;
    showEquipment(latestEquipment);
}

/** Adds a bike and shows it; answers whether that worked. */
async function addBike(name) {
    try {
        const equipment = await postChange("/api/equipment/bikes", { name });
        shownBikeId = equipment.bikes.at(-1).id;
        showEquipment(equipment);
        return true;
    } catch (error) {
        showToast(`Could not add the bike: ${error.message}`);
        return false;
    }
}

async function useBike(bike) {
    try {
        shownBikeId = bike.id;
        showEquipment(await postChange("/api/equipment/bikes/use", { id: bike.id }));
        showToast(`New rides count for ${bike.name}, saved.`);
    } catch (error) {
        showToast(`Could not choose the bike: ${error.message}`);
        loadEquipment(); // back to the bike that is still in use
    }
}

async function renameBike(bike, name) {
    try {
        showEquipment(await postChange("/api/equipment/bikes/name", { id: bike.id, name }));
        showToast("Name of the bike saved.");
    } catch (error) {
        showToast(`Could not save the name: ${error.message}`);
        loadEquipment(); // back to the saved name
    }
}

/** Deletes a bike with its chains, after showing what that does and asking. */
async function deleteBike(bike) {
    try {
        if (!(await confirmDeletion(await apiGet("/api/equipment/deletion", { bike: bike.id })))) return;
        const equipment = await postChange("/api/equipment/bikes/delete", { id: bike.id });
        if (shownBikeId === bike.id) shownBikeId = null; // show the bike in use instead
        showEquipment(equipment);
        showToast(`${bike.name} deleted.`);
    } catch (error) {
        showToast(`Could not delete the bike: ${error.message}`);
        loadEquipment();
    }
}

// ---------- The chains of the shown bike ----------

/** Adds a chain {name, km, waxed, lastWaxed} to the shown bike; answers whether that worked. */
async function addChain(chain) {
    try {
        showEquipment(await postChange("/api/equipment/chains", { bike: shownBike().id, ...chain }));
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
        latestEquipment = await postChange("/api/equipment/chains/km", { id: chain.id, km });
        showToast(`${chain.name}: ${km || 0} km saved.`);
        return allParts("chains").find((saved) => saved.id === chain.id);
    } catch (error) {
        showToast(`Could not save the km: ${error.message}`);
        loadEquipment(); // back to the saved km
    }
}

/** Saves whether a chain is waxed and when it last was. */
async function saveChainWax(chain, answer) {
    const message = answer.waxed ? `last waxed ${longDate.format(parseKey(answer.lastWaxed))}` : "not waxed";
    if (await saveDatedTick("chains", "wax", chain, answer, message)) {
        renderSinceWax(allParts("chains")); // the km count from the new date
    }
}

/** Deletes a chain, after showing what that does and asking. */
async function deleteChain(chain) {
    try {
        if (!(await confirmDeletion(await apiGet("/api/equipment/deletion", { chain: chain.id })))) return;
        showEquipment(await postChange("/api/equipment/chains/delete", { id: chain.id }));
        showToast(`${chain.name} deleted.`);
    } catch (error) {
        showToast(`Could not delete the chain: ${error.message}`);
        loadEquipment();
    }
}

// ---------- The wheelsets and tyres of the shown bike ----------

/**
 * What the panel of a kind of part without waxing can do: {add, use, km, delete}. {@code list} is its name in the
 * data, in the API and as id of its rows ("wheels"), {@code param} names one in the API ("wheel"), and
 * {@code word} is what one is called in messages.
 */
function partActions(list, param, word) {
    const path = `/api/equipment/${list}`;
    return {
        /** Adds a part {name, km}, tyres with {tubeless, sealantDate} too, to the shown bike; answers whether it did. */
        async add(part) {
            try {
                showEquipment(await postChange(path, { bike: shownBike().id, ...part }));
                return true;
            } catch (error) {
                showToast(`Could not add the ${word}: ${error.message}`);
                return false;
            }
        },
        async use(id) {
            try {
                showEquipment(await postChange(`${path}/use`, { id }));
                document.querySelector(`#${list} input[type=radio]:checked`).focus(); // the list was drawn again
            } catch (error) {
                showToast(`Could not choose the ${word}: ${error.message}`);
                loadEquipment(); // back to the one that is still in use
            }
        },
        /** Saves the total km, like saveChainKm; answers the part as saved, or nothing. */
        async km(part, km) {
            try {
                latestEquipment = await postChange(`${path}/km`, { id: part.id, km });
                showToast(`${part.name}: ${km || 0} km saved.`);
                return allParts(list).find((saved) => saved.id === part.id);
            } catch (error) {
                showToast(`Could not save the km: ${error.message}`);
                loadEquipment(); // back to the saved km
            }
        },
        /** Deletes the part, after showing what that does and asking. */
        async delete(part) {
            try {
                if (!(await confirmDeletion(await apiGet("/api/equipment/deletion", { [param]: part.id })))) return;
                showEquipment(await postChange(`${path}/delete`, { id: part.id }));
                showToast(`${part.name} deleted.`);
            } catch (error) {
                showToast(`Could not delete the ${word}: ${error.message}`);
                loadEquipment();
            }
        },
    };
}

const wheelActions = partActions("wheels", "wheel", "wheelset");
const tyreActions = { ...partActions("tyres", "tyre", "tyres"), tubeless: saveTyreTubeless };

/** Saves whether tyres are tubeless and when the sealant was added; answers the tyres as saved, or nothing. */
function saveTyreTubeless(tyre, answer) {
    const message = answer.tubeless ? `sealant added ${longDate.format(parseKey(answer.sealantDate))}` : "not tubeless";
    return saveDatedTick("tyres", "tubeless", tyre, answer, message);
}

// ---------- Indoor or outdoor ----------

/** Makes rides indoor or outdoor by default from now on. */
async function setIndoorOutdoorStandard(standard) {
    try {
        latestEquipment = await postChange("/api/equipment/indoor-outdoor", { standard });
        showToast(`Rides from now on are ${standard}, saved.`);
    } catch (error) {
        showToast(`Could not save indoor or outdoor: ${error.message}`);
        loadEquipment(); // back to the saved standard
    }
}

datedTickReady.then(() => wireChainForm(addChain), () => {}); // loadEquipment tells when it could not be loaded
setupAthleteMenu(loadEquipment);
loadEquipment();
