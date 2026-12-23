"use strict";

// BetterThanBasic home page: the start page (index.html forwards here) and where the banner's logo
// leads. Its parts have their own folders under Home/, like the other pages: Welcome/ (text only,
// shows itself), TrainingLoad/ and EquipmentInUse/ so far.

/** Fetches and draws the page's data; runs again after the athlete settings change. */
function loadHome() {
    loadHomeTrainingLoad();
    loadEquipmentInUse();
}

setupAthleteMenu(loadHome);
loadHome();
