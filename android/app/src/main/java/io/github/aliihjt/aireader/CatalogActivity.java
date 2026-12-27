package io.github.aliihjt.aireader;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * One folder of a book server (OPDS): its sub-folders and books. Tap a book to download it into the Library.
 * Extras: server = its id in {@link Catalogs}; url and title for a folder inside it.
 */
public class CatalogActivity extends Page {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService pics = Executors.newFixedThreadPool(3);
    private Catalogs.Item item;
    private Opds.Server server;
    private Opds.Feed feed;
    private LinearLayout top, list;
    private int turn;  // an answer to an older question is ignored

    @Override
    protected String title() {
        String t = getIntent().getStringExtra("title");
        return t == null ? L.tr("Book server") : t;
    }

    @Override
    protected boolean plain() {
        return true;
    }

    @Override
    protected void build() {
        item = Catalogs.get(this, getIntent().getStringExtra("server"));
        top = new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        add(top, 0);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        add(list, 14);
        if (item == null) {
            list.addView(th.caption("This server was removed."));
            return;
        }
        server = item.server();
        String url = getIntent().getStringExtra("url");
        load(() -> server.feed(url == null ? item.url : url), true, false);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        pics.shutdownNow();
    }

    private interface Ask {
        Opds.Feed run() throws IOException;
    }

    /** first = this folder itself (not a search in it); more = add to the list instead of replacing it. */
    private void load(Ask ask, boolean first, boolean more) {
        int mine = ++turn;
        if (!more) list.removeAllViews();
        TextView wait = th.caption("Loading…");
        list.addView(wait, th.fullWidth(10));
        new Thread(() -> {
            try {
                Opds.Feed f = ask.run();
                main.post(() -> {
                    if (isDestroyed() || mine != turn) return;
                    list.removeView(wait);
                    if (first && !more) {
                        feed = f;
                        if (!f.search.isEmpty() || !f.searchInfo.isEmpty()) searchBox();
                    }
                    show(f, first, more);
                });
            } catch (IOException | RuntimeException e) {
                main.post(() -> {
                    if (isDestroyed() || mine != turn) return;
                    list.removeView(wait);
                    list.addView(th.caption(why(e)), th.fullWidth(10));
                    list.addView(th.secondaryButton("Try again", v -> {
                        if (more) list.removeViews(list.getChildCount() - 2, 2);
                        load(ask, first, more);
                    }), th.fullWidth(14));
                });
            }
        }, "catalog").start();
    }

