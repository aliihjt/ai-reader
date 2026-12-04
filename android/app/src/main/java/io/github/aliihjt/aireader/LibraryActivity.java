package io.github.aliihjt.aireader;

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
        row.addView(navButton("plus", v -> pick()));
        return row;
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
        if (shown > 2) {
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
        for (Book b : library(this)) {
            boolean kind = filter.equals("all") || (filter.equals("done") ? b.finished() : b.type.equals(filter));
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
