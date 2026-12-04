package io.github.aliihjt.aireader;

import android.content.Intent;
import android.content.SharedPreferences;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Library: every book as a cover, with search, filters (All, Books, PDFs, Text, Finished) and sorting. */
public class LibraryActivity extends BooksActivity {
    private String filter = "all", words = "";
    private LinearLayout shelf;

    @Override
    protected String title() {
        return "Library";
    }

    @Override
    protected String tab() {
        return "library";
    }

    @Override
    protected View navButtons() {
        LinearLayout row = new LinearLayout(this);
        row.addView(navButton("more", v -> sortMenu()));
        row.addView(navButton("plus", v -> Sheet.menu(this, "Add",
                new Sheet.Item("Books from this tablet", "library", this::pick),
                new Sheet.Item("Save a web article", "link", () -> articleSheet(null)))));
        return row;
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Intent in = getIntent();
        if (in != null && Intent.ACTION_SEND.equals(in.getAction())) {  // Share › AI Reader from a browser
            String link = Article.link(in.getStringExtra(Intent.EXTRA_TEXT));
            setIntent(new Intent(this, LibraryActivity.class));
            articleSheet(link == null ? "" : link);
        }
    }

    /** Save a web article: paste (or share) a link; the clean text becomes a book. */
    private void articleSheet(String prefill) {
        if (prefill == null) {
            try {
                android.content.ClipboardManager cm = getSystemService(android.content.ClipboardManager.class);
                if (cm.hasPrimaryClip()) prefill = Article.link(cm.getPrimaryClip().getItemAt(0).coerceToText(this));
            } catch (Exception ignored) {
            }
        }
        Sheet s = Sheet.titled(this, "Save a web article");
        EditText q = new EditText(this);
        q.setHint("https://…");
        q.setText(prefill == null ? "" : prefill);
        q.setSingleLine(true);
        q.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        q.setTextDirection(View.TEXT_DIRECTION_LTR);
        q.setTextColor(th.text);
        q.setHintTextColor(th.secondary);
        q.setBackground(th.surface(th.mono ? th.card : th.dark ? 0xFF2C2C2E : 0xFFFFFFFF, th.dp(10)));
        q.setPadding(th.dp(12), th.dp(10), th.dp(12), th.dp(10));
        s.add(q, 0);
        TextView status = th.caption("Keeps the text and headings (no ads or menus) as a book in your Library.");
        s.add(status, 10);
        s.add(th.primaryButton("download", "Save", v -> {
            String url = Article.link(q.getText());
            if (url == null) {
                status.setText(L.tr("Paste a web address that starts with https://"));
                return;
            }
            v.setEnabled(false);
            status.setText(L.tr("Saving…"));
            new Thread(() -> {
                try {
                    Article a = Article.fetch(url);
                    if (a.paragraphs.isEmpty()) throw new java.io.IOException(L.tr("no text found"));
                    String uri = a.save(this);
                    runOnUiThread(() -> {
                        s.dismiss();
                        L.toast(this, L.t("Saved “{0}”", a.title), android.widget.Toast.LENGTH_SHORT).show();
                        for (Book b : library(this)) if (b.uri.equals(uri)) open(this, b);
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> {
                        v.setEnabled(true);
                        status.setText(L.t("Couldn't save it ({0}). Check the address and the internet.", String.valueOf(e.getMessage())));
                    });
                }
            }).start();
        }), 14);
        s.show();
    }

    private SharedPreferences prefs() {
        return getSharedPreferences(Prefs.NAME, MODE_PRIVATE);
    }

    @Override
    protected void refresh() {
        List<Book> all = library(this);
        if (all.isEmpty()) {
            page.addView(empty("library", "No books yet", "EPUB, PDF and text files from this tablet, a USB stick or the cloud."),
                    th.fullWidth(10));
            return;
        }
        filter = prefs().getString("lib_filter", "all");
        // search
        LinearLayout search = new LinearLayout(this);
        search.setGravity(Gravity.CENTER_VERTICAL);
        search.setPadding(th.dp(10), 0, th.dp(10), 0);
        search.setBackground(th.surface(th.mono ? th.card : Theme.alpha(Theme.GRAY, 0x1F), th.dp(10)));
        search.addView(th.icon("search", th.secondary, 18));
        EditText q = new EditText(this);
        q.setHint(L.tr("Search your library"));
        q.setText(words);
        q.setSingleLine(true);
        q.setBackground(null);
        q.setTextSize(16 * Ui.scale);
        q.setTextColor(th.text);
        q.setHintTextColor(th.secondary);
        q.setPaddingRelative(th.dp(8), th.dp(10), 0, th.dp(10));
        q.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                words = s.toString().trim().toLowerCase(Locale.ROOT);
                fillShelf();
            }
        });
        search.addView(q, new LinearLayout.LayoutParams(0, -2, 1f));
        page.addView(search, th.fullWidth(0));
        // filters, only those that have books
        String[][] kinds = {{"all", "All"}, {"epub", "Books"}, {"pdf", "PDFs"}, {"txt", "Text"}, {"done", "Finished"}};
        LinearLayout chips = new LinearLayout(this);
        int shown = 0;
        for (String[] k : kinds) {
            boolean has = k[0].equals("all");
            for (Book b : all) has |= k[0].equals("done") ? b.finished() : b.type.equals(k[0]);
            if (!has) continue;
            shown++;
            boolean on = k[0].equals(filter);
            TextView c = th.text(k[1], 15, on ? (th.mono ? th.background : th.background) : th.text, true);
            c.setPadding(th.dp(16), th.dp(8), th.dp(16), th.dp(8));
            c.setBackground(Theme.round(on ? th.text : (th.mono ? th.fill : Theme.alpha(Theme.GRAY, 0x1F)), th.dp(18)));
            th.click(c, v -> {
                prefs().edit().putString("lib_filter", k[0]).apply();
                redraw();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.setMarginEnd(th.dp(8));
            chips.addView(c, lp);
        }
        // your shelves (long press one to rename or delete it)
        List<String> names = shelfNames(this);
        if (filter.startsWith("shelf:") && !names.contains(filter.substring(6))) filter = "all";
        for (String name : names) {
            List<String> on = shelf(this, name);
            boolean has = false;
            for (Book b : all) has |= on != null && on.contains(b.uri);
            if (!has) continue;
            shown++;
            String key = "shelf:" + name;
            boolean sel = key.equals(filter);
            TextView c = th.text(L.tr(name), 15, sel ? th.background : th.text, true);
            c.setPadding(th.dp(16), th.dp(8), th.dp(16), th.dp(8));
            c.setBackground(Theme.round(sel ? th.text : (th.mono ? th.fill : Theme.alpha(Theme.GRAY, 0x1F)), th.dp(18)));
            th.click(c, v -> {
                prefs().edit().putString("lib_filter", key).apply();
                redraw();
            });
            c.setOnLongClickListener(v -> {
                shelfActions(name);
                return true;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.setMarginEnd(th.dp(8));
            chips.addView(c, lp);
        }
        if (shown > 2 || filter.startsWith("shelf:")) {
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            hs.addView(chips);
            page.addView(hs, th.fullWidth(14));
        }
        shelf = new LinearLayout(this);
        shelf.setOrientation(LinearLayout.VERTICAL);
        page.addView(shelf, th.fullWidth(20));
        fillShelf();
    }

    private void fillShelf() {
        if (shelf == null) return;
        shelf.removeAllViews();
        List<Book> list = new ArrayList<>();
        List<String> onShelf = filter.startsWith("shelf:") ? shelf(this, filter.substring(6)) : null;
        for (Book b : library(this)) {
            boolean kind = filter.equals("all") || (filter.equals("done") ? b.finished()
                    : filter.startsWith("shelf:") ? onShelf != null && onShelf.contains(b.uri) : b.type.equals(filter));
            boolean match = words.isEmpty() || (b.title + " " + b.author).toLowerCase(Locale.ROOT).contains(words);
            if (kind && match) list.add(b);
        }
        String sort = prefs().getString("lib_sort", "recent");
        if (sort.equals("title")) list.sort((a, b) -> a.title.compareToIgnoreCase(b.title));
        else if (sort.equals("progress")) list.sort((a, b) -> Float.compare(b.progress(), a.progress()));
        if (list.isEmpty()) {
            shelf.addView(th.caption("No books match."));
            return;
        }
        int width = Math.min(820, getResources().getConfiguration().screenWidthDp);
        int columns = width >= 700 ? 5 : width >= 520 ? 4 : 3;
        LinearLayout row = null;
        for (int i = 0; i < list.size(); i++) {
            if (i % columns == 0) {
                row = new LinearLayout(this);
                row.setGravity(Gravity.BOTTOM);
                shelf.addView(row, th.fullWidth(i == 0 ? 0 : 24));
            }
            row.addView(cell(list.get(i)), th.weighted(i % columns == 0 ? 0 : 18));
        }
        int rest = list.size() % columns;
        for (int i = rest; rest != 0 && i < columns; i++) row.addView(new View(this), th.weighted(18));
    }

    private View cell(Book b) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        View cover = Covers.of(this, th, b, false);
        th.click(cover, v -> open(this, b));
        cover.setOnLongClickListener(v -> {
            bookMenu(b);
            return true;
        });
        cover.setContentDescription(b.title);
        cell.addView(cover, th.fullWidth(0));
        LinearLayout foot = new LinearLayout(this);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        TextView state;
        if (b.total <= 0) {
            state = th.text("NEW", 10, th.mono ? th.background : 0xFFFFFFFF, true);
            state.setPadding(th.dp(5), th.dp(2), th.dp(5), th.dp(2));
            state.setBackground(Theme.round(th.accent, th.dp(4)));
        } else {
            state = th.text(b.progressText(), 13, b.finished() ? (th.mono ? th.text : Theme.GREEN) : th.secondary, b.finished());
        }
        foot.addView(state);
        foot.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        View more = th.icon("more", th.secondary, 22);
        more.setContentDescription(L.tr("More"));
        th.click(more, v -> bookMenu(b));
        foot.addView(more, new LinearLayout.LayoutParams(th.dp(32), th.dp(26)));
        cell.addView(foot, th.fullWidth(8));
        return cell;
    }

    private void shelfActions(String name) {
        Sheet.menu(this, L.tr(name),
                new Sheet.Item("Rename shelf", "pencil", () -> askName("Rename shelf", L.tr(name), to -> {
                    changeShelf(this, name, to);
                    if (filter.equals("shelf:" + name)) prefs().edit().putString("lib_filter", "shelf:" + to).apply();
                    redraw();
                })),
                new Sheet.Item("Delete shelf", "trash", true, () -> {
                    changeShelf(this, name, null);  // the books stay in the Library
                    prefs().edit().putString("lib_filter", "all").apply();
                    redraw();
                }));
    }

    private void sortMenu() {
        String s = prefs().getString("lib_sort", "recent");
        String[][] all = {{"recent", "Recent"}, {"title", "Title"}, {"progress", "Progress"}};
        List<Sheet.Item> items = new ArrayList<>();
        for (String[] o : all) {
            items.add(new Sheet.Item(o[1] + (o[0].equals(s) ? "  ✓" : ""), null, () -> {
                prefs().edit().putString("lib_sort", o[0]).apply();
                fillShelf();
            }));
        }
        Sheet.menu(this, "Sort by", items);
    }
}
