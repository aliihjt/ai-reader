package io.github.aliihjt.aireader;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Home, the first screen (like Apple Books): the books you're reading as covers,
 * today's reading goal, and more to explore. The library itself (every book) is
 * {@link LibraryActivity}. The files stay where they are; AI Reader only
 * remembers them.
 */
public class BooksActivity extends Page {
    private static final String LIBRARY = "books";
    private static final int PICK = 51, WELCOME = 52;
    protected LinearLayout page;

    static final class Book {
        final String uri, title, type, author;
        final int position, total, scroll;
        final long opened, done;  // done: when it was finished (0 = not yet)

        Book(JSONObject o) {
            uri = o.optString("uri");
            title = o.optString("title");
            type = o.optString("type");
            author = o.optString("author");
            position = o.optInt("pos", 0);
            total = o.optInt("total", 0);
            scroll = o.optInt("scroll", 0);
            opened = o.optLong("opened", 0);
            done = o.optLong("done", 0);
        }

        /** 0..1 through the whole book. */
        float progress() {
            if (total <= 0) return 0;
            float inside = "pdf".equals(type) ? 1 : scroll / 1000f;
            return Math.min(1f, (position + inside) / total);
        }

        boolean finished() {
            return total > 0 && progress() >= 0.995f;
        }

        String progressText() {
            if (total <= 0) return "New";
            if (finished()) return "Finished";
            return L.t("{0}%", Math.max(1, Math.round(progress() * 100)));
        }
    }

    @Override
    protected String title() {
        return "Home";
    }

    @Override
    protected boolean root() {
        return true;
    }

    @Override
    protected String tab() {
        return "home";
    }

    @Override
    protected boolean plain() {
        return true;
    }

    @Override
    protected View navButtons() {
        return navButton("settings", v -> startActivity(new Intent(this, SettingsActivity.class)));
    }

    @Override
    protected void build() {
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        add(page, 0);
        if ("home".equals(tab()) && WelcomeActivity.wanted(this)) startActivityForResult(new Intent(this, WelcomeActivity.class), WELCOME);
    }

    @Override
    protected void onResume() {
        super.onResume();
        redraw();  // progress changes after reading
        if (page != null && "home".equals(tab())) Achievements.celebrate(this);
    }

    protected void redraw() {
        page.removeAllViews();
        refresh();
    }

