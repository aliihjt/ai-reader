package io.github.aliihjt.aireader;

import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

/** Words: the words you saved while reading, with their sentence; quiz yourself with the AI. */
public class VocabActivity extends Page {
    private LinearLayout list;
    private String filter = "";

    @Override
    protected String title() {
        return "Saved";
    }

    @Override
    protected boolean root() {
        return true;
    }

    @Override
    protected String tab() {
        return "saved";
    }

    @Override
    protected void build() {
        add(savedSwitcher("words"), 0);
        LinearLayout top = new LinearLayout(this);
        top.setGravity(android.view.Gravity.CENTER_VERTICAL);
        top.setPadding(th.dp(10), 0, th.dp(10), 0);
        top.setBackground(th.surface(th.mono ? th.card : Theme.alpha(Theme.GRAY, 0x1F), th.dp(10)));
        top.addView(th.icon("search", th.secondary, 18));
        EditText search = new EditText(this);
        search.setHint(L.tr("Search words"));
        search.setSingleLine(true);
        search.setBackground(null);
        search.setTextSize(16 * Ui.scale);
        search.setTextColor(th.text);
        search.setHintTextColor(th.secondary);
        search.setPaddingRelative(th.dp(8), th.dp(10), 0, th.dp(10));
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                filter = s.toString().trim().toLowerCase(Locale.ROOT);
                refresh();
            }
        });
        top.addView(search, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        add(top, 16);
        add(th.secondaryButton("sparkles", L.t("Quiz me with {0}", AiApp.name(this)), v -> quiz()), 10);
        add(th.caption("In a book, double-tap a word, then “Save to Words”."), 8);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        add(list, 14);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        list.removeAllViews();
        List<ReadingData.Word> words = ReadingData.words(this);
        int shown = 0;
        for (ReadingData.Word w : words) {
            if (!filter.isEmpty() && !w.word.toLowerCase(Locale.ROOT).contains(filter)) continue;
            String sub = w.sentence.isEmpty() ? w.book : "“" + w.sentence + "”" + (w.book.isEmpty() ? "" : " — " + w.book);
            LinearLayout r = th.row(null, 0, w.word, sub, th.chevron());
            ((TextView) ((LinearLayout) r.getChildAt(0)).getChildAt(0)).setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
            th.click(r, v -> actions(w));
            list.addView(th.group(r), th.fullWidth(shown == 0 ? 0 : 8));
            shown++;
        }
        if (words.isEmpty()) list.addView(th.caption("No words yet."));
        else if (shown == 0) list.addView(th.caption(L.t("No word matches “{0}”.", filter)));
    }

    private void actions(ReadingData.Word w) {
        Sheet.menu(this, w.word,
                new Sheet.Item("Look it up", "search", () -> WordLookup.show(this, w.word, w.sentence, w.book)),
                new Sheet.Item("Remove", "trash", true, () -> {
                    ReadingData.removeWord(this, w.time);
                    refresh();
                }));
    }

    /** Sends the newest 30 words to the main AI for a short quiz. */
    private void quiz() {
        List<ReadingData.Word> words = ReadingData.words(this);
        if (words.isEmpty()) {
            L.toast(this, "Save some words first.", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        StringBuilder q = new StringBuilder("Quiz me on these words I met while reading. Ask one question at a time "
                + "(meaning, Persian ↔ English translation, or use it in a sentence), wait for my answer, then tell me "
                + "if I was right. Words:\n");
        for (int i = 0; i < words.size() && i < 30; i++) {
            ReadingData.Word w = words.get(i);
            q.append("- ").append(w.word);
            if (!w.sentence.isEmpty()) q.append(" (in: \"").append(w.sentence).append("\")");
            q.append('\n');
        }
        AiApp.ask(this, q.toString(), null);
    }
}
