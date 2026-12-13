"use strict";

/** A message box in the bottom-right corner; click it to close. */
function showToast(text, { sticky = false } = {}) {
    let toast = el("toast");
    if (!toast) {
        toast = document.createElement("div");
        toast.id = "toast";
        toast.className = "toast";
        toast.setAttribute("role", "status");
        toast.title = "Click to close";
        toast.addEventListener("click", () => { toast.hidden = true; });
        document.body.append(toast);
    }
    clearTimeout(toast.timer);
    toast.textContent = text;
    toast.hidden = false;
    if (!sticky) toast.timer = setTimeout(() => { toast.hidden = true; }, 8000);
    return toast;
}