    /** Home: Reading Goals, Continue, More to Explore. */
    protected void refresh() {
        Update.checkDaily(this, this::updateCard);
        List<Book> books = library(this);
        HomeCards hc = new HomeCards(this, th, this::redraw);
        if (!books.isEmpty()) goals(hc, books.get(0));
        if (books.isEmpty()) {
            page.addView(empty("book", "Start your library",
                    "Add EPUB, PDF or text books from this tablet, a USB stick or the cloud, or get a free classic."), th.fullWidth(10));
        } else {
            page.addView(heading("Continue", () -> Page.openTab(this, "library")));
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.BOTTOM);
            for (int i = 0; i < Math.min(10, books.size()); i++) row.addView(carouselCell(books.get(i)));
            HorizontalScrollView scroll = new HorizontalScrollView(this);
            scroll.setHorizontalScrollBarEnabled(false);
            scroll.setClipToPadding(false);
            scroll.setPadding(0, th.dp(4), 0, th.dp(8));
            scroll.addView(row);
            page.addView(scroll, th.fullWidth(0));
        }
        if (books.isEmpty()) goals(hc, null);
        page.addView(heading("More to Explore", null));
        page.addView(hc.tiles(), th.fullWidth(0));
    }

    /** Today's goal first: it is what brings people back. Then the next badge, and the reminder when it's off. */
    private void goals(HomeCards hc, Book now) {
        page.addView(heading("Reading Goals", () -> startActivity(new Intent(this, StatsActivity.class))));
        page.addView(hc.todayCard(now), th.fullWidth(0));
        page.addView(hc.nextSteps(), th.fullWidth(12));
    }

    /** Home's note about a newer version: tap for what's new and the Update button. */
    private void updateCard(Update.Release r) {
        if (page == null || page.findViewWithTag("update") != null || isFinishing()) return;
        String first = r.notes.isEmpty() ? "Tap to see what's new" : r.notes.split("\n")[0].replaceFirst("^[-*•]\\s*", "");
        View card = th.group(th.row("download", Theme.BLUE, L.t("Update available: {0}", r.name), first, th.chevron()));
        card.setTag("update");
        th.click(card, v -> {
            Sheet s = Sheet.titled(this, L.t("AI Reader {0}", r.name));
            TextView notes = th.text(r.notes.isEmpty() ? "A newer version is ready." : r.notes, 15, th.text, false);
            s.add(notes, 0);
            TextView status = th.text("", 13, th.secondary, false);
            s.add(th.primaryButton("download", "Update", b -> Update.run(this, (pct, text) -> status.setText(L.tr(text)))), 16);
            s.add(status, 8);
            s.show();
        });
        page.addView(card, 0, th.fullWidth(4));
    }

    private View carouselCell(Book b) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.addView(Covers.of(this, th, b, false), new LinearLayout.LayoutParams(th.dp(132), LinearLayout.LayoutParams.WRAP_CONTENT));
        LinearLayout meta = new LinearLayout(this);
        meta.setGravity(Gravity.CENTER_VERTICAL);
        meta.addView(th.meter(b.progress()), new LinearLayout.LayoutParams(0, th.dp(4), 1f));
        TextView pct = th.text(b.progressText(), 12, th.secondary, false);
        pct.setPaddingRelative(th.dp(8), 0, 0, 0);
        meta.addView(pct);
        cell.addView(meta, th.fullWidth(10));
        TextView name = th.text(b.title, 14, th.text, true);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        cell.addView(name, th.fullWidth(5));
        th.click(cell, v -> open(this, b));
        cell.setOnLongClickListener(v -> {
            bookMenu(b);
            return true;
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(th.dp(132), LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(th.dp(18));
        cell.setLayoutParams(lp);
        return cell;
    }

    /** Empty screen: a big icon in a soft circle, a title, a line of help, Add books / Get free books. */
    protected View empty(String icon, String title, String text) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(th.dp(16), th.dp(24), th.dp(16), th.dp(8));
        android.widget.ImageView badge = th.icon(icon, th.accent, 84);
        badge.setPadding(th.dp(20), th.dp(20), th.dp(20), th.dp(20));
        badge.setBackground(Theme.round(th.mono ? th.fill : Theme.alpha(th.accent, 0x22), th.dp(42)));
        box.addView(badge);
        TextView t = th.text(title, 22, th.text, true);
        t.setPadding(0, th.dp(16), 0, th.dp(6));
        box.addView(t);
        TextView s = th.text(text, 15, th.secondary, false);
        s.setGravity(Gravity.CENTER);
        s.setLineSpacing(0, 1.25f);
        int w = Math.min(th.dp(360), getResources().getDisplayMetrics().widthPixels - th.dp(60));
        box.addView(s, new LinearLayout.LayoutParams(w, -2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, -2);
        lp.topMargin = th.dp(22);
        box.addView(th.primaryButton("plus", "Add books", v -> pick()), lp);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(w, -2);
        lp2.topMargin = th.dp(10);
        box.addView(th.secondaryButton("discover", "Get free books", v -> Page.openTab(this, "discover")), lp2);
        return box;
    }

    /** What you can do with a book (long press, or ••• in the Library). */
    protected void bookMenu(Book b) {
        List<Sheet.Item> items = new ArrayList<>();
        items.add(new Sheet.Item("Open", "book", () -> open(this, b)));
        items.add(new Sheet.Item("Highlights", "highlighter", () -> startActivity(new Intent(this, HighlightsActivity.class)
                .putExtra("uri", b.uri).putExtra("title", b.title))));
        if (b.total > 0 && !b.finished()) {
            items.add(new Sheet.Item("Mark as finished", "target", () -> {
                savePosition(this, b.uri, b.total - 1, b.total, 1000);
                redraw();
            }));
        }
        items.add(new Sheet.Item("Add to shelf…", "shelf", () -> shelfMenu(b)));
        items.add(new Sheet.Item("Remove from Library", "trash", true, () -> remove(b)));
        Sheet.menu(this, b.title, items);
    }

    // ---- shelves: your own collections, like "Want to read" ----

    private static final String SHELVES = "shelves";

    /** [{"name": "Want to read", "books": [uri, …]}, …] in the order they were made. */
    static JSONArray shelves(Context c) {
        try {
            return new JSONArray(prefs(c).getString(SHELVES, "[{\"name\":\"Want to read\",\"books\":[]}]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    private static void saveShelves(Context c, JSONArray all) {
        prefs(c).edit().putString(SHELVES, all.toString()).apply();
    }

    static List<String> shelfNames(Context c) {
        List<String> out = new ArrayList<>();
        JSONArray all = shelves(c);
        for (int i = 0; i < all.length(); i++) out.add(all.optJSONObject(i).optString("name"));
        return out;
    }

    /** The books (uris) on a shelf, or null when there is no such shelf. */
    static List<String> shelf(Context c, String name) {
        JSONArray all = shelves(c);
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (!o.optString("name").equals(name)) continue;
            List<String> out = new ArrayList<>();
            JSONArray b = o.optJSONArray("books");
            for (int j = 0; b != null && j < b.length(); j++) out.add(b.optString(j));
            return out;
        }
        return null;
    }

    /** Puts a book on a shelf, or takes it off; makes the shelf if needed. True when it is on the shelf now. */
    static boolean toggleShelf(Context c, String name, String uri) {
        JSONArray all = shelves(c);
        try {
            for (int i = 0; i < all.length(); i++) {
                JSONObject o = all.getJSONObject(i);
                if (!o.optString("name").equals(name)) continue;
                JSONArray b = o.optJSONArray("books");
                if (b == null) o.put("books", b = new JSONArray());
                for (int j = 0; j < b.length(); j++) {
                    if (b.optString(j).equals(uri)) {
                        b.remove(j);
                        saveShelves(c, all);
                        return false;
                    }
                }
                b.put(uri);
                saveShelves(c, all);
                return true;
            }
            if (uri == null) all.put(new JSONObject().put("name", name).put("books", new JSONArray()));
            else all.put(new JSONObject().put("name", name).put("books", new JSONArray().put(uri)));
        } catch (JSONException ignored) {
        }
        saveShelves(c, all);
        return uri != null;
    }

    /** Renames a shelf (to == null deletes it). */
    static void changeShelf(Context c, String name, String to) {
        JSONArray all = shelves(c), out = new JSONArray();
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (!o.optString("name").equals(name)) out.put(o);
            else if (to != null) {
                try {
                    out.put(o.put("name", to));
                } catch (JSONException ignored) {
                }
            }
        }
        saveShelves(c, out);
    }

    private void shelfMenu(Book b) {
        List<Sheet.Item> items = new ArrayList<>();
        for (String name : shelfNames(this)) {
            List<String> on = shelf(this, name);
            boolean has = on != null && on.contains(b.uri);
            items.add(new Sheet.Item(L.tr(name) + (has ? "  ✓" : ""), "shelf", () -> {
                boolean now = toggleShelf(this, name, b.uri);
                L.toast(this, L.t(now ? "Added to {0}" : "Removed from {0}", L.tr(name)), android.widget.Toast.LENGTH_SHORT).show();
                redraw();
            }));
        }
        items.add(new Sheet.Item("New shelf…", "plus", () -> askName("New shelf", "", name -> {
            toggleShelf(this, name, b.uri);
            L.toast(this, L.t("Added to {0}", name), android.widget.Toast.LENGTH_SHORT).show();
            redraw();
        })));
        Sheet.menu(this, "Add to shelf", items);
    }

    /** A sheet asking for a short name (a new shelf, a new name for one). */
    protected void askName(String title, String now, java.util.function.Consumer<String> done) {
        Sheet s = Sheet.titled(this, title);
        android.widget.EditText q = new android.widget.EditText(this);
        q.setHint(L.tr("Name"));
        q.setText(now);
        q.setSingleLine(true);
        q.setTextColor(th.text);
        q.setHintTextColor(th.secondary);
        q.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        q.setBackground(th.surface(th.mono ? th.card : th.dark ? 0xFF2C2C2E : 0xFFFFFFFF, th.dp(10)));
        q.setPadding(th.dp(12), th.dp(10), th.dp(12), th.dp(10));
        s.add(q, 0);
        s.add(th.primaryButton("Save", v -> {
            String name = q.getText().toString().trim();
            if (name.isEmpty()) return;
            if (!name.equals(now) && shelf(this, name) != null) {
                L.toast(this, "There is already a shelf with that name.", android.widget.Toast.LENGTH_SHORT).show();
                return;
            }
            s.dismiss();
            done.accept(name);
        }), 14);
        s.show();
        q.requestFocus();
    }

    // ---- library ----

    static List<Book> library(Context c) {
        List<Book> out = new ArrayList<>();
        JSONArray all = raw(c);
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o != null) out.add(new Book(o));
        }
        return out;
    }

    private static JSONArray raw(Context c) {
        try {
            return new JSONArray(prefs(c).getString(LIBRARY, "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE);
    }

    /** Where the reader is: page (PDF) or chapter (EPUB), scroll 0..1000 inside it. */
    static void savePosition(Context c, String uri, int pos, int total, int scroll) {
        JSONArray all = raw(c);
        try {
            for (int i = 0; i < all.length(); i++) {
                JSONObject o = all.getJSONObject(i);
                if (!o.optString("uri").equals(uri)) continue;
                o.put("pos", pos).put("total", total).put("scroll", scroll).put("opened", System.currentTimeMillis());
                if (!o.has("done") && new Book(o).finished()) o.put("done", System.currentTimeMillis());  // for Stats
                // most recently read first
                all.remove(i);
                JSONArray sorted = new JSONArray().put(o);
                for (int j = 0; j < all.length(); j++) sorted.put(all.get(j));
                prefs(c).edit().putString(LIBRARY, sorted.toString()).apply();
                return;
            }
        } catch (JSONException ignored) {
        }
    }

    static int savedScroll(Context c, String uri) {
        JSONArray all = raw(c);
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o != null && o.optString("uri").equals(uri)) return o.optInt("scroll", 0);
        }
        return 0;
    }

    /** Adds a book (e.g. one downloaded from Discover) unless it is already there. */
    static void addBook(Context c, String uri, String title, String type, String author) {
        JSONArray all = raw(c);
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o != null && uri.equals(o.optString("uri"))) return;
        }
        try {
            all.put(new JSONObject().put("uri", uri).put("title", title).put("type", type).put("author", author == null ? "" : author));
        } catch (JSONException ignored) {
        }
        prefs(c).edit().putString(LIBRARY, all.toString()).apply();
    }

    /** The Library's book with this address, or null. */
    static Book find(Context c, String uri) {
        JSONArray all = raw(c);
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o != null && uri.equals(o.optString("uri"))) return new Book(o);
        }
        return null;
    }

    /** The book to go on with: the last one opened that isn't finished, or null. */
    static Book reading(Context c) {
        for (Book b : library(c)) if (b.opened > 0 && !b.finished()) return b;
        return null;
    }

    /** Home with the reader on top of it, for a notification or the widget: Back goes Home. */
    static android.app.TaskStackBuilder stack(Context c, Book b) {
        android.app.TaskStackBuilder s = android.app.TaskStackBuilder.create(c).addNextIntent(new Intent(c, BooksActivity.class));
        if (b != null) {
            s.addNextIntent(new Intent(c, ReaderActivity.class).putExtra("uri", b.uri).putExtra("title", b.title)
                    .putExtra("type", b.type).putExtra("pos", b.position));
        }
        return s;
    }

    static void open(Context c, Book b) {
        c.startActivity(new Intent(c, ReaderActivity.class)
                .putExtra("uri", b.uri).putExtra("title", b.title).putExtra("type", b.type)
                .putExtra("pos", b.position));
    }

    protected void pick() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/pdf", "application/epub+zip", "text/plain"})
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(i, PICK);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == WELCOME && data != null) {
            String then = data.getStringExtra(WelcomeActivity.THEN);
            if ("pick".equals(then)) pick();
            if ("discover".equals(then)) Page.openTab(this, "discover");
        }
        if (request != PICK || result != RESULT_OK || data == null) return;
        List<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) uris.add(data.getClipData().getItemAt(i).getUri());
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        JSONArray all = raw(this);
        for (Uri u : uris) {
            try {
                getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (SecurityException ignored) {
            }
            String name = displayName(u);
            String lower = name.toLowerCase(Locale.ROOT);
            String mime = String.valueOf(getContentResolver().getType(u));
            String type = lower.endsWith(".pdf") || mime.contains("pdf") ? "pdf"
                    : lower.endsWith(".epub") || mime.contains("epub") ? "epub" : "txt";
            String title = name.replaceAll("\\.(pdf|epub|txt)$", "").replace('_', ' ');
            boolean known = false;
            for (int i = 0; i < all.length(); i++) known |= u.toString().equals(all.optJSONObject(i).optString("uri"));
            if (known) continue;
            try {
                // newest first, so it is at the front of Continue
                JSONArray withNew = new JSONArray().put(new JSONObject().put("uri", u.toString()).put("title", title)
                        .put("type", type).put("opened", System.currentTimeMillis()));
                for (int i = 0; i < all.length(); i++) withNew.put(all.get(i));
                all = withNew;
            } catch (JSONException ignored) {
            }
        }
        prefs(this).edit().putString(LIBRARY, all.toString()).apply();
        redraw();
    }

    private String displayName(Uri u) {
        try (Cursor c = getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (RuntimeException ignored) {
        }
        String s = u.getLastPathSegment();
        return s == null ? "Book" : s;
    }

    protected void remove(Book b) {
        JSONArray all = raw(this), kept = new JSONArray();
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o != null && !o.optString("uri").equals(b.uri)) kept.put(o);
        }
        prefs(this).edit().putString(LIBRARY, kept.toString()).apply();
        Covers.forget(this, b.uri);
        Uri u = Uri.parse(b.uri);
        if ("file".equals(u.getScheme()) && u.getPath() != null && u.getPath().startsWith(getFilesDir().getPath())) {
            new java.io.File(u.getPath()).delete();  // a book downloaded in Discover
        } else {
            try {
                getContentResolver().releasePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (SecurityException ignored) {
            }
        }
        redraw();
    }
}
