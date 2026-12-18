"use strict";

// Explanations as tool tips, everywhere in the program. An element with data-tip="text" (a heading, a
// label, a table heading …) gets a small "i" button after its text; the explanation shows in a bubble
// while the pointer is on it or it has the keyboard focus, and a tap (or click) shows or hides it.
// Changing or removing data-tip later, or putting new elements with it in the page, is picked up by
// itself. Status messages (loading, errors, why something is missing) stay visible text instead.

const infoTipPart = new URL("info-tip.html", document.currentScript.src);
let infoTipCount = 0;
/** The "i" button whose explanation is showing, or null. */
let infoTipShown = null;

function infoTipBubble() {
    return document.getElementById("info-tip-bubble");
}

/** Shows {@code button}'s explanation under it (above it when there is no room below). */
function showInfoTip(button) {
    const bubble = infoTipBubble();
    if (infoTipShown && infoTipShown !== button) infoTipShown.setAttribute("aria-expanded", "false");
    infoTipShown = button;
    button.setAttribute("aria-expanded", "true");
    bubble.textContent = button.querySelector(".info-tip-text").textContent;
    if (bubble.matches(":popover-open")) bubble.hidePopover(); // shown again on top of an open dialog
    bubble.showPopover();
    const at = button.getBoundingClientRect();
    const width = bubble.offsetWidth;
    const height = bubble.offsetHeight;
    const left = Math.min(Math.max(8, at.left + at.width / 2 - width / 2), window.innerWidth - width - 8);
    const below = at.bottom + 6;
    bubble.style.left = `${left}px`;
    bubble.style.top = `${below + height > window.innerHeight - 8 ? Math.max(8, at.top - height - 6) : below}px`;
}

function hideInfoTip() {
    if (!infoTipShown) return;
    infoTipShown.setAttribute("aria-expanded", "false");
    infoTipShown = null;
    const bubble = infoTipBubble();
    if (bubble.matches(":popover-open")) bubble.hidePopover();
}

/** Gives {@code element} its "i" button with the text of its data-tip, or takes it away when that is gone. */
function addInfoTip(element) {
    const text = element.dataset.tip;
    let button = element.querySelector(":scope > .info-tip");
    if (!text) {
        if (button === infoTipShown) hideInfoTip();
        button?.remove();
        return;
    }
    if (!button) {
        button = document.getElementById("info-tip-button").content.firstElementChild.cloneNode(true);
        const id = `info-tip-text-${++infoTipCount}`;
        button.querySelector(".info-tip-text").id = id;
        button.setAttribute("aria-describedby", id);
        button.setAttribute("aria-expanded", "false");
        button.addEventListener("mouseenter", () => showInfoTip(button));
        button.addEventListener("mouseleave", hideInfoTip);
        button.addEventListener("focus", () => showInfoTip(button));
        button.addEventListener("blur", hideInfoTip);
        button.addEventListener("click", (event) => {
            event.preventDefault(); // e.g. inside a label: do not act on its field
            event.stopPropagation(); // nor on a clickable row or header around it
            if (infoTipShown === button && event.pointerType !== "mouse") hideInfoTip();
            else showInfoTip(button);
        });
        element.append(button);
    }
    const textHolder = button.querySelector(".info-tip-text");
    if (textHolder.textContent !== text) {
        textHolder.textContent = text;
        if (infoTipShown === button) showInfoTip(button);
    }
}

/** Puts info-tip.html in the page, then gives every data-tip element its button, now and later. */
const infoTipReady = (async () => {
    const holder = document.createElement("div");
    holder.id = "info-tip-part";
    document.body.append(holder);
    await loadPart("info-tip-part", infoTipPart);
    document.querySelectorAll("[data-tip]").forEach(addInfoTip);
    new MutationObserver((changes) => {
        for (const change of changes) {
            if (change.type === "attributes") {
                addInfoTip(change.target);
                continue;
            }
            if (change.target.dataset?.tip !== undefined) addInfoTip(change.target); // its text was replaced
            for (const node of change.addedNodes) {
                if (node.nodeType !== Node.ELEMENT_NODE) continue;
                if (node.matches("[data-tip]")) addInfoTip(node);
                node.querySelectorAll("[data-tip]").forEach(addInfoTip);
            }
        }
    }).observe(document.body, { subtree: true, childList: true, attributes: true, attributeFilter: ["data-tip"] });
    // Escape closes a showing explanation first, before it would close a dialog it is in.
    document.addEventListener("keydown", (event) => {
        if (event.key !== "Escape" || !infoTipShown) return;
        hideInfoTip();
        event.preventDefault();
        event.stopPropagation();
    }, true);
    window.addEventListener("scroll", hideInfoTip, true);
    window.addEventListener("resize", hideInfoTip);
})().catch((error) => console.error("Could not load the tool tips:", error));
