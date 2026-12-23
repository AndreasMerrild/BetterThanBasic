"use strict";

// BetterThanBasic home page: the start page (index.html forwards here) and where the banner's logo
// leads. Its parts have their own folders under Home/, like the other pages: EquipmentInUse/ so far.

/** Fetches and draws the page's data; runs again after the athlete settings change. */
function loadHome() {
    loadEquipmentInUse();
}

setupAthleteMenu(loadHome);
loadHome();
