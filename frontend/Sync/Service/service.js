"use strict";

// The panels of the sync page, one per service the server knows: whether the athlete's account is connected and what
// can be done with it. A service that was never set up only shows how to do that (see Setup/).

/** Puts service.html (the template) in the page, once. */
const serviceReady = loadPart("service-part", "Service/service.html");

const syncTime = new Intl.DateTimeFormat(undefined, { dateStyle: "long", timeStyle: "short" });

/** What the panel says next to the name. */
function serviceState(service) {
    if (!service.app) return "Not set up yet";
    if (!service.connected) return "Not connected";
    return service.account ? `Connected as ${service.account}` : "Connected";
}

/**
 * Draws a panel for each service [{id, name, developerSite, setupSteps, app, connected, account, lastSync, problem}].
 * {@code actions} is what the panels can do: {saveSetup, connect, finishLogin, sync, disconnect}, each called with
 * the service first.
 */
async function renderServices(services, redirectAddress, actions) {
    await Promise.all([serviceReady, setupReady, finishLoginReady, progressReady]);
    el("sync-services").replaceChildren(...services.map((service) => servicePanel(service, redirectAddress, actions)));
}

function servicePanel(service, redirectAddress, actions) {
    const panel = el("service-template").content.firstElementChild.cloneNode(true);
    const part = (name) => panel.querySelector(`.service-${name}`);
    panel.dataset.service = service.id;
    part("name").textContent = service.name;
    part("state").textContent = serviceState(service);
    part("problem").textContent = service.problem ?? "";
    part("problem").hidden = !service.problem;
    part("last").textContent = service.lastSync ? `Last synced ${syncTime.format(service.lastSync)}` : "";
    part("last").hidden = !service.lastSync;

    part("sync").hidden = !service.connected;
    part("disconnect").hidden = !service.connected;
    part("connect").hidden = !service.app || service.connected;
    part("connect").textContent = `Connect to ${service.name}`;
    part("setup").hidden = !service.app || service.connected;

    part("connect").addEventListener("click", () => actions.connect(service));
    part("disconnect").addEventListener("click", () => actions.disconnect(service));
    part("sync").addEventListener("click", () => {
        for (const button of panel.querySelectorAll("button")) button.disabled = true; // drawn again at the end
        actions.sync(service, (progress) => showSyncProgress(service, progress));
    });

    const showSetup = (onCancel) => part("setup-form").replaceChildren(
        setupForm(service, redirectAddress, (setup) => actions.saveSetup(service, setup), onCancel));
    part("setup").addEventListener("click", () => showSetup(() => part("setup-form").replaceChildren()));
    if (!service.app) {
        showSetup(null);
    } else if (!service.connected) {
        part("finish-login").append(finishLoginForm(service, (address) => actions.finishLogin(service, address)));
    }
    return panel;
}
