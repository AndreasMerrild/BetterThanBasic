"use strict";

// The summary column at the start of each calendar week: week number, totals, CTL, ATL and TSB.
// The server works out every number (/api/calendar); this only formats them.

/** HTML for one week's summary cell, from a week of the /api/calendar answer. */
function weekSummary(week) {
    const totals = week.totals;
    const rideRows = totals.rides === 0 ? "" : `
            <tr><td>Duration</td><td>${formatDuration(totals.durationSeconds)}</td></tr>
            <tr><td>Distance</td><td>${fixed(totals.distanceKm, 1)} km</td></tr>
            <tr><td>TSS</td><td>${totals.tss == null ? "–" : fixed(totals.tss)}</td></tr>`;
    // CTL, ATL and TSB on the week's Sunday (or today); none for future weeks.
    const ctlRow = week.ctl == null ? "" : `
            <tr title="Chronic training load: 42-day exponentially weighted average of daily TSS, at the end of the week"><td>CTL</td><td>${fixed(week.ctl)}</td></tr>`;
    const atlRow = week.atl == null ? "" : `
            <tr title="Acute training load: 7-day exponentially weighted average of daily TSS, at the end of the week"><td>ATL</td><td>${fixed(week.atl)}</td></tr>`;
    const tsbRow = week.tsb == null ? "" : `
            <tr title="Training stress balance (form): CTL minus ATL, at the end of the week"><td>TSB</td><td>${fixed(week.tsb)}</td></tr>`;
    const loadRows = ctlRow + atlRow + tsbRow;
    const rows = rideRows || loadRows ? `<table>${rideRows}${loadRows}</table>` : "";
    return `<div class="week-summary"><div class="band">Week ${week.isoWeek}</div>${rows}</div>`;
}
