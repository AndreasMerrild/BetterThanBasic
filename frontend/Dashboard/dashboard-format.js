"use strict";

// Formatting shared by the dashboard's parts.

/** 1 → "1 s", 90 → "1 min 30 s", 1200 → "20 min", 7200 → "2 h". */
function formatDurationLabel(seconds) {
    if (seconds < 60) return `${seconds} s`;
    if (seconds < 3600) {
        const minutes = Math.floor(seconds / 60);
        const rest = seconds % 60;
        return rest ? `${minutes} min ${rest} s` : `${minutes} min`;
    }
    const hours = seconds / 3600;
    return Number.isInteger(hours) ? `${hours} h` : `${Math.floor(hours)} h ${Math.round((seconds % 3600) / 60)} min`;
}

const dateOnly = new Intl.DateTimeFormat(undefined, { day: "numeric", month: "short", year: "numeric" });
const wholeNumber = new Intl.NumberFormat(undefined, { maximumFractionDigits: 0 });
const watts = (value) => `${wholeNumber.format(value)} W`;

/**
 * The rides FTP, CP and the zones are worked out from, as text: "last 90 days" or "1 Jan – 31 Mar 2025".
 * The server caps this at the last 90 days of the period, so old efforts do not keep the threshold high.
 */
function windowText(thresholdWindow) {
    if (thresholdWindow.kind === "days") return `last ${thresholdWindow.days} days`;
    if (thresholdWindow.kind === "custom") return periodLabel(thresholdWindow);
    return "all time";
}
