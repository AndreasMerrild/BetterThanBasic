"use strict";

// The welcome card of the home page: only text, so it is put in the page once and never fetched again.

loadPart("welcome", "Welcome/welcome.html")
    .catch((error) => showToast(`Could not load the welcome text: ${error.message}`));
