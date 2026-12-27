// Runs inside the app in the iPhone simulator (run.py puts the test books in BOOKS). Each check must be true.
const out = {}, check = async (name, f) => { try { out[name] = await f(); } catch (e) { out[name] = "FAIL " + (e && e.message || e); } };
const fromB64 = s => Uint8Array.from(atob(s), c => c.charCodeAt(0));
const wait = async (f, what) => { for (let i = 0; i < 60; i++) { const v = f(); if (v) return v; await new Promise(r => setTimeout(r, 250)); } throw new Error("timed out: " + what); };
const words = s => s.replace(/[\s\u200c]+/g, "");
await check("inside the app", () => inApp);
await check("epub opens", async () => {
  const id = await addBookFile(new File([fromB64(BOOKS.epub)], "test.epub", {type: "application/epub+zip"}));
  openBook(library().find(b => b.id === id));
  await wait(() => document.body.innerText.includes("A sentence from the test book"), "chapter text");
  return true;
});
await check("persian pdf opens and its text is right", async () => {
  const file = new File([fromB64(BOOKS.pdf)], "golestan.pdf", {type: "application/pdf"});
  const id = await addBookFile(file);
  openBook(library().find(b => b.id === id));
  await wait(() => { const c = document.querySelector("canvas"); return c && c.width > 100; }, "page picture");
  const lib = await loadPdfjs(), doc = await lib.getDocument({data: new Uint8Array(await file.arrayBuffer()), isEvalSupported: false}).promise;
  const text = cleanText(pdfText((await (await doc.getPage(1)).getTextContent()).items));
  return words(text).includes(words("هر نفسی که فرو می‌رود ممد حیات است")) || "FAIL " + text.slice(0, 200);
});
await check("a free book downloads", async () => (await net("https://www.gutenberg.org/ebooks/11.epub3.images", true)).size > 50000);
// the catalogue site is often slow or down: reported, not counted as a failure
await check("(site) free book catalogue", async () => (await net("https://gutendex.com/books/?search=alice")).count > 0);
await check("poems", async () => (await net("https://api.ganjoor.net/api/ganjoor/poets")).length > 10);
await check("web article", async () => (await fetchPage("https://example.com/")).text.includes("Example Domain"));
await check("home network and other sites refused", async () => (await fetch("page?u=" + encodeURIComponent("https://192.168.1.1/"))).status === 403
  && (await fetch("page?u=" + encodeURIComponent("https://router.local/"))).status === 403
  && (await fetch("net?u=" + encodeURIComponent("https://example.com/"))).status === 403);
await check("only the app's own files", async () => (await fetch("aireader://app/%2e%2e/Info.plist")).status === 404 && (await fetch("missing.js")).status === 404);
await check("no donation link", async () => { show("settings"); await new Promise(r => setTimeout(r, 500)); return !document.documentElement.outerHTML.split("</script>").pop().includes("nowpayments"); });
await check("read aloud exists", () => !!window.speechSynthesis);
await check("share exists", () => typeof navigator.share === "function");
backup();
await new Promise(r => setTimeout(r, 2500));
askAI("سلام، این یک آزمایش است.", "claude");
webkit.messageHandlers.app.postMessage({test: JSON.stringify(out)});
