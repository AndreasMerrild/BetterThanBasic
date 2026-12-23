"use strict";

// Finishing a login by hand. A service sends the browser back to the redirect address; when that one has to start
// with https, the browser cannot open it, as this program has none. The address still holds what the server needs.

/** Puts finish-login.html (the template) in the page, once. */
const finishLoginReady = loadPart("finish-login-part", "FinishLogin/finish-login.html");

/** The part for {@code service}, open when it will be needed; {@code onFinish(address)} gets what was pasted. */
function finishLoginForm(service, onFinish) {
    const part = el("finish-login-template").content.firstElementChild.cloneNode(true);
    part.open = service.app.redirectAddress.startsWith("https:");
    const form = part.querySelector("form");
    form.addEventListener("submit", (event) => {
        event.preventDefault();
        onFinish(form.elements.address.value);
    });
    return part;
}
