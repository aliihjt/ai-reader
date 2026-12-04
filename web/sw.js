// AI Reader offline: the app itself is kept, so it opens without internet (books live in the browser already).
// The PDF viewer (pdfjs/) is kept too, the first time a PDF is opened.
const CACHE = "ai-reader-v6";
const FILES = ["./", "index.html", "manifest.webmanifest", "icon.png", "icon-512.png",
  "fonts/Vazirmatn-Regular.ttf", "fonts/Vazirmatn-Bold.ttf"];
self.addEventListener("install", e => e.waitUntil(caches.open(CACHE).then(c => c.addAll(FILES)).then(() => self.skipWaiting())));
self.addEventListener("activate", e => e.waitUntil(caches.keys()
  .then(keys => Promise.all(keys.filter(k => k !== CACHE).map(k => caches.delete(k)))).then(() => self.clients.claim())));
// network first (always the newest version), the saved copy when offline; only this site's own files
self.addEventListener("fetch", e => {
  const u = new URL(e.request.url);
  if (e.request.method !== "GET" || u.origin !== location.origin || u.pathname.endsWith("/net")) return;
  e.respondWith(fetch(e.request).then(r => {
    if (r.ok) { const copy = r.clone(); caches.open(CACHE).then(c => c.put(e.request, copy)); }
    return r;
  }).catch(() => caches.match(e.request).then(r => r || caches.match("index.html"))));
});
