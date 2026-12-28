// Fills the app with sample books and opens one screen (SCENE), for the store pictures.
localStorage.clear();
const books = [["golestan", "گلستان", "سعدی", 420], ["hafez", "دیوان حافظ", "حافظ", 640], ["shahnameh", "شاهنامه", "فردوسی", 180],
  ["masnavi", "مثنوی معنوی", "مولوی", 60], ["rubaiyat", "رباعیات", "خیام", 1000]];
store.set("lang", "fa"); store.set("theme", SCENE === "dark" ? "dark" : "light"); store.set("goal", 20);
store.set("minutes", Object.fromEntries([14, 25, 32, 21, 28, 40, 22, 0, 24, 31, 26].map((m, d) => [daysAgo(d), m * 60])));
for (const [id, title, author] of books) await putFile(id, new Blob([TEXT], {type: "text/plain"}));
store.set("library", books.map(([id, title, author, scroll], i) => ({id, title, author, type: "txt", pos: 0, total: 1, scroll, opened: Date.now() - i * 3600000, cv: 0})));
freshBadges();  // already earned, so no "New badges" sheet covers Home
applyLook();
if (SCENE === "home" || SCENE === "dark") show("home", false);
else if (SCENE === "library") show("library", false);
else if (SCENE === "stats") show("stats", false);
else if (SCENE === "settings") { show("settings", false); await new Promise(r => setTimeout(r, 500)); scrollTo(0, 1e6); }
else {
  store.set("library", library().map(b => ({...b, scroll: 0})));
  openBook(library()[0]);
  const began = performance.now();
  while (!document.body.innerText.includes("منت خدای") && performance.now() - began < 60000) await new Promise(r => setTimeout(r, 100));
  const shown = document.body.innerText.includes("منت خدای");
  webkit.messageHandlers.app.postMessage({test: (shown ? "text shown after " : "FAIL no text after ") + Math.round(performance.now() - began) + " ms"});
  if (SCENE === "ai") document.querySelector('[aria-label="' + tr("AI helper") + '"]').click();
}
