"use strict";

// The "Indoor or outdoor" panel of the equipment page: whether rides are indoor or outdoor by default
// from now on. The server keeps when the standard changed, so earlier rides keep theirs.

/** Puts indoor-outdoor.html in the page, once. */
const indoorOutdoorReady = loadPart("indoor-outdoor", "IndoorOutdoor/indoor-outdoor.html");

/** Shows the standard {standard: "indoor"|"outdoor"}; {@code onChoose(standard)} runs when another is chosen. */
async function renderIndoorOutdoor({ standard }, onChoose) {
    try {
        await indoorOutdoorReady;
    } catch (error) {
        showToast(`Could not show indoor or outdoor: ${error.message}`);
        return;
    }
    for (const input of document.querySelectorAll("#indoor-outdoor input[type=radio]")) {
        input.checked = input.value === standard;
        input.onchange = () => onChoose(input.value);
    }
}
