"use strict";

// The time-in-zones card in the Summary pane: how long the ride spent in each power zone, and what
// share of the ride that was. The server works out the numbers (the "powerZones" part of /analysis).

/** "42.3" for a share in percent; "<0.1" for a little time that would round to nothing. */
function zoneShareText(percent, seconds) {
    return seconds > 0 && percent < 0.05 ? "<0.1" : fixed(percent, 1);
}

/** The card for {@code powerZones}, shaped like the metric cards beside it. */
function timeInZonesCard(powerZones) {
    const card = document.createElement("section");
    card.className = "summary-group summary-zones";
    const heading = document.createElement("h2");
    heading.textContent = "Time in power zones";
    const list = document.createElement("div");
    list.className = "zones-list";
    card.append(heading, list);

    const note = document.createElement("div");
    note.className = "group-note";
    if (!powerZones || !powerZones.available) {
        note.textContent = powerZones ? powerZones.reason : "No zones for this ride.";
        list.append(note);
        return card;
    }

    for (const zone of powerZones.zones) {
        const row = document.createElement("div");
        row.className = `zones-row zone-${zone.number}`;
        row.classList.toggle("empty", zone.seconds <= 0);
        row.title = zone.openEnded ? `${zone.fromWatts}+ W` : `${zone.fromWatts}–${zone.toWatts} W`;

        const name = document.createElement("span");
        name.className = "zones-name";
        const number = document.createElement("span");
        number.className = "zones-number";
        number.textContent = `Z${zone.number}`;
        name.append(number, document.createTextNode(` ${zone.name}`));

        const time = document.createElement("span");
        time.className = "zones-time";
        time.textContent = zone.seconds > 0 ? formatDuration(zone.seconds) : "–";

        const share = document.createElement("span");
        share.className = "zones-share";
        share.textContent = zoneShareText(zone.percent, zone.seconds);
        const unit = document.createElement("small");
        unit.textContent = " %";
        share.append(unit);

        const bar = document.createElement("span");
        bar.className = "zones-bar";
        const fill = document.createElement("span");
        fill.style.width = `${Math.min(100, zone.percent)}%`;
        bar.append(fill);

        row.append(name, time, share, bar);
        list.append(row);
    }

    const basis = powerZones.basedOn === "CP" ? "Critical Power" : "FTP";
    const source = powerZones.fromHeadUnit ? "the head unit's FTP" : `your ${basis}`;
    note.textContent = `Zones from ${source} of ${powerZones.thresholdWatts} W, as IF and TSS. `
        + `Share of ${formatDuration(powerZones.totalSeconds)} with power; pauses are left out.`;
    list.append(note);
    return card;
}
