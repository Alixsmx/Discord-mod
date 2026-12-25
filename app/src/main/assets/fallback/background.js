"use strict";
// Prosty bloker na wypadek, gdyby uBlock Origin nie dał się zainstalować.
const blocked = new Set();

fetch(browser.runtime.getURL("filters.txt"))
  .then((r) => r.text())
  .then((text) => {
    for (const line of text.split("\n")) {
      const m = /^\|\|([a-z0-9.-]+)\^/.exec(line.trim());
      if (m) blocked.add(m[1]);
    }
  });

function isBlocked(host) {
  for (let h = host; h.includes("."); h = h.slice(h.indexOf(".") + 1)) {
    if (blocked.has(h)) return true;
  }
  return false;
}

browser.webRequest.onBeforeRequest.addListener(
  (d) => ({ cancel: d.type !== "main_frame" && isBlocked(new URL(d.url).hostname) }),
  { urls: ["http://*/*", "https://*/*"] },
  ["blocking"]
);
