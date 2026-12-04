package io.github.aliihjt.aireader;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Base for every AI Reader screen, like an iPad app: full screen, "‹ Back"
 * and a large title. Content is a centred column (max ~820dp wide) that
 * scrolls. Subclasses fill {@link #content} in {@link #build()}.
 */
abstract class Page extends Activity {
    protected Theme th;
    protected LinearLayout content;

    /** Page title. */
    protected abstract String title();

    protected abstract void build();

    /** true = content fills the screen instead of scrolling (the reader). */
    protected boolean fullScreen() {
        return false;
    }

    /** The first screen (the library): no back button. */
    protected boolean root() {
        return false;
    }

    /** Buttons on the right of the navigation bar, or null. */
    protected View navButtons() {
        return null;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Ui.loadScale(this);
        th = new Theme(this);

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        int side = th.dp(20);
        column.setPadding(side, th.dp(14), side, th.dp(24));
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        column.addView(content, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                fullScreen() ? 0 : LinearLayout.LayoutParams.WRAP_CONTENT, fullScreen() ? 1f : 0f));
        build();
        if (!fullScreen()) {  // the large title scrolls with the page
            TextView big = th.largeTitle(title());
            big.setPadding(th.dp(4), 0, 0, th.dp(10));
            column.addView(big, 0);
        }

        // centred, not stretched across a wide tablet
        FrameLayout center = new FrameLayout(this);
        int max = Math.round(820 * getResources().getDisplayMetrics().density);
        int width = Math.min(max, getResources().getDisplayMetrics().widthPixels);
        center.addView(column, new FrameLayout.LayoutParams(fullScreen() ? FrameLayout.LayoutParams.MATCH_PARENT : width,
                fullScreen() ? FrameLayout.LayoutParams.MATCH_PARENT : FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_HORIZONTAL));
        View body = center;
        if (!fullScreen()) {
            ScrollView scroll = new ScrollView(this);
            scroll.setFillViewport(true);
            scroll.addView(center);
            body = scroll;
        }

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(th.background);
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.addView(navBar());
        if (fullScreen()) {
            View hairline = new View(this);
            hairline.setBackgroundColor(th.separator);
            screen.addView(hairline, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                    Math.max(1, th.dp(0.5f))));
        }
        screen.addView(body, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(screen, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);

        // draw under transparent system bars, but keep everything clear of them
        getWindow().setStatusBarColor(0);
        getWindow().setNavigationBarColor(0);
        int light = !th.dark ? View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0;
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | light);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int t, b;
            if (Build.VERSION.SDK_INT >= 30) {
                t = insets.getInsets(WindowInsets.Type.statusBars()).top;
                b = Math.max(insets.getInsets(WindowInsets.Type.navigationBars()).bottom,
                        insets.getInsets(WindowInsets.Type.ime()).bottom);
            } else {
                t = insets.getSystemWindowInsetTop();
                b = insets.getSystemWindowInsetBottom();
            }
            v.setPadding(0, t, 0, b);
            return insets;
        });
    }

    /** iOS navigation bar: "‹ Back" on the left, the title (full-screen pages only), buttons on the right. */
    private View navBar() {
        FrameLayout bar = new FrameLayout(this);
        bar.setMinimumHeight(th.dp(48));
        if (!root()) {
            TextView back = th.text("‹ Back", 17, th.accent, false);
            back.setGravity(Gravity.CENTER_VERTICAL);
            back.setPadding(th.dp(14), 0, th.dp(14), 0);
            back.setMinHeight(th.dp(48));
            th.click(back, v -> finish());
            bar.addView(back, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT,
                    th.dp(48), Gravity.START | Gravity.CENTER_VERTICAL));
        }
        if (fullScreen()) {
            TextView name = th.text(title(), 17, th.text, true);
            bar.addView(name, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        }
        View right = navButtons();
        if (right != null) {
            right.setPadding(0, 0, th.dp(8), 0);
            bar.addView(right, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.END | Gravity.CENTER_VERTICAL));
        }
        return bar;
    }

    /** A plain symbol button for the navigation bar. */
    protected TextView navButton(String symbol, View.OnClickListener l) {
        TextView b = th.text(symbol, 21, th.accent, false);
        b.setGravity(Gravity.CENTER);
        b.setMinWidth(th.dp(44));
        b.setMinHeight(th.dp(44));
        th.click(b, l);
        return b;
    }

    // ---- small helpers for subclasses ----

    protected void add(View v) {
        content.addView(v, th.fullWidth(0));
    }

    protected void add(View v, int topDp) {
        content.addView(v, th.fullWidth(topDp));
    }

    protected void section(String title) {
        content.addView(th.sectionHeader(title));
    }
}
