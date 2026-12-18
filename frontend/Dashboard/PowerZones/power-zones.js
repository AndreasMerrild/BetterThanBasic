"use strict";

// The power zone and sweet-spot table beside the dashboard's charts.
// The server works out every number from FTP or CP; this only lays them out.

function renderZones(zones, thresholdWindow) {
    const span = windowText(thresholdWindow);
    const basis = zones.basedOn === "CP" ? "Critical Power" : "FTP";
    const note = el("zones-note");
    const title = el("zones-title");
    const table = el("zones");
    table.replaceChildren();
    if (!zones.available) {
        delete title.dataset.tip;
        note.hidden = false;
        note.textContent = zones.basedOn === "CP"
            ? `Needs efforts of 2–3:20 and 12–20 minutes in the ${span} to work out Critical Power.`
            : `Needs a 20 minute effort in the ${span} to work out FTP.`;
        return;
    }
    note.hidden = true;
    title.dataset.tip = `From ${basis} ${watts(zones.thresholdWatts)} (${span}). Change the basis in Athlete settings.`;

    const head = table.createTHead().insertRow();
    for (const heading of ["Zone", "Watts", `% of ${zones.basedOn}`]) {
        const th = document.createElement("th");
        th.textContent = heading;
        head.append(th);
    }
    const body = table.createTBody();
    const addRow = (zone, className) => {
        const row = body.insertRow();
        if (className) row.className = className;
        const name = row.insertCell();
        const number = document.createElement("span");
        number.className = "zone-number";
        number.textContent = zone.number ? `Z${zone.number}` : "SS";
        name.append(number, document.createTextNode(` ${zone.name}`));
        const range = row.insertCell();
        range.className = "num";
        range.textContent = zone.openEnded ? `${wholeNumber.format(zone.fromWatts)}+`
            : `${wholeNumber.format(zone.fromWatts)}–${wholeNumber.format(zone.toWatts)}`;
        const percent = row.insertCell();
        percent.className = "num";
        percent.textContent = zone.openEnded ? `${zone.fromPercent}%+` : `${zone.fromPercent}–${zone.toPercent}%`;
    };
    for (const zone of zones.zones) addRow(zone, `zone-${zone.number}`);
    addRow(zones.sweetSpot, "sweet-spot");
}
