package io.github.aliihjt.aireader;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Get Books: free classics from Project Gutenberg (downloaded into Books),
 * Persian poetry from Ganjoor (with Fal-e Hafez), Iranian book stores, and your
 * own book servers (OPDS, see {@link CatalogActivity}).
 */
public class GetBooksActivity extends Page {
    private static final String GUTENDEX = "https://gutendex.com/books/";
    static final String GANJOOR = "https://api.ganjoor.net/api/ganjoor/";
    private final Handler main = new Handler(Looper.getMainLooper());
    private LinearLayout pane;
    private String tab = "en";

    /** Famous poets on Ganjoor: name, root category. */
    private static final String[][] POETS = {
            {"حافظ", "9"}, {"سعدی", "118"}, {"مولوی", "97"}, {"فردوسی", "32"}, {"خیام", "30"},
            {"عطار", "151"}, {"نظامی", "110"}, {"پروین اعتصامی", "146"}, {"سنایی", "188"}, {"جامی", "285"}};

    /** Iranian stores and free Persian libraries: name, address, what it is. */
    private static final String[][] STORES = {
            {"طاقچه · Taaghche", "https://taaghche.com", "E-books and audiobooks, many free; has its own app"},
            {"فیدیبو · Fidibo", "https://fidibo.com", "E-books, audiobooks and podcasts"},
            {"کتابراه · Ketabrah", "https://www.ketabrah.ir", "E-books and audiobooks, many free"},
            {"نوار · Navaar", "https://www.navaar.ir", "Persian audiobooks"},
            {"کتابناک · Ketabnak", "https://ketabnak.com", "Free Persian e-books (PDF / EPUB)"},
            {"ویکی‌نبشته · Wikisource", "https://fa.wikisource.org", "Free Persian classic texts"},
            {"گنجور · Ganjoor", "https://ganjoor.net", "Every Persian poet, online"}};

    @Override
    protected String title() {
        return "Discover";
    }

    @Override
    protected boolean root() {
        return !getIntent().hasExtra("dl_url");
    }

    @Override
    protected String tab() {
        return "discover";
    }

    @Override
    protected boolean plain() {
        return true;
    }

    @Override
    protected void build() {
        tab = getSharedPreferences(Prefs.NAME, MODE_PRIVATE).getString("discover_tab", "en");
        add(th.segmented(new String[][]{{"en", "Classics"}, {"fa", "شعر فارسی"}, {"ir", "Stores"}, {"my", "Servers"}},
                tab, t -> {
                    tab = t;
                    getSharedPreferences(Prefs.NAME, MODE_PRIVATE).edit().putString("discover_tab", t).apply();
                    show();
                }), 0);
        pane = new LinearLayout(this);
        pane.setOrientation(LinearLayout.VERTICAL);
        add(pane, 16);
        show();
        // a download asked for by another screen
        String url = getIntent().getStringExtra("dl_url");
        if (url != null && url.startsWith("https://www.gutenberg.org/")) {
            download(getIntent().getIntExtra("dl_id", 0), getIntent().getStringExtra("dl_title"), url, "");
        }
    }

    private void show() {
        pane.removeAllViews();
        if (tab.equals("en")) classics();
        else if (tab.equals("fa")) poetry();
        else if (tab.equals("my")) servers();
        else stores();
    }

    // ---- your own book servers ----

    private void servers() {
        pane.addView(th.caption("Your own books, straight from a server at home or online: Calibre, Calibre-Web, Kavita, Komga "
                + "and others with an OPDS catalog."));
        java.util.List<Catalogs.Item> all = Catalogs.all(this);
        View[] rows = new View[all.size()];
        int[] colors = {Theme.INDIGO, Theme.TEAL, Theme.ORANGE, Theme.GREEN, Theme.PURPLE, Theme.PINK};
        for (int i = 0; i < rows.length; i++) {
            Catalogs.Item s = all.get(i);
            android.widget.ImageView more = th.icon("more", th.accent, 24);
            more.setPadding(th.dp(10), th.dp(10), th.dp(10), th.dp(10));
            more.setLayoutParams(new LinearLayout.LayoutParams(th.dp(44), th.dp(44)));
            more.setContentDescription(L.tr("Edit server"));
            th.click(more, v -> serverMenu(s));
            LinearLayout r = th.row(null, 0, s.label(), s.name.isEmpty() ? null : s.host(), more);
            r.addView(avatar(s.label().substring(0, 1).toUpperCase(java.util.Locale.ROOT), colors[i % colors.length], 9), 0);
            th.click(r, v -> startActivity(new Intent(this, CatalogActivity.class)
                    .putExtra("server", s.id).putExtra("title", s.label())));
            rows[i] = r;
        }
        if (rows.length > 0) pane.addView(th.group(rows), th.fullWidth(14));
        pane.addView(th.secondaryButton("plus", "Add a book server", v -> CatalogActivity.edit(this, null, this::show)),
                th.fullWidth(14));
    }