    private void searchBox() {
        top.removeAllViews();
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(th.dp(10), 0, th.dp(10), 0);
        box.setBackground(th.surface(th.mono ? th.card : Theme.alpha(Theme.GRAY, 0x1F), th.dp(10)));
        box.addView(th.icon("search", th.secondary, 18));
        EditText q = new EditText(this);
        q.setHint(L.tr("Search this server"));
        q.setSingleLine(true);
        q.setBackground(null);
        q.setTextSize(16 * Ui.scale);
        q.setTextColor(th.text);
        q.setHintTextColor(th.secondary);
        q.setPaddingRelative(th.dp(8), th.dp(10), 0, th.dp(10));
        q.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        q.setOnEditorActionListener((v, id, ev) -> {
            if (id != EditorInfo.IME_ACTION_SEARCH && (ev == null || ev.getKeyCode() != KeyEvent.KEYCODE_ENTER)) return false;
            if (ev != null && ev.getAction() != KeyEvent.ACTION_DOWN) return true;
            String words = q.getText().toString().trim();
            android.view.inputmethod.InputMethodManager im = getSystemService(android.view.inputmethod.InputMethodManager.class);
            if (im != null) im.hideSoftInputFromWindow(q.getWindowToken(), 0);
            if (words.isEmpty()) {
                turn++;
                list.removeAllViews();
                show(feed, true, false);
            } else {
                load(() -> server.search(feed, words), false, false);
            }
            return true;
        });
        box.addView(q, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(box, th.fullWidth(0));
    }

    private void show(Opds.Feed f, boolean first, boolean more) {
        if (f.entries.isEmpty() && !more) list.addView(th.caption(first ? "Nothing in here." : "Nothing found."), th.fullWidth(10));
        List<View> rows = new ArrayList<>();
        for (Opds.Entry e : f.entries) rows.add(e.isBook() ? bookRow(e) : folderRow(e));
        if (!rows.isEmpty()) list.addView(th.group(rows.toArray(new View[0])), th.fullWidth(more ? 14 : 0));
        if (!f.next.isEmpty()) {
            TextView[] b = new TextView[1];
            b[0] = th.secondaryButton("More", v -> {
                list.removeView(b[0]);
                load(() -> server.feed(f.next), first, true);
            });
            list.addView(b[0], th.fullWidth(14));
        }
    }

    private View folderRow(Opds.Entry e) {
        String about = e.about.replace('\n', ' ');
        LinearLayout r = th.row(null, 0, e.title, about.length() > 120 ? about.substring(0, 120) + "…" : about, th.chevron());
        View i = th.icon("shelf", th.accent, 24);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(th.dp(28), th.dp(28));
        lp.setMarginEnd(th.dp(14));
        r.addView(i, 0, lp);
        th.click(r, v -> startActivity(new Intent(this, CatalogActivity.class).putExtra("server", item.id)
                .putExtra("url", e.open).putExtra("title", e.title)));
        return r;
    }

    private View bookRow(Opds.Entry e) {
        boolean can = !e.file.isEmpty();
        TextView get = th.text(!can ? "" : saved(e) == null ? "Get" : "Read", 15, th.accent, true);
        if (can) {
            get.setPadding(th.dp(16), th.dp(6), th.dp(16), th.dp(6));
            get.setBackground(Theme.round(th.mono ? th.fill : Theme.alpha(Theme.GRAY, 0x24), th.dp(16)));
        }
        String format = can ? e.type.toUpperCase(java.util.Locale.ROOT) : e.other;
        LinearLayout r = th.row(null, 0, e.title, (e.author.isEmpty() ? L.tr("Unknown author") : e.author) + "  ·  " + format, get);
        r.addView(cover(e, 46, e.thumb.isEmpty() ? e.cover : e.thumb), 0);
        r.setPaddingRelative(r.getPaddingStart(), th.dp(10), r.getPaddingEnd(), th.dp(10));
        th.click(r, v -> details(e));
        return r;
    }

    /** A designed cover, with the server's picture over it once it has arrived. */
    private View cover(Opds.Entry e, int widthDp, String pic) {
        FrameLayout box = new FrameLayout(this);
        View made;
        try {
            made = Covers.of(this, th, new BooksActivity.Book(new JSONObject().put("uri", "catalog:" + e.file)
                    .put("title", e.title).put("author", e.author).put("type", "txt")), widthDp >= 90);
        } catch (JSONException ex) {
            made = new View(this);
        }
        box.addView(made, new FrameLayout.LayoutParams(-1, -2));
        if (!pic.isEmpty() && !pics.isShutdown()) {
            ImageView img = new ImageView(this);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            img.setClipToOutline(true);
            img.setBackground(Theme.round(0, th.dp(3)));
            img.setElevation(th.dp(3));
            box.addView(img, new FrameLayout.LayoutParams(-1, -1));
            int want = th.dp(widthDp);
            pics.execute(() -> {
                try {
                    byte[] b = server.bytes(new String[]{pic}, 12_000_000);
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inJustDecodeBounds = true;
                    BitmapFactory.decodeByteArray(b, 0, b.length, o);
                    o.inSampleSize = 1;
                    while (o.outWidth / (o.inSampleSize * 2) >= want) o.inSampleSize *= 2;
                    o.inJustDecodeBounds = false;
                    Bitmap bmp = BitmapFactory.decodeByteArray(b, 0, b.length, o);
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

    private void details(Opds.Entry e) {
        Sheet s = Sheet.titled(this, item.label());
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.BOTTOM);
        head.addView(cover(e, 110, e.cover.isEmpty() ? e.thumb : e.cover));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = th.text(e.title, 20, th.text, true);
        t.setMaxLines(4);
        texts.addView(t);
        texts.addView(th.text(e.author, 15, th.secondary, false), th.fullWidth(4));
        head.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
        s.add(head, 4);
        if (e.file.isEmpty()) {
            s.add(th.caption(L.t("AI Reader can't open this format ({0}). It reads EPUB, PDF and text.", e.other)), 18);
        } else {
            BooksActivity.Book have = saved(e);
            s.add(th.primaryButton(have == null ? "download" : "book", have == null ? "Get and read" : "Read", v -> {
                s.dismiss();
                if (have == null) download(e);
                else BooksActivity.open(this, have);
            }), 18);
        }
        if (!e.about.isEmpty()) {
            TextView a = th.text(e.about.length() > 1200 ? e.about.substring(0, 1200) + "…" : e.about, 15, th.secondary, false);
            a.setLineSpacing(0, 1.3f);
            s.add(a, 16);
        }
        s.show();
    }

    private File file(Opds.Entry e) throws IOException {
        return new File(new File(getFilesDir(), "books"), Opds.fileName(e.file, e.type));
    }

    /** The book in the Library when it was downloaded before, or null. */
    private BooksActivity.Book saved(Opds.Entry e) {
        try {
            File f = file(e);
            return f.exists() ? BooksActivity.find(this, Uri.fromFile(f).toString()) : null;
        } catch (IOException ex) {
            return null;
        }
    }

    private void download(Opds.Entry e) {
        AtomicBoolean stop = new AtomicBoolean();
        AlertDialog wait = new AlertDialog.Builder(this).setTitle(L.tr("Downloading")).setMessage(e.title + "…")
                .setNegativeButton(L.tr("Cancel"), (d, w) -> stop.set(true)).setCancelable(false).show();
        new Thread(() -> {
            File part = null;
            try {
                File out = file(e);
                if (!out.getParentFile().isDirectory() && !out.getParentFile().mkdirs()) throw new IOException("can't write there");
                part = File.createTempFile("catalog", ".part", getCacheDir());
                fetch(e, part, wait, stop);
                if (stop.get()) return;
                if (!part.renameTo(out)) throw new IOException("can't write there");
                String uri = Uri.fromFile(out).toString();
                BooksActivity.addBook(this, uri, e.title, e.type, e.author);
                main.post(() -> {
                    if (isDestroyed()) return;
                    wait.dismiss();
                    startActivity(new Intent(this, ReaderActivity.class)
                            .putExtra("uri", uri).putExtra("title", e.title).putExtra("type", e.type));
                });
            } catch (IOException | RuntimeException ex) {
                main.post(() -> {
                    if (isDestroyed() || stop.get()) return;
                    wait.dismiss();
                    L.toast(this, L.t("Download failed: {0}", why(ex)), Toast.LENGTH_LONG).show();
                });
            } finally {
                if (part != null) part.delete();
            }
        }, "catalog-download").start();
    }

    private void fetch(Opds.Entry e, File to, AlertDialog wait, AtomicBoolean stop) throws IOException {
        HttpURLConnection c = server.open(e.file);
        try (InputStream in = c.getInputStream(); OutputStream o = new FileOutputStream(to)) {
            long size = c.getContentLengthLong(), got = 0;
            byte[] buf = new byte[64 * 1024];
            int n, shown = -1;
            while (!stop.get() && (n = in.read(buf)) > 0) {
                if (got == 0 && !Opds.looksRight(buf, n, e.type)) throw new IOException(L.tr("the server didn't send a book"));
                o.write(buf, 0, n);
                got += n;
                int pct = size > 0 ? (int) (got * 100 / size) : -1;
                if (pct != shown && pct >= 0) {
                    shown = pct;
                    main.post(() -> wait.setMessage(e.title + "…  " + L.t("{0}%", pct)));
                }
            }
            if (!stop.get() && (got == 0 || size > 0 && got < size)) throw new IOException(L.tr("the download was cut off"));
        } finally {
            c.disconnect();
        }
    }

    @Override
    protected void onRestart() {
        super.onRestart();
        if (feed != null && turn == 1) {  // back from reading a new book: Get becomes Read
            list.removeAllViews();
            show(feed, true, false);
        }
    }

    /** What went wrong, in simple words. */
    static String why(Exception e) {
        if (e instanceof Opds.LoginNeeded) {
            return L.tr(((Opds.LoginNeeded) e).refused ? "The server refused the user name or password."
                    : "This server asks for a user name and password.");
        }
        if (e instanceof Opds.NotSafe) {
            return L.tr("This address isn't encrypted, so the password could be read on the way. Use one that starts with https.");
        }
        if (e instanceof Opds.NotACatalog) {
            return L.tr("No book catalog (OPDS) at this address. Look for the OPDS link in your server's settings.");
        }
        if (e instanceof Opds.FileMissing) return L.tr("The server doesn't have this any more.");
        if (e instanceof java.net.UnknownHostException || e instanceof java.net.ConnectException
                || e instanceof java.net.SocketTimeoutException || e instanceof java.net.NoRouteToHostException) {
            return L.tr("Couldn't reach the server. Is it on, and is this device on the same Wi-Fi?");
        }
        if (e instanceof javax.net.ssl.SSLException) return L.tr("The server's https certificate isn't trusted by Android.");
        return L.t("Something went wrong: {0}", String.valueOf(e.getMessage()));
    }

    // ---- adding and changing a server ----

    /** The form for a new server (item = null) or an existing one. */
    static void edit(Activity a, Catalogs.Item old, Runnable changed) {
        Sheet s = Sheet.titled(a, old == null ? "Add a book server" : "Edit server");
        EditText address = field(s, "Address, such as 192.168.1.20:8083", old == null ? "" : old.url,
                InputType.TYPE_TEXT_VARIATION_URI, true);
        EditText name = field(s, "Name (optional)", old == null ? "" : old.name, InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, false);
        EditText user = field(s, "User name (if it has one)", old == null ? "" : old.user,
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, true);
        EditText password = field(s, "Password", old == null ? "" : old.password, InputType.TYPE_TEXT_VARIATION_PASSWORD, true);
        TextView status = s.th.caption("Works with Calibre, Calibre-Web, Kavita, Komga and other OPDS servers. "
                + "The password is kept encrypted on this device.");
        s.add(status, 12);
        s.add(s.th.primaryButton("Connect", v -> {
            String url = Opds.address(address.getText().toString());
            if (url == null) {
                status.setText(L.tr("That isn't a server address."));
                return;
            }
            v.setEnabled(false);
            status.setText(L.tr("Connecting…"));
            Catalogs.Item it = new Catalogs.Item();
            it.id = old == null ? UUID.randomUUID().toString() : old.id;
            it.name = name.getText().toString().trim();
            it.url = url;
            it.user = user.getText().toString().trim();
            it.password = password.getText().toString();
            new Thread(() -> {
                String problem = null;
                try {
                    it.url = it.server().find();
                    Catalogs.save(a, it);
                } catch (IOException | java.security.GeneralSecurityException | RuntimeException e) {
                    problem = why(e);
                }
                String p = problem;
                a.runOnUiThread(() -> {
                    if (a.isDestroyed()) return;
                    v.setEnabled(true);
                    if (p != null) {
                        status.setText(p);
                        return;
                    }
                    s.dismiss();
                    changed.run();
                });
            }, "catalog-connect").start();
        }), 14);
        s.show();
    }

    private static EditText field(Sheet s, String hint, String value, int kind, boolean ltr) {
        Theme th = s.th;
        EditText q = new EditText(s.body.getContext());
        q.setHint(L.tr(hint));
        q.setText(value);
        q.setSingleLine(true);
        q.setInputType(InputType.TYPE_CLASS_TEXT | kind);
        q.setTextSize(16 * Ui.scale);
        q.setTextDirection(ltr && (!L.fa || !value.isEmpty()) ? View.TEXT_DIRECTION_LTR : View.TEXT_DIRECTION_FIRST_STRONG);
        q.setTextColor(th.text);
        q.setHintTextColor(th.secondary);
        q.setBackground(th.surface(th.mono ? th.card : th.dark ? 0xFF2C2C2E : 0xFFFFFFFF, th.dp(10)));
        q.setPadding(th.dp(12), th.dp(12), th.dp(12), th.dp(12));
        s.add(q, 8);
        return q;
    }
}
