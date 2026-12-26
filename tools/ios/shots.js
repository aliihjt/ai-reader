// Fills the app with sample books and opens one screen (SCENE), for the store pictures.
localStorage.clear();
const books = [["golestan", "گلستان", "سعدی", 420], ["hafez", "دیوان حافظ", "حافظ", 640], ["shahnameh", "شاهنامه", "فردوسی", 180],
  ["masnavi", "مثنوی معنوی", "مولوی", 60], ["rubaiyat", "رباعیات", "خیام", 1000]];
store.set("lang", "fa"); store.set("theme", SCENE === "dark" ? "dark" : "light"); store.set("goal", 20);
store.set("minutes", Object.fromEntries([14, 25, 32, 21, 28, 40, 22, 0, 24, 31, 26].map((m, d) => [daysAgo(d), m * 60])));
for (const [id, title, author] of books) await putFile(id, new Blob([TEXT], {type: "text/plain"}));
store.set("library", books.map(([id, title, author, scroll], i) => ({id, title, author, type: "txt", pos: 0, total: 1, scroll, opened: Date.now() - i * 3600000, cv: 0})));
applyLook();
if (SCENE === "home" || SCENE === "dark") show("home", false);
else if (SCENE === "library") show("library", false);
else if (SCENE === "stats") show("stats", false);
else if (SCENE === "settings") { show("settings", false); await new Promise(r => setTimeout(r, 500)); scrollTo(0, 1e6); }
else {
  store.set("library", library().map(b => ({...b, scroll: 0})));
  openBook(library()[0]);
  await new Promise(r => setTimeout(r, 1500));
  if (SCENE === "ai") document.querySelector('[aria-label="' + tr("AI helper") + '"]').click();
}
