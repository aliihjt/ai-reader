package io.github.aliihjt.aireader;

import android.app.Activity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** The sheet for "Who is this character again?": the name, where it came up so far, and a button to ask the AI. */
final class WhoIs {
    private WhoIs() {
    }

    /** Looks for a name in what was read so far, and answers on the main thread. */
    interface Reader {
        void find(String name, Consumer<Mentions> then);
    }

    static void ask(Activity a, String title, String ai, Reader reader) {
        Sheet s = Sheet.titled(a, "Who is this character again?");
        Theme th = s.th;
        EditText q = new EditText(a);
        q.setHint(L.tr("The character’s name"));
        q.setSingleLine(true);
        q.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        q.setTextColor(th.text);
        q.setHintTextColor(th.secondary);
        q.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        q.setBackground(th.surface(th.mono ? th.card : th.dark ? 0xFF2C2C2E : 0xFFFFFFFF, th.dp(10)));
        q.setPadding(th.dp(12), th.dp(10), th.dp(12), th.dp(10));
        s.add(q, 0);
        s.add(th.caption("Only the pages you have already read are used."), 10);
        q.setOnEditorActionListener((v, action, ev) -> {
            String name = q.getText().toString();
            if (Mentions.tidy(name).length() < 2) return true;
            s.dismiss();
            show(a, name, title, ai, reader);
            return true;
        });
        s.show();
        q.requestFocus();
    }

    static void show(Activity a, String name, String title, String ai, Reader reader) {
        Sheet s = Sheet.titled(a, L.t("Who is {0}?", Mentions.tidy(name)));
        Theme th = s.th;
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(th.caption("Looking through what you’ve read…"));
        s.add(box, 0);
        s.show();
        reader.find(name, m -> {
            if (a.isDestroyed()) return;
            box.removeAllViews();
            if (m.count == 0) {
                box.addView(th.caption(L.t("“{0}” is not in the part you’ve read so far. Check the spelling.", m.name)));
                return;
            }
            box.addView(th.caption(L.t(m.count == 1 ? "{0} mention in what you’ve read so far" : "{0} mentions in what you’ve read so far", m.count)));
            boolean fa = a.getSharedPreferences(Prefs.NAME, Activity.MODE_PRIVATE).getBoolean("ai_persian", false);
            box.addView(th.primaryButton("sparkles", L.t("Ask {0}", AiApp.name(ai)), v -> {
                s.dismiss();
                AiApp.ask(a, ai, m.question(title, fa), null);
            }), th.fullWidth(10));
            box.addView(th.secondaryButton("more", "Ask another AI…", v -> AiApp.choose(a, other -> {
                s.dismiss();
                AiApp.ask(a, other, m.question(title, fa), null);
            })), th.fullWidth(8));
            List<View> rows = new ArrayList<>();
            rows.add(quote(th, m.first, "First time"));
            if (m.count > 1) rows.add(quote(th, m.last, "Last time"));
            box.addView(th.group(rows.toArray(new View[0])), th.fullWidth(14));
        });
    }

    private static View quote(Theme th, String text, String when) {
        LinearLayout r = th.row(null, 0, text, when, null);
        ((TextView) ((LinearLayout) r.getChildAt(0)).getChildAt(0)).setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        return r;
    }
}
