package io.github.aliihjt.aireader;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Base for every AI Reader screen, like Apple Books on iPad: full screen, a large
 * title that turns into a small one in the bar when you scroll, "‹ Back" on
 * pushed screens, and the tab bar (Home · Library · Discover · Saved) on the
 * four main ones. Content is a centred column (max ~820dp wide) that scrolls.
 * Subclasses fill {@link #content} in {@link #build()}.
 */
abstract class Page extends Activity {
    protected Theme th;
    protected LinearLayout content;
    private TextView smallTitle;
    private String look;

    /** Page title. */
    protected abstract String title();

    protected abstract void build();

    /** true = content fills the screen instead of scrolling (the reader). */
    protected boolean fullScreen() {
        return false;
    }

    /** One of the four main screens: no back button, the tab bar at the bottom. */
    protected boolean root() {
        return false;
    }

    /** Which tab this screen belongs to: home, library, discover or saved. */
    protected String tab() {
        return null;
    }

    /** White page with soft grey cards (Home, Library, Discover) instead of the grouped grey. */
    protected boolean plain() {
        return false;
    }

    /** Text next to the back chevron. */
    protected String backLabel() {
        return "Back";
    }

    /** Buttons on the right of the navigation bar, or null. */
    protected View navButtons() {
        return null;
    }

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(L.wrap(base));  // Persian: right-to-left everywhere, dialogs too
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Ui.loadScale(this);
        th = new Theme(this);
        if (plain()) th.plain();
        look = look();

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        int side = fullScreen() ? 0 : th.dp(20);
        column.setPadding(side, fullScreen() ? 0 : th.dp(2), side, th.dp(28));
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        column.addView(content, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                fullScreen() ? 0 : LinearLayout.LayoutParams.WRAP_CONTENT, fullScreen() ? 1f : 0f));
        build();
        TextView big = null;
        if (!fullScreen()) {  // the large title scrolls with the page
            big = th.largeTitle(title());
            big.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
            big.setPadding(0, 0, 0, th.dp(14));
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
        View bar = navBar();
        if (!fullScreen()) {
            ScrollView scroll = new ScrollView(this);
            scroll.setFillViewport(true);
            if (th.mono) scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
            scroll.addView(center);
            body = scroll;
            // the small title (and a hairline under the bar) once the large one has scrolled away
            TextView large = big;
            scroll.setOnScrollChangeListener((v, x, y, ox, oy) -> {
                boolean under = y > large.getHeight() - th.dp(8);
                if (under == smallTitle.getAlpha() > 0.5f) return;
                smallTitle.animate().alpha(under ? 1f : 0f).setDuration(150).start();
                bar.setBackground(under ? barBackground() : null);
            });
        }

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(th.background);
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.addView(bar);
        if (fullScreen()) bar.setBackground(barBackground());
        screen.addView(body, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        if (root() && tab() != null) screen.addView(tabBar());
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

    private String look() {
        return getSharedPreferences(Prefs.NAME, MODE_PRIVATE).getInt("uiscale", 115) + L.choice(this) + Ui.isDark(this) + Theme.blackAndWhite(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!fullScreen() && !look().equals(look)) recreate();  // the look or language was changed in Settings or the tour
    }

    @Override
    protected void onStop() {
        super.onStop();
        GoalWidget.refresh(this);
    }

    /** The page colour with a thin line at the bottom. */
    private android.graphics.drawable.Drawable barBackground() {
        android.graphics.drawable.LayerDrawable d = new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{
                new android.graphics.drawable.ColorDrawable(th.separator), new android.graphics.drawable.ColorDrawable(th.background)});
        d.setLayerInset(1, 0, 0, 0, Math.max(1, th.dp(0.5f)));
        return d;
    }

    /** iOS navigation bar: "‹ Back" on the left, the small title in the middle, buttons on the right. */
    private View navBar() {
        FrameLayout bar = new FrameLayout(this);
        bar.setMinimumHeight(th.dp(50));
        if (!root()) {
            LinearLayout back = new LinearLayout(this);
            back.setGravity(Gravity.CENTER_VERTICAL);
            back.addView(th.icon("back", th.accent, 26));
            back.addView(th.text(backLabel(), 17, th.accent, false));
            back.setPaddingRelative(th.dp(8), 0, th.dp(14), 0);
            th.click(back, v -> finish());
            back.setContentDescription(L.tr("Back"));
            bar.addView(back, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT,
                    th.dp(50), Gravity.START | Gravity.CENTER_VERTICAL));
        }
        smallTitle = th.text(title(), 17, th.text, true);
        smallTitle.setSingleLine(true);
        smallTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        smallTitle.setMaxWidth(getResources().getDisplayMetrics().widthPixels / 2);
        smallTitle.setAlpha(fullScreen() ? 1f : 0f);
        bar.addView(smallTitle, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        View right = navButtons();
        if (right != null) {
            right.setPaddingRelative(0, 0, th.dp(8), 0);
            bar.addView(right, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.END | Gravity.CENTER_VERTICAL));
        }
        return bar;
    }

    /** A button for the navigation bar: a line icon (by name), or a short text. */
    protected View navButton(String icon, View.OnClickListener l) {
        View b;
        if (Theme.iconId(this, icon) != 0) {
            ImageView i = th.icon(icon, th.accent, 26);
            i.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            i.setLayoutParams(new LinearLayout.LayoutParams(th.dp(44), th.dp(44)));
            i.setContentDescription(icon);
            b = i;
        } else {
            TextView t = th.text(icon, 19, th.accent, false);
            t.setGravity(Gravity.CENTER);
            t.setMinWidth(th.dp(44));
            t.setMinHeight(th.dp(44));
            b = t;
        }
        b.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(Theme.alpha(th.accent, 0x33)), null, null));
        th.click(b, l);
        return b;
    }

    // ---- the tab bar ----

    static final String[][] TABS = {{"home", "Home"}, {"library", "Library"}, {"discover", "Discover"}, {"saved", "Saved"}};

    private View tabBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER);
        bar.setPadding(th.dp(8), th.dp(6), th.dp(8), th.dp(4));
        int bg = th.mono ? th.background : th.dark ? 0xFF121214 : 0xFFF9F9F9;
        android.graphics.drawable.LayerDrawable d = new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{
                new android.graphics.drawable.ColorDrawable(th.separator), new android.graphics.drawable.ColorDrawable(bg)});
        d.setLayerInset(1, 0, Math.max(1, th.dp(0.5f)), 0, 0);
        bar.setBackground(d);
        for (String[] t : TABS) {
            boolean on = t[0].equals(tab());
            int color = on ? th.accent : th.mono ? th.secondary : Theme.GRAY;
            LinearLayout b = new LinearLayout(this);
            b.setOrientation(LinearLayout.VERTICAL);
            b.setGravity(Gravity.CENTER);
            b.addView(th.icon(t[0], color, 26));
            TextView label = th.text(t[1], 10.5f, color, true);
            label.setPadding(0, th.dp(2), 0, 0);
            label.setGravity(Gravity.CENTER_HORIZONTAL);
            b.addView(label);
            b.setContentDescription(L.tr(t[1]));
            th.click(b, v -> {
                if (!on) openTab(this, t[0]);
            });
            bar.addView(b, new LinearLayout.LayoutParams(0, th.dp(52), 1f));
        }
        return bar;
    }

    static Class<?> tabScreen(Activity a, String tab) {
        switch (tab) {
            case "library":
                return LibraryActivity.class;
            case "discover":
                return GetBooksActivity.class;
            case "saved":
                String s = a.getSharedPreferences(Prefs.NAME, MODE_PRIVATE).getString("saved_tab", "highlights");
                return "words".equals(s) ? VocabActivity.class : "notes".equals(s) ? NotesActivity.class : HighlightsActivity.class;
            default:
                return BooksActivity.class;
        }
    }

    /** Switches tab without an animation, like an iPad tab bar. */
    static void openTab(Activity a, String tab) {
        a.startActivity(new Intent(a, tabScreen(a, tab))
                .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_NO_ANIMATION));
        a.overridePendingTransition(0, 0);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        // Back on Library, Discover or Saved goes Home; on Home it leaves the app
        if (root() && tab() != null && !"home".equals(tab())) openTab(this, "home");
        else super.onBackPressed();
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

    /** Highlights · Words · Notes, at the top of the Saved tab. */
    protected View savedSwitcher(String current) {
        return th.segmented(new String[][]{{"highlights", "Highlights"}, {"words", "Words"}, {"notes", "Notes"}}, current, t -> {
            if (t.equals(current)) return;
            getSharedPreferences(Prefs.NAME, MODE_PRIVATE).edit().putString("saved_tab", t).apply();
            startActivity(new Intent(this, tabScreen(this, "saved")).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION));
            overridePendingTransition(0, 0);
            finish();
            overridePendingTransition(0, 0);
        });
    }

    /** Apple Books section title: bold, with an optional chevron and action. */
    protected View heading(String title, Runnable more) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = th.text(title, 22, th.text, false);
        t.setTypeface(L.font(true, "sans-serif"));
        row.addView(t);
        if (more != null) {
            row.addView(th.icon("chevron", th.secondary, 20));
            th.click(row, v -> more.run());
        }
        row.setPadding(0, th.dp(26), 0, th.dp(12));
        return row;
    }
}