    private void serverMenu(Catalogs.Item s) {
        Sheet.menu(this, s.label(),
                new Sheet.Item("Edit server", "pencil", () -> CatalogActivity.edit(this, s, this::show)),
                new Sheet.Item("Remove server", "trash", true, () -> {
                    try {
                        Catalogs.remove(this, s.id);
                    } catch (IOException | java.security.GeneralSecurityException e) {
                        L.toast(this, CatalogActivity.why(e), Toast.LENGTH_LONG).show();
                    }
                    show();
                }));
    }

    // ---- Project Gutenberg ----

    private void classics() {
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(th.dp(10), 0, th.dp(10), 0);
        top.setBackground(th.surface(th.mono ? th.card : Theme.alpha(Theme.GRAY, 0x1F), th.dp(10)));
        top.addView(th.icon("search", th.secondary, 18));
        EditText search = new EditText(this);
        search.setHint(L.tr("Title or author"));
        search.setSingleLine(true);
        search.setBackground(null);
        search.setTextSize(16 * Ui.scale);
        search.setTextColor(th.text);
        search.setHintTextColor(th.secondary);
        search.setPaddingRelative(th.dp(8), th.dp(10), 0, th.dp(10));
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        LinearLayout results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        Runnable go = () -> gutenberg(GUTENDEX + "?search=" + Uri.encode(search.getText().toString().trim()), results);
        search.setOnEditorActionListener((v, id, ev) -> {
            if (id == EditorInfo.IME_ACTION_SEARCH || ev != null && ev.getKeyCode() == KeyEvent.KEYCODE_ENTER) {
                go.run();
                return true;
            }
            return false;
        });
        top.addView(search, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        pane.addView(top);
        pane.addView(th.caption("Project Gutenberg: 75,000 books old enough to be free. They download into your Library."),
                th.fullWidth(8));
        pane.addView(results, th.fullWidth(14));
        gutenberg(GUTENDEX, results);  // most downloaded
    }

    private void gutenberg(String url, LinearLayout into) {
        into.removeAllViews();
        into.addView(th.caption("Loading…"));
        new Thread(() -> {
            try {
                JSONObject o = new JSONObject(fetch(url));
                JSONArray list = o.getJSONArray("results");
                String next = o.optString("next", "");
                main.post(() -> {
                    if (isDestroyed()) return;
                    into.removeAllViews();
                    if (list.length() == 0) into.addView(th.caption("Nothing found. Try an author's surname."));
                    java.util.List<View> rows = new java.util.ArrayList<>();
                    for (int i = 0; i < list.length(); i++) {
                        JSONObject b = list.optJSONObject(i);
                        if (b != null) rows.add(bookRow(b));
                    }
                    if (!rows.isEmpty()) into.addView(th.group(rows.toArray(new View[0])), th.fullWidth(0));
                    if (!next.isEmpty() && !next.equals("null")) {
                        TextView more = th.secondaryButton("More", v -> gutenberg(next, into));
                        into.addView(more, th.fullWidth(14));
                    }
                });
            } catch (Exception e) {
                main.post(() -> {
                    into.removeAllViews();
                    into.addView(th.caption(L.t("Couldn't reach Project Gutenberg ({0}). Check the internet, or try the Stores tab.",
                            e.getMessage())));
                });
            }
        }, "gutenberg").start();
    }

    private View bookRow(JSONObject b) {
        String title = b.optString("title");
        JSONArray authors = b.optJSONArray("authors");
        StringBuilder who = new StringBuilder();
        for (int i = 0; authors != null && i < authors.length(); i++) {
            String n = authors.optJSONObject(i).optString("name");
            // "Austen, Jane" -> "Jane Austen"
            if (n.contains(", ")) n = n.substring(n.indexOf(", ") + 2) + " " + n.substring(0, n.indexOf(", "));
            if (who.length() > 0) who.append(", ");
            who.append(n);
        }
        JSONArray langs = b.optJSONArray("languages");
        String lang = langs != null && langs.length() > 0 ? langs.optString(0).toUpperCase(java.util.Locale.ROOT) : "";
        String epub = b.optJSONObject("formats") == null ? "" : b.optJSONObject("formats").optString("application/epub+zip");
        String pic = b.optJSONObject("formats") == null ? "" : b.optJSONObject("formats").optString("image/jpeg");
        String author = who.toString();
        TextView get = th.text(epub.isEmpty() ? "" : "Get", 15, th.accent, true);
        if (!epub.isEmpty()) {
            get.setPadding(th.dp(16), th.dp(6), th.dp(16), th.dp(6));
            get.setBackground(Theme.round(th.mono ? th.fill : Theme.alpha(Theme.GRAY, 0x24), th.dp(16)));
        }
        LinearLayout r = th.row(null, 0, title, (author.isEmpty() ? L.tr("Unknown author") : author) + (lang.isEmpty() ? "" : "  ·  " + lang), get);
        r.addView(thumb(b.optInt("id"), title, author, pic, 46), 0);
        r.setPaddingRelative(r.getPaddingStart(), th.dp(10), r.getPaddingEnd(), th.dp(10));
        th.click(r, v -> {
            if (epub.isEmpty()) {
                L.toast(this, "No EPUB of this one.", Toast.LENGTH_SHORT).show();
                return;
            }
            JSONArray sum = b.optJSONArray("summaries");
            String about = sum != null && sum.length() > 0 ? sum.optString(0) : "";
            details(b.optInt("id"), title, author, pic, epub, about);
        });
        return r;
    }

    /** A small cover: Gutenberg's own picture, else a designed one. */
    private View thumb(int id, String title, String author, String pic, int widthDp) {
        android.widget.FrameLayout box = new android.widget.FrameLayout(this);
        View made;
        try {
            made = Covers.of(this, th, new BooksActivity.Book(new JSONObject().put("uri", "gutenberg:" + id)
                    .put("title", title).put("author", author).put("type", "txt")), widthDp >= 90);
        } catch (org.json.JSONException e) {
            made = new View(this);
        }
        box.addView(made, new android.widget.FrameLayout.LayoutParams(-1, -2));
        if (pic.startsWith("https://www.gutenberg.org/")) {
            android.widget.ImageView img = new android.widget.ImageView(this);
            img.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            img.setClipToOutline(true);
            img.setBackground(Theme.round(0, th.dp(3)));
            box.addView(img, new android.widget.FrameLayout.LayoutParams(-1, -1));
            img.setElevation(th.dp(3));
            PICS.execute(() -> {
                try {
                    HttpURLConnection c = open(pic);
                    android.graphics.Bitmap bmp;
                    try (InputStream in = c.getInputStream()) {
                        bmp = android.graphics.BitmapFactory.decodeStream(in);
                    } finally {
                        c.disconnect();
                    }
                    if (bmp != null) main.post(() -> img.setImageBitmap(bmp));
                } catch (IOException | RuntimeException ignored) {  // no picture: the designed cover stays
                }
            });
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(th.dp(widthDp), -2);
        lp.setMarginEnd(th.dp(14));
        box.setLayoutParams(lp);
        return box;
    }

    private static final java.util.concurrent.ExecutorService PICS = java.util.concurrent.Executors.newFixedThreadPool(3);

    /** A free book's page: cover, title, author, Get, and what it is about. */
    private void details(int id, String title, String author, String pic, String epub, String about) {
        Sheet s = Sheet.titled(this, "Free Book");
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.BOTTOM);
        head.addView(thumb(id, title, author, pic, 110));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = th.text(title, 20, th.text, true);
        t.setMaxLines(4);
        texts.addView(t);
        texts.addView(th.text(author, 15, th.secondary, false), th.fullWidth(4));
        texts.addView(th.text("Free · Project Gutenberg", 13, th.secondary, false), th.fullWidth(4));
        head.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
        s.add(head, 4);
        s.add(th.primaryButton("download", "Get and read", v -> {
            s.dismiss();
            download(id, title, epub, author);
        }), 18);
        if (!about.isEmpty()) {
            TextView a = th.text(about.length() > 700 ? about.substring(0, 700) + "…" : about, 15, th.secondary, false);
            a.setLineSpacing(0, 1.3f);
            s.add(a, 16);
        }
        s.show();
    }

    private void download(int id, String title, String url, String author) {
        AlertDialog wait = new AlertDialog.Builder(this).setTitle(L.tr("Downloading")).setMessage(title + "…")
                .setCancelable(false).show();
        new Thread(() -> {
            File dir = new File(getFilesDir(), "books");
            dir.mkdirs();
            File out = new File(dir, "gutenberg-" + id + ".epub");
            try {
                HttpURLConnection c = open(url);
                long size = c.getContentLengthLong();
                try (InputStream in = c.getInputStream(); OutputStream o = new FileOutputStream(out)) {
                    byte[] buf = new byte[64 * 1024];
                    long got = 0;
                    int n, shown = -1;
                    while ((n = in.read(buf)) > 0) {
                        o.write(buf, 0, n);
                        got += n;
                        int pct = size > 0 ? (int) (got * 100 / size) : -1;
                        if (pct != shown && pct >= 0) {
                            shown = pct;
                            main.post(() -> wait.setMessage(title + "…  " + L.t("{0}%", pct)));
                        }
                    }
                } finally {
                    c.disconnect();
                }
                String uri = Uri.fromFile(out).toString();
                BooksActivity.addBook(this, uri, title, "epub", author);
                main.post(() -> {
                    wait.dismiss();
                    if (isDestroyed()) return;
                    startActivity(new Intent(this, ReaderActivity.class)
                            .putExtra("uri", uri).putExtra("title", title).putExtra("type", "epub"));
                });
            } catch (IOException e) {
                out.delete();
                main.post(() -> {
                    wait.dismiss();
                    L.toast(this, L.t("Download failed: {0}", e.getMessage()), Toast.LENGTH_LONG).show();
                });
            }
        }, "gutenberg-download").start();
    }

    // ---- Persian poetry ----

    private void poetry() {
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.END);
        hero.setPadding(th.dp(20), th.dp(22), th.dp(20), th.dp(20));
        if (th.mono) {
            hero.setBackground(th.surface(th.card, th.dp(18)));
        } else {
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TL_BR, new int[]{0xFFB04BD8, 0xFF5A4FD6});
            g.setCornerRadius(th.dp(18));
            hero.setBackground(g);
        }
        int fg = th.mono ? th.text : 0xFFFFFFFF;
        hero.addView(th.icon("dice", fg, 30));
        TextView name = th.text("فال حافظ", 26, fg, true);
        name.setPadding(0, th.dp(10), 0, th.dp(4));
        hero.addView(name);
        hero.addView(th.text("نیت کنید و بزنید · Make a wish, then tap", 15, th.mono ? th.secondary : 0xD9FFFFFF, false));
        th.click(hero, v -> startActivity(new Intent(this, PoemActivity.class).putExtra("mode", "faal")));
        pane.addView(hero, th.fullWidth(0));
        pane.addView(th.sectionHeader("شاعران · Poets"), th.fullWidth(14));
        View[] rows = new View[POETS.length];
        int[] colors = {Theme.PURPLE, Theme.PINK, Theme.INDIGO, Theme.ORANGE, Theme.TEAL, Theme.GREEN};
        for (int i = 0; i < POETS.length; i++) {
            String[] p = POETS[i];
            View chev = th.chevron();
            chev.setScaleX(-1);
            LinearLayout r = th.row(null, 0, p[0], null, chev);
            r.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            r.addView(avatar(p[0].substring(0, 1), colors[i % colors.length], 18), 0);
            th.click(r, v -> startActivity(new Intent(this, PoemActivity.class)
                    .putExtra("mode", "cat").putExtra("id", p[1]).putExtra("title", p[0])));
            rows[i] = r;
        }
        pane.addView(th.group(rows));
    }

    // ---- Iranian stores ----

    private void stores() {
        pane.addView(th.caption("Buy or borrow Persian books. Their own apps work best; these open in the browser."));
        View[] rows = new View[STORES.length];
        for (int i = 0; i < STORES.length; i++) {
            String[] s = STORES[i];
            LinearLayout r = th.row(null, 0, s[0], s[2], th.chevron());
            int[] colors = {Theme.INDIGO, Theme.ORANGE, Theme.TEAL, Theme.GREEN, Theme.PURPLE, Theme.PINK};
            r.addView(avatar(s[0].substring(0, 1), colors[i % colors.length], 9), 0);
            th.click(r, v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(s[1]))));
            rows[i] = r;
        }
        pane.addView(th.group(rows), th.fullWidth(10));
        pane.addView(th.caption("Downloaded a PDF or EPUB? Add it in Library › +."), th.fullWidth(10));
    }

    /** A coloured circle (or rounded square) with a letter. */
    private View avatar(String letter, int color, int radiusDp) {
        TextView t = th.text(letter, 16, th.mono ? th.text : 0xFFFFFFFF, true);
        t.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable g = th.surface(th.mono ? th.card : color, th.dp(radiusDp));
        t.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(th.dp(36), th.dp(36));
        lp.setMarginEnd(th.dp(14));
        t.setLayoutParams(lp);
        return t;
    }

    // ---- network ----

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15_000);
        c.setReadTimeout(30_000);
        c.setRequestProperty("User-Agent", "AIReader");
        return c;
    }

    /** A small text answer (JSON). Call off the main thread. */
    static String fetch(String url) throws IOException {
        HttpURLConnection c = open(url);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            byte[] buf = new byte[16 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) all.write(buf, 0, n);
            return new String(all.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            c.disconnect();
        }
    }
}
