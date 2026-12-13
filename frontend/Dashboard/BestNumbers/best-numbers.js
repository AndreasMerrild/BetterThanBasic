"use strict";

// The "Best numbers" table: best power for each duration in the period, with a link to the ride,
// and (when a period is chosen) how it compares with the best ever.

function rideLink(best) {
    const link = document.createElement("a");
    link.href = rideUrl(best.rideId);
    link.textContent = dateOnly.format(new Date(best.rideStart));
    return link;
}

function renderBestNumbers(rows, comparing) {
    const table = el("bests");
    table.replaceChildren();
    const head = table.createTHead().insertRow();
    const headings = ["Duration", "Best power", "Ride"];
    if (comparing) headings.push("Best ever", "Of best ever");
    for (const heading of headings) {
        const th = document.createElement("th");
        th.textContent = heading;
        head.append(th);
    }
    const body = table.createTBody();
    if (rows.length === 0) {
        const cell = body.insertRow().insertCell();
        cell.colSpan = headings.length;
        cell.className = "empty";
        cell.textContent = "No rides with power data yet.";
        return;
    }
    const anyInPeriod = rows.some((row) => row.best);
    for (const row of rows) {
        const tr = body.insertRow();
        tr.insertCell().textContent = formatDurationLabel(row.seconds);

        const best = tr.insertCell();
        best.className = "num";
        best.textContent = row.best ? watts(row.best.watts) : "–";

        const ride = tr.insertCell();
        if (row.best) {
            ride.append(rideLink(row.best));
        } else {
            ride.textContent = anyInPeriod ? "no ride long enough" : "no rides with power";
            ride.className = "muted";
        }

        if (comparing) {
            const ever = tr.insertCell();
            ever.className = "num";
            ever.textContent = watts(row.bestEver.watts);
            const share = tr.insertCell();
            share.className = "num";
            if (row.isBestEver) {
                share.textContent = "★ best ever";
                share.classList.add("record");
            } else {
                share.textContent = row.percentOfBestEver == null ? "–" : `${row.percentOfBestEver}%`;
            }
        }
    }
}
