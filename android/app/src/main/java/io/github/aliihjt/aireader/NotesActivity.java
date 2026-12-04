package io.github.aliihjt.aireader;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Sticky notes: quotes and AI answers from your books, and anything you write.
 * Stored on this device as [{id, text, color}]; Share sends one anywhere.
 */
public class NotesActivity extends Page {
    private static final String[] NAMES = {"yellow", "pink", "blue", "green", "purple", "orange"};
    private static final int[] PAPER = {0xFFFFE58A, 0xFFFFB3C7, 0xFFA8D4FF, 0xFFB5EBA8, 0xFFD9B8F5, 0xFFFFCB8A};
    private SharedPreferences prefs;
    private LinearLayout grid;

    @Override
    protected String title() {
        return "Saved";
    }

    @Override
    protected boolean root() {
        return true;
    }

    @Override
    protected View navButtons() {
        LinearLayout row = new LinearLayout(this);
        row.addView(navButton("share", v -> shareAll()));
        row.addView(navButton("plus", v -> edit(-1)));
        return row;
    }

    @Override
    protected String tab() {
        return "saved";
    }

    @Override
    protected void build() {
        prefs = getSharedPreferences(Prefs.NAME, MODE_PRIVATE);
        add(savedSwitcher("notes"), 0);
        add(th.caption("Tap + for a new note, a note to edit it. Share sends them all as one text (Obsidian, Keep, email…)."), 14);
        grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        add(grid, 16);
        refresh();
    }

    // ---- storage ----

    private JSONArray notes() {
        try {
            return new JSONArray(prefs.getString("notes", "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    private void save(JSONArray all) {
        prefs.edit().putString("notes", all.toString()).apply();
        refresh();
    }

    private void shareAll() {
        JSONArray all = notes();
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < all.length(); i++) {
            if (i > 0) text.append("\n\n———\n\n");
            text.append(all.optJSONObject(i).optString("text"));
        }
        if (text.length() == 0) return;
        startActivity(android.content.Intent.createChooser(new android.content.Intent(android.content.Intent.ACTION_SEND)
                .setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text.toString()), "Share notes"));
    }

    /** Adds a note from another page (AI answers, book highlights). */
    static void addNote(android.content.Context c, String text) {
        SharedPreferences p = c.getSharedPreferences(Prefs.NAME, MODE_PRIVATE);
        try {
            JSONArray all = new JSONArray(p.getString("notes", "[]"));
            all.put(new JSONObject().put("id", Long.toString(System.currentTimeMillis(), 36))
                    .put("text", text.length() > 5000 ? text.substring(0, 5000) : text)
                    .put("color", NAMES[all.length() % NAMES.length]));
            p.edit().putString("notes", all.toString()).apply();
        } catch (JSONException ignored) {
        }
    }


    // ---- grid ----

    private void refresh() {
        grid.removeAllViews();
        JSONArray all = notes();
        if (all.length() == 0) {
            grid.addView(th.caption("No notes yet. Tap “New note” to write one."));
            return;
        }
        int columns = Math.min(820, getResources().getConfiguration().screenWidthDp) >= 640 ? 3 : 2;
        LinearLayout row = null;
        for (int i = 0; i < all.length(); i++) {
            if (i % columns == 0) {
                row = new LinearLayout(this);
                grid.addView(row, th.fullWidth(i == 0 ? 0 : 12));
            }
            row.addView(note(all.optJSONObject(i), i), th.weighted(i % columns == 0 ? 0 : 12));
        }
        int rest = all.length() % columns;
        for (int i = rest; rest != 0 && i < columns; i++) row.addView(new View(this), th.weighted(12));
    }

    private View note(JSONObject n, int index) {
        TextView t = th.text(n.optString("text"), 16, 0xFF1D1D1F, false);
        t.setMaxLines(8);
        t.setMinHeight(th.dp(110));
        t.setGravity(Gravity.TOP | Gravity.START);
        int p = th.dp(14);
        t.setPadding(p, p, p, p);
        t.setBackground(th.pressable(paper(n.optString("color")), th.dp(14)));
        t.setElevation(th.dp(3));
        th.click(t, v -> edit(index));
        return t;
    }

    private static int paper(String name) {
        for (int i = 0; i < NAMES.length; i++) if (NAMES[i].equals(name)) return PAPER[i];
        return PAPER[0];
    }

    // ---- editor ----

    private void edit(int index) {
        JSONObject existing = index >= 0 ? notes().optJSONObject(index) : null;
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int p = th.dp(20);
        form.setPadding(p, th.dp(8), p, 0);

        EditText text = new EditText(this);
        text.setHint(L.tr("Write anything, in any language"));
        text.setText(existing == null ? "" : existing.optString("text"));
        text.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        text.setMinLines(5);
        text.setGravity(Gravity.TOP | Gravity.START);

        String[] colour = {existing == null ? NAMES[notes().length() % NAMES.length]
                : existing.optString("color", NAMES[0])};
        LinearLayout palette = new LinearLayout(this);
        View[] swatches = new View[NAMES.length];
        for (int i = 0; i < NAMES.length; i++) {
            String c = NAMES[i];
            View s = new View(this);
            swatches[i] = s;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(th.dp(34), th.dp(34));
            lp.setMarginEnd(th.dp(10));
            palette.addView(s, lp);
            th.click(s, v -> {
                colour[0] = c;
                paint(swatches, c);
            });
        }
        paint(swatches, colour[0]);
        form.addView(palette, th.fullWidth(4));
        form.addView(text, th.fullWidth(10));

        AlertDialog.Builder dialog = new AlertDialog.Builder(this)
                .setTitle(L.tr(existing == null ? "New note" : "Edit note"))
                .setView(form)
                .setPositiveButton(L.tr("Save"), (d, w) -> {
                    String body = text.getText().toString().trim();
                    if (body.isEmpty()) return;
                    try {
                        JSONObject n = new JSONObject()
                                .put("id", existing == null ? Long.toString(System.currentTimeMillis(), 36)
                                        : existing.optString("id"))
                                .put("text", body)
                                .put("color", colour[0]);
                        JSONArray all = notes();
                        if (index >= 0) all.put(index, n);
                        else all.put(n);
                        save(all);
                    } catch (JSONException ignored) {
                    }
                })
                .setNegativeButton(L.tr("Cancel"), null);
        if (existing != null) {
            dialog.setNeutralButton(L.tr("Delete"), (d, w) -> {
                JSONArray all = notes();
                all.remove(index);
                save(all);
            });
        }
        dialog.show();
        text.requestFocus();
    }

    private void paint(View[] swatches, String selected) {
        for (int i = 0; i < swatches.length; i++) {
            android.graphics.drawable.GradientDrawable g = Theme.round(PAPER[i], th.dp(17));
            if (NAMES[i].equals(selected)) g.setStroke(th.dp(3), th.text);
            swatches[i].setBackground(g);
        }
    }

}
