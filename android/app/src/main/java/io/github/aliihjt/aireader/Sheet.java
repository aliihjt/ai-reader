package io.github.aliihjt.aireader;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * iOS sheets: a panel that slides up from the bottom (centred on a wide tablet),
 * with a grab handle. {@link #menu} is an action sheet: a title, rows with line
 * icons, and Cancel. The web app has the same ones.
 */
final class Sheet {
    private final Activity a;
    private final Theme th;
    private final Dialog dialog;
    final LinearLayout body;

    private Sheet(Activity a, String title, boolean done) {
        this.a = a;
        th = new Theme(a);
        dialog = new Dialog(a);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        int sheetBg = th.mono ? th.background : th.dark ? 0xFF1C1C1E : 0xFFF2F2F7;
        body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(th.dp(16), th.dp(6), th.dp(16), th.dp(18));
        View grab = new View(a);
        grab.setBackground(Theme.round(Theme.alpha(th.secondary, 0x55), th.dp(3)));
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(th.dp(36), th.dp(5));
        glp.gravity = Gravity.CENTER_HORIZONTAL;
        glp.bottomMargin = th.dp(8);
        body.addView(grab, glp);
        if (title != null && done) {
            FrameLayout head = new FrameLayout(a);
            TextView t = th.text(title, 17, th.text, true);
            head.addView(t, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
            TextView d = th.text("Done", 17, th.accent, true);
            d.setPadding(th.dp(8), th.dp(10), th.dp(4), th.dp(10));
            th.click(d, v -> dismiss());
            head.addView(d, new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.CENTER_VERTICAL));
            head.setMinimumHeight(th.dp(44));
            body.addView(head, th.fullWidth(0));
            body.addView(new View(a), new LinearLayout.LayoutParams(1, th.dp(8)));
        }
        ScrollView scroll = new ScrollView(a);
        scroll.addView(body);
        FrameLayout panel = new FrameLayout(a);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(sheetBg);
        float r = th.dp(14);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        if (th.mono) bg.setStroke(Math.max(1, th.dp(1.25f)), th.outline);
        panel.setBackground(bg);
        panel.addView(scroll);
        dialog.setContentView(panel);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0));
            w.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            int width = Math.min(a.getResources().getDisplayMetrics().widthPixels, th.dp(620));
            w.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(0.32f);
            w.setWindowAnimations(android.R.style.Animation_InputMethod);  // slides up from the bottom
        }
    }

    /** A sheet with a title and Done; add views to {@link #body}, then {@link #show}. */
    static Sheet titled(Activity a, String title) {
        return new Sheet(a, title, true);
    }

    void add(View v, int topDp) {
        body.addView(v, th.fullWidth(topDp));
    }

    void show() {
        if (!a.isFinishing()) dialog.show();
    }

    void dismiss() {
        dialog.dismiss();
    }

    void onDismiss(Runnable r) {
        dialog.setOnDismissListener(d -> r.run());
    }

    /** One choice in an action sheet. icon = a line icon name (or null), danger = red. */
    static final class Item {
        final String label, icon;
        final boolean danger;
        final Runnable action;

        Item(String label, String icon, Runnable action) {
            this(label, icon, false, action);
        }

        Item(String label, String icon, boolean danger, Runnable action) {
            this.label = label;
            this.icon = icon;
            this.danger = danger;
            this.action = action;
        }
    }

    /** An iOS action sheet. */
    static Sheet menu(Activity a, String title, java.util.List<Item> items) {
        Sheet s = new Sheet(a, null, false);
        Theme th = s.th;
        if (title != null) {
            TextView t = th.text(title, 13, th.secondary, false);
            t.setGravity(Gravity.CENTER);
            t.setMaxLines(3);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t.setPadding(th.dp(12), th.dp(6), th.dp(12), th.dp(12));
            s.body.addView(t, th.fullWidth(0));
        }
        int rowBg = th.mono ? th.card : th.dark ? 0xFF2C2C2E : 0xFFFFFFFF;
        LinearLayout list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setBackground(th.surface(rowBg, th.dp(12)));
        list.setClipToOutline(true);
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            if (it == null) continue;
            if (list.getChildCount() > 0) {
                View line = new View(a);
                line.setBackgroundColor(th.separator);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.max(1, th.dp(0.5f)));
                lp.setMarginStart(th.dp(56));
                list.addView(line, lp);
            }
            int color = it.danger ? Theme.RED : th.text;
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(th.dp(52));
            row.setPadding(th.dp(16), th.dp(8), th.dp(16), th.dp(8));
            row.setBackground(th.pressable(rowBg, 0));
            View icon = it.icon == null ? new View(a) : th.icon(it.icon, it.danger ? Theme.RED : th.accent, 22);
            row.addView(icon, new LinearLayout.LayoutParams(th.dp(24), th.dp(24)));
            TextView label = th.text(it.label, 17, color, false);
            label.setPaddingRelative(th.dp(16), 0, 0, 0);
            label.setTextDirection(L.fa ? View.TEXT_DIRECTION_ANY_RTL : View.TEXT_DIRECTION_FIRST_STRONG);
            row.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));
            th.click(row, v -> {
                s.dismiss();
                it.action.run();
            });
            list.addView(row);
        }
        s.body.addView(list, th.fullWidth(0));
        TextView cancel = th.text("Cancel", 17, th.accent, true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setMinHeight(th.dp(54));
        cancel.setBackground(th.surface(rowBg, th.dp(12)));
        th.click(cancel, v -> s.dismiss());
        s.body.addView(cancel, th.fullWidth(10));
        s.show();
        return s;
    }

    static Sheet menu(Activity a, String title, Item... items) {
        return menu(a, title, java.util.Arrays.asList(items));
    }
}
