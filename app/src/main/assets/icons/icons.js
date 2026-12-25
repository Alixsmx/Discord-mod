"use strict";
// Wybiera najlepszą ikonę strony (ok. 96–192 px) i przekazuje jej adres aplikacji.
{
  const score = (link) => {
    const size = parseInt(link.getAttribute("sizes"), 10) || (link.rel.includes("apple") ? 180 : 32);
    return size > 256 ? 40 : size;
  };
  const best = [...document.querySelectorAll('link[rel~="icon" i], link[rel^="apple-touch-icon" i]')]
    .filter((l) => /^https?:/.test(l.href) && !/svg/i.test(l.type + l.href))
    .sort((a, b) => score(b) - score(a))[0];
  const favicon = location.origin + "/favicon.ico";
  browser.runtime.sendNativeMessage("fhweb", { icon: best ? best.href : favicon, favicon }).catch(() => {});
}
