package io.github.aliihjt.aireader;

import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Highlights and notes, per book. Export a book's as Markdown: to Downloads,
 * to Downloads, to Notes, or share it to any app (Obsidian, Keep…).
 */
public class HighlightsActivity extends Page {
    private String only;  // one book's uri, or null for every book
    private LinearLayout list;

    @Override
    protected String title() {
        return root() ? "Saved" : "Highlights";
    }

    @Override
    protected boolean root() {
        return getIntent().getStringExtra("uri") == null;
    }

    @Override
    protected String tab() {
        return "saved";
    }

    @Override
    protected void build() {
        only = getIntent().getStringExtra("uri");
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        if (root()) add(savedSwitcher("highlights"), 0);
        else add(th.caption(getIntent().getStringExtra("title")), 0);
        add(list, 18);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        list.removeAllViews();
        Map<String, List<ReadingData.Highlight>> books = new LinkedHashMap<>();
        for (ReadingData.Highlight h : ReadingData.highlights(this, only)) {
            List<ReadingData.Highlight> l = books.get(h.book);
            if (l == null) books.put(h.book, l = new java.util.ArrayList<>());
            l.add(h);
        }
        if (books.isEmpty()) {
            list.addView(th.caption("No highlights yet. In a book, select text (long-press and drag), "
                    + "then tap Highlight. Add a note to it if you like."));
            return;
        }
        for (Map.Entry<String, List<ReadingData.Highlight>> e : books.entrySet()) {
            String book = e.getKey(), name = e.getValue().get(0).title;
            LinearLayout head = new LinearLayout(this);
            head.setGravity(android.view.Gravity.CENTER_VERTICAL);
            TextView t = th.text(name, 20, th.text, true);
            head.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            head.addView(th.secondaryButton("share", "Export", v -> export(book, name)));
            list.addView(head, th.fullWidth(list.getChildCount() == 0 ? 0 : 26));
            list.addView(th.caption(L.t(e.getValue().size() == 1 ? "{0} highlight" : "{0} highlights", e.getValue().size())), th.fullWidth(2));
            for (ReadingData.Highlight h : e.getValue()) list.addView(card(h), th.fullWidth(10));
        }
    }

    private View card(ReadingData.Highlight h) {
        LinearLayout c = th.card();
        LinearLayout row = new LinearLayout(this);
        View bar = new View(this);
        bar.setBackground(Theme.round(ReadingData.paint(h.color), th.dp(3)));
        row.addView(bar, new LinearLayout.LayoutParams(th.dp(5), LinearLayout.LayoutParams.MATCH_PARENT));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPaddingRelative(th.dp(12), 0, 0, 0);
        TextView quote = th.body(h.text);
        quote.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        texts.addView(quote);
        if (!h.note.isEmpty()) {
            TextView note = th.text(h.note, 15, th.text, false);
            note.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
            texts.addView(note, th.fullWidth(8));
        }
        texts.addView(th.caption(L.t("Part {0}", h.part + 1)), th.fullWidth(6));
        row.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        c.addView(row);
        c.setPadding(th.dp(14), th.dp(12), th.dp(14), th.dp(12));
        th.click(c, v -> actions(h));
        return c;
    }

    private static String question(ReadingData.Highlight h) {
        return "From “" + h.title + "”:\n\n" + h.text + (h.note.isEmpty() ? "" : "\n\nMy note: " + h.note)
                + "\n\nExplain this passage and why it matters.";
    }

    private void actions(ReadingData.Highlight h) {
        Sheet.menu(this, h.text.length() > 140 ? h.text.substring(0, 140) + "…" : h.text,
                new Sheet.Item("Open in the book", "book", () -> openBook(h)),
                new Sheet.Item(L.t("Ask {0} about it", AiApp.name(this)), "sparkles", () -> AiApp.ask(this, question(h), null)),
                AiApp.other(this, ai -> AiApp.ask(this, ai, question(h), null)),
                new Sheet.Item("Copy to Notes", "note", () -> {
                    NotesActivity.addNote(this, "“" + h.text + "”\n— " + h.title + (h.note.isEmpty() ? "" : "\n\n" + h.note));
                    toast("Saved in Notes");
                }),
                new Sheet.Item("Copy", "copy", () -> {
                    getSystemService(android.content.ClipboardManager.class)
                            .setPrimaryClip(android.content.ClipData.newPlainText("highlight", h.text));
                    toast("Copied");
                }),
                new Sheet.Item("Delete", "trash", true, () -> {
                    ReadingData.removeHighlight(this, h.time);
                    refresh();
                }));
    }

    private void openBook(ReadingData.Highlight h) {
        for (BooksActivity.Book b : BooksActivity.library(this)) {
            if (b.uri.equals(h.book)) {
                startActivity(new Intent(this, ReaderActivity.class).putExtra("uri", b.uri)
                        .putExtra("title", b.title).putExtra("type", b.type).putExtra("pos", h.part));
                return;
            }
        }
        toast("That book is no longer in Books.");
    }

    // ---- export ----

    private void export(String book, String name) {
        String md = ReadingData.markdown(this, book, name);
        String file = name.replaceAll("[\\\\/:*?\"<>|]", " ").trim() + " - highlights.md";
        Sheet.menu(this, L.t("Export highlights of “{0}”", name),
                new Sheet.Item("Share (Obsidian, Keep, email…)", "share", () -> startActivity(Intent.createChooser(
                        new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, L.t("{0}: highlights", name))
                                .putExtra(Intent.EXTRA_TEXT, md), "Share highlights"))),
                new Sheet.Item("Save to Downloads", "download", () -> saveToDownloads(file, md)),
                new Sheet.Item("Copy to Notes", "note", () -> {
                    NotesActivity.addNote(this, md);
                    toast("Saved in Notes");
                }));
    }

    private void saveToDownloads(String file, String md) {
        if (Build.VERSION.SDK_INT < 29) {
            toast("Saving needs Android 10. Use Share instead.");
            return;
        }
        ContentValues v = new ContentValues();
        v.put(MediaStore.Downloads.DISPLAY_NAME, file);
        v.put(MediaStore.Downloads.MIME_TYPE, "text/markdown");
        v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/AI Reader");
        try {
            Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            try (OutputStream out = getContentResolver().openOutputStream(u)) {
                out.write(md.getBytes(StandardCharsets.UTF_8));
            }
            toast("Saved in Downloads › AI Reader");
        } catch (Exception e) {
            toast(L.t("Couldn't save: {0}", e.getMessage()));
        }
    }


    private void toast(String s) {
        L.toast(this, s, Toast.LENGTH_SHORT).show();
    }
}
