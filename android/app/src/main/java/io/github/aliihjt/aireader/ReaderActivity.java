package io.github.aliihjt.aireader;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.text.Html;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Reads one book: PDF pages (swipe or ◀ ▶, zoom, night mode), or EPUB / text
 * chapters in a web view (text size, night mode, read aloud, highlights,
 * double-tap a word to translate it). Select text to ask the AI about it or
 * keep it as a note. Remembers where you stopped and how long you read.
 */
public class ReaderActivity extends Page {
    private static final String HOST = "https://book.local/";
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private SharedPreferences prefs;
    private String uri, type, bookTitle;
    private int index, total;
    private TextView where;
    private FrameLayout body;
    private boolean night;  // a dark reading theme
    private String theme;

    /** Reading themes, like Apple Books: key, name, paper, ink, bold. */
    static final String[][] THEMES = {
            {"original", "Original", "#FFFFFF", "#1D1D1F", ""}, {"quiet", "Quiet", "#4A4A4D", "#D8D8DA", ""},
            {"paper", "Paper", "#F8F1E3", "#4A3B2C", ""}, {"bold", "Bold", "#FFFFFF", "#000000", "b"},
            {"calm", "Calm", "#ECE6D6", "#2F2B24", ""}, {"night", "Night", "#000000", "#E5E5EA", ""}};
    private int paper = Color.WHITE, ink = 0xFF1D1D1F;

    private void loadTheme() {
        theme = prefs.getString("reader_theme", prefs.getBoolean("reader_night", th.dark) ? "night" : "original");
        if (th.mono) theme = th.dark ? "night" : "original";  // black & white screen: plain black on white
        for (String[] t : THEMES) {
            if (!t[0].equals(theme)) continue;
            paper = Color.parseColor(t[2]);
            ink = Color.parseColor(t[3]);
        }
        night = Color.luminance(paper) < 0.4f;
    }

    private boolean themeBold() {
        return "bold".equals(theme);
    }
    private boolean bold;          // Aa › Bold text: thicker letters, clearer on a black & white screen
    private boolean vazir;         // Aa › Persian font: Vazirmatn (bundled; no download, no Google)
    private boolean volumeKeys;    // Aa › Volume buttons turn pages
    private boolean pages;         // Aa › Turn pages: no scrolling, tap or swipe the sides
    private boolean bookRtl;       // this part is Persian / Arabic: "next" is on the left
    private String findText;       // Search: the words to show once the part has loaded
    private int findAt;            // … and which match in the part
    private int zoom;  // PDF: 100..300 %, text: font size %

    // PDF
    private ParcelFileDescriptor fd;
    private PdfRenderer pdf;
    private ImageView pageView;
    private ScrollView pageScroll;
    private Bitmap pageBitmap;

    // EPUB / text
    private WebView web;
    private ZipFile zip;
    private final List<String> chapters = new ArrayList<>();
    private String plainHtml;
    private int restoreScroll;

    // read aloud
    private TextToSpeech tts;
    private boolean ttsReady, listening, stopAtPartEnd;
    private List<String> paras = new ArrayList<>();
    private int sayAt;
    private int rate = 1;  // index in RATES
    private static final float[] RATES = {0.8f, 1f, 1.25f, 1.5f, 2f};
    private LinearLayout listenBar;
    private TextView playButton, rateButton, sleepButton;
    private final Runnable sleepStop = this::stopListening;
    private long readSince;

    @Override
    protected String title() {
        String t = getIntent().getStringExtra("title");
        return t == null ? "Book" : t.length() > 40 ? t.substring(0, 39) + "…" : t;
    }

    @Override
    protected boolean fullScreen() {
        return true;
    }

    @Override
    protected void build() {
        prefs = getSharedPreferences(Prefs.NAME, MODE_PRIVATE);
        uri = getIntent().getStringExtra("uri");
        type = getIntent().getStringExtra("type");
        bookTitle = getIntent().getStringExtra("title");
        index = getIntent().getIntExtra("pos", 0);
        restoreScroll = BooksActivity.savedScroll(this, uri);
        loadTheme();
        bold = prefs.getBoolean("reader_bold", th.mono);
        vazir = prefs.getBoolean("reader_vazir", true);
        volumeKeys = prefs.getBoolean("reader_volume_keys", true);
        pages = prefs.getBoolean("reader_pages", false);
        zoom = "pdf".equals(type) ? 100 : prefs.getInt("reader_font", 110);

        content.addView(toolbar());
        content.addView(listenBar());
        View back = recapBanner();
        if (back != null) content.addView(back);
        body = new FrameLayout(this);
        body.setBackgroundColor(paper);
        content.addView(body, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        try {
            if ("pdf".equals(type)) openPdf();
            else if ("epub".equals(type)) openEpub();
            else openText();
        } catch (Exception e) {
            TextView err = th.body(L.t("Can't open this book: {0}\nIt may have been moved or deleted. Remove it from Books and add it again.",
                    L.tr(e.getMessage())));
            err.setPadding(th.dp(20), th.dp(20), th.dp(20), th.dp(20));
            body.addView(err);
        }
    }

    // ---- toolbar ----

    private View toolbar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(icon("back", "Previous", v -> go(index - 1)));
        where = th.text("", 13, th.secondary, true);
        where.setGravity(Gravity.CENTER);
        where.setMinWidth(th.dp(64));
        bar.addView(where);
        bar.addView(icon("chevron", "Next", v -> go(index + 1)));
        // the rest scrolls sideways when the tablet is upright
        LinearLayout tools = new LinearLayout(this);
        tools.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        TextView aa = th.text("Aa", 19, th.accent, false);
        aa.setTypeface(android.graphics.Typeface.SERIF);
        aa.setGravity(Gravity.CENTER);
        aa.setContentDescription(L.tr("Themes & Settings"));
        th.click(aa, v -> themesSheet());
        tools.addView(aa, new LinearLayout.LayoutParams(th.dp(44), th.dp(44)));
        tools.addView(icon("search", "Search in this book", v -> searchSheet()));
        tools.addView(icon("bookmark", "Bookmarks", v -> bookmarksSheet()));
        if ("pdf".equals(type)) {
            tools.addView(icon("zoomout", "Smaller", v -> scale(-1)));
            tools.addView(icon("zoomin", "Bigger", v -> scale(1)));
        }
        tools.addView(icon("speaker", "Read aloud", v -> startListening()));
        tools.addView(icon("headphones", "Audiobook", v -> audiobook()));
        tools.addView(icon("highlighter", "Highlight", v -> highlight()));
        tools.addView(icon("note", "Note", v -> note()));
        tools.addView(icon("share", "Share", v -> handoff()));
        tools.addView(icon("saved", "Highlights in this book", v -> startActivity(new Intent(this, HighlightsActivity.class)
                .putExtra("uri", uri).putExtra("title", bookTitle))));
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        scroll.addView(tools, new FrameLayout.LayoutParams(-1, -2, Gravity.END));
        bar.addView(scroll, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        // always on the screen: on a phone the scrolling part hides whatever is at its end
        bar.addView(icon("sparkles", L.t("Ask {0}", AiApp.name(this)), v -> askAi(AiApp.main(this))));
        bar.setPaddingRelative(th.dp(6), 0, th.dp(8), th.dp(4));
        return bar;
    }

    /** Shown while reading aloud: play / pause, paragraph back and forward, speed, sleep timer. */
    private View listenBar() {
        listenBar = new LinearLayout(this);
        listenBar.setGravity(Gravity.CENTER_VERTICAL);
        listenBar.setVisibility(View.GONE);
        TextView label = th.text("Reading aloud", 14, th.secondary, true);
        listenBar.addView(label, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        listenBar.addView(tool("⏮", v -> speakFrom(Math.max(0, sayAt - 1))));
        playButton = tool("⏸", v -> {
            if (listening) pauseListening();
            else resumeListening();
        });
        listenBar.addView(playButton);
        listenBar.addView(tool("⏭", v -> speakFrom(Math.min(paras.size() - 1, sayAt + 1))));
        rateButton = tool("1×", v -> {
            rate = (rate + 1) % RATES.length;
            rateButton.setText(rateLabel());
            prefs.edit().putInt("tts_rate", rate).apply();
            if (tts != null) tts.setSpeechRate(RATES[rate]);
            if (listening) speakFrom(sayAt);
        });
        listenBar.addView(rateButton);
        sleepButton = tool("⏲", v -> sleepTimer());
        listenBar.addView(sleepButton);
        listenBar.addView(tool("✕", v -> stopListening()));
        listenBar.setPaddingRelative(th.dp(14), 0, th.dp(8), th.dp(8));
        return listenBar;
    }

    private String rateLabel() {
        float r = RATES[rate];
        return (r == (int) r ? String.valueOf((int) r) : String.valueOf(r)) + "×";
    }

    /** A toolbar button: a line icon in the accent colour, with a name for TalkBack. */
    private View icon(String name, String label, View.OnClickListener l) {
        ImageView i = th.icon(name, th.accent, 44);
        i.setPadding(th.dp(10), th.dp(10), th.dp(10), th.dp(10));
        i.setContentDescription(L.tr(label));
        i.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(Theme.alpha(th.accent, 0x33)), null, null));
        th.click(i, l);
        return i;
    }

    private TextView tool(String label, View.OnClickListener l) {
        TextView b = th.secondaryButton(label, l);
        b.setTextSize(14 * Ui.scale);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, th.dp(38));
        lp.setMarginStart(th.dp(6));
        b.setLayoutParams(lp);
        b.setPadding(th.dp(12), 0, th.dp(12), 0);
        return b;
    }

    private void showWhere() {
        where.setText(total <= 0 ? "" : L.t("pdf".equals(type) ? "Page {0} / {1}" : "Part {0} / {1}", index + 1, total));
    }

    private void go(int i) {
        go(i, 0);
    }

    /** Opens part (or page) i at a place 0..1000 inside it. */
    private void go(int i, int at) {
        if (total <= 0 || i < 0 || i >= total) return;
        savePosition(0);
        index = i;
        restoreScroll = at;
        if (web != null) web.clearMatches();
        if (pdf != null) renderPage();
        else loadChapter();
    }

    private void scale(int dir) {
        if (pdf != null) {
            zoom = Math.max(100, Math.min(300, zoom + dir * 50));
            renderPage();
        } else {
            zoom = Math.max(70, Math.min(220, zoom + dir * 10));
            prefs.edit().putInt("reader_font", zoom).apply();
            applyStyle();
        }
    }

    /** Apple Books' "Themes & Settings": text size, six themes, bold, the Persian font, volume buttons. */
    private void themesSheet() {
        Sheet s = Sheet.titled(this, "Themes & Settings");
        int cardBg = th.mono ? th.card : th.dark ? 0xFF2C2C2E : 0xFFFFFFFF;
        LinearLayout size = new LinearLayout(this);
        size.setGravity(Gravity.CENTER_VERTICAL);
        size.setBackground(th.surface(cardBg, th.dp(12)));
        TextView small = th.text("A", 16, th.text, false), big = th.text("A", 26, th.text, false);
        TextView pct = th.text("", 13, th.secondary, false);
        Runnable showPct = () -> pct.setText(L.t("{0}%", zoom));
        showPct.run();
        for (TextView a : new TextView[]{small, big}) {
            a.setTypeface(android.graphics.Typeface.SERIF);
            a.setGravity(Gravity.CENTER);
        }
        th.click(small, v -> {
            scale(-1);
            showPct.run();
        });
        th.click(big, v -> {
            scale(1);
            showPct.run();
        });
        small.setContentDescription(L.tr("Smaller text"));
        big.setContentDescription(L.tr("Bigger text"));
        size.addView(small, new LinearLayout.LayoutParams(0, th.dp(52), 1f));
        pct.setGravity(Gravity.CENTER);
        size.addView(pct, new LinearLayout.LayoutParams(th.dp(64), -2));
        size.addView(big, new LinearLayout.LayoutParams(0, th.dp(52), 1f));
        s.add(size, 0);

        if (!th.mono) {
            LinearLayout grid = new LinearLayout(this);
            grid.setOrientation(LinearLayout.VERTICAL);
            LinearLayout row = null;
            List<TextView> tiles = new ArrayList<>();
            for (int i = 0; i < THEMES.length; i++) {
                String[] t = THEMES[i];
                if (i % 3 == 0) {
                    row = new LinearLayout(this);
                    grid.addView(row, th.fullWidth(i == 0 ? 0 : 10));
                }
                TextView tile = th.text("Aa\n" + L.tr(t[1]), 13, Color.parseColor(t[3]), false);
                android.text.SpannableString sp = new android.text.SpannableString("Aa\n" + L.tr(t[1]));
                sp.setSpan(new android.text.style.RelativeSizeSpan(2f), 0, 2, 0);
                sp.setSpan(new android.text.style.TypefaceSpan("serif"), 0, 2, 0);
                if (!t[4].isEmpty()) sp.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0, 2, 0);
                tile.setText(sp);
                tile.setGravity(Gravity.CENTER);
                tile.setLineSpacing(0, 1.1f);
                tile.setPadding(0, th.dp(12), 0, th.dp(10));
                tile.setTag(t[0]);
                tiles.add(tile);
                th.click(tile, v -> {
                    prefs.edit().putString("reader_theme", t[0]).apply();
                    loadTheme();
                    paintThemes(tiles);
                    applyTheme();
                });
                row.addView(tile, th.weighted(i % 3 == 0 ? 0 : 10));
            }
            paintThemes(tiles);
            s.add(grid, 16);
        }

        LinearLayout group = th.group(
                th.row(null, 0, "Bold text", null, th.toggle(bold, on -> {
                    bold = on;
                    prefs.edit().putBoolean("reader_bold", on).apply();
                    applyStyle();
                })),
                th.row(null, 0, "Persian font: Vazirmatn", "Built in, no download", th.toggle(vazir, on -> {
                    vazir = on;
                    prefs.edit().putBoolean("reader_vazir", on).apply();
                    applyStyle();
                })),
                th.row(null, 0, "Volume buttons turn pages", null, th.toggle(volumeKeys, on -> {
                    volumeKeys = on;
                    prefs.edit().putBoolean("reader_volume_keys", on).apply();
                })),
                pdf != null ? null : th.row(null, 0, "Turn pages like a book", "No scrolling: tap or swipe the sides", th.toggle(pages, on -> {
                    pages = on;
                    prefs.edit().putBoolean("reader_pages", on).apply();
                    applyStyle();
                })));
        group.setBackground(th.surface(cardBg, th.dp(12)));
        group.setElevation(0);
        s.add(group, 18);
        s.show();
    }

    private void paintThemes(List<TextView> tiles) {
        for (TextView tile : tiles) {
            String key = (String) tile.getTag();
            String[] t = THEMES[0];
            for (String[] x : THEMES) if (x[0].equals(key)) t = x;
            android.graphics.drawable.GradientDrawable g = Theme.round(Color.parseColor(t[2]), th.dp(14));
            g.setStroke(key.equals(theme) ? th.dp(2.5f) : Math.max(1, th.dp(0.75f)), key.equals(theme) ? th.accent : 0x66808080);
            tile.setBackground(g);
        }
    }

    private void applyTheme() {
        body.setBackgroundColor(paper);
        if (pdf != null) paintNight();
        else applyStyle();
    }

    // ---- PDF ----

    @SuppressLint("ClickableViewAccessibility")
    private void openPdf() throws IOException {
        fd = getContentResolver().openFileDescriptor(Uri.parse(uri), "r");
        pdf = new PdfRenderer(fd);
        total = pdf.getPageCount();
        index = Math.min(index, total - 1);
        pageView = new ImageView(this);
        pageView.setAdjustViewBounds(true);
        HorizontalScrollView wide = new HorizontalScrollView(this);
        wide.addView(pageView);
        pageScroll = new ScrollView(this);
        if (th.mono) pageScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);  // no glow on a black & white screen
        pageScroll.addView(wide);
        body.addView(pageScroll);
        // swipe sideways to turn the page
        GestureDetector swipe = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                if (a == null || zoom > 100 || Math.abs(vx) < 1.5f * Math.abs(vy) || Math.abs(vx) < 800) return false;
                go(vx < 0 ? index + 1 : index - 1);
                return true;
            }
        });
        pageScroll.setOnTouchListener((v, ev) -> {
            swipe.onTouchEvent(ev);
            return false;
        });
        body.post(this::renderPage);
    }

    private void renderPage() {
        int width = Math.max(body.getWidth(), th.dp(300)) * zoom / 100;
        int page = index;
        showWhere();
        worker.execute(() -> {
            try {
                PdfRenderer.Page p = pdf.openPage(page);
                int height = Math.round(width * (float) p.getHeight() / p.getWidth());
                Bitmap bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                bmp.eraseColor(Color.WHITE);
                p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                p.close();
                main.post(() -> {
                    if (isDestroyed()) return;
                    pageBitmap = bmp;
                    pageView.setImageBitmap(bmp);
                    pageView.setLayoutParams(new FrameLayout.LayoutParams(width, height));
                    paintNight();
                    pageScroll.scrollTo(0, restoreScroll * height / 1000);
                    restoreScroll = 0;
                    savePosition(0);
                });
            } catch (RuntimeException ignored) {  // closed while drawing
            }
        });
    }

    /** The page in the reading theme: white paper becomes the theme's paper, black text its ink. */
    private void paintNight() {
        if (pageView == null) return;
        if ("original".equals(theme) || "bold".equals(theme)) {
            pageView.setColorFilter(null);
            return;
        }
        float[] m = new float[20];
        int[] shift = {16, 8, 0};
        for (int c = 0; c < 3; c++) {
            int p = (paper >> shift[c]) & 0xFF, i = (ink >> shift[c]) & 0xFF;
            m[c * 5 + c] = (p - i) / 255f;  // 0 (black) -> ink, 255 (white) -> paper
            m[c * 5 + 4] = i;
        }
        m[18] = 1;
        pageView.setColorFilter(new ColorMatrixColorFilter(new ColorMatrix(m)));
    }

    // ---- EPUB ----

    private void openEpub() throws Exception {
        File copy = new File(getCacheDir(), "books/" + Integer.toHexString(uri.hashCode()) + ".epub");
        if (!copy.exists()) {
            copy.getParentFile().mkdirs();
            try (InputStream in = getContentResolver().openInputStream(Uri.parse(uri));
                 OutputStream out = new FileOutputStream(copy)) {
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
        }
        zip = new ZipFile(copy);
        String opf = rootFile();
        String base = opf.contains("/") ? opf.substring(0, opf.lastIndexOf('/') + 1) : "";
        Map<String, String> manifest = new HashMap<>();
        List<String> spine = new ArrayList<>();
        XmlPullParser x = android.util.Xml.newPullParser();
        x.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false);
        try (InputStream in = zip.getInputStream(zip.getEntry(opf))) {
            x.setInput(in, null);
            for (int e = x.getEventType(); e != XmlPullParser.END_DOCUMENT; e = x.next()) {
                if (e != XmlPullParser.START_TAG) continue;
                String tag = x.getName().replaceAll(".*:", "");
                if (tag.equals("item")) manifest.put(x.getAttributeValue(null, "id"), x.getAttributeValue(null, "href"));
                else if (tag.equals("itemref")) spine.add(x.getAttributeValue(null, "idref"));
            }
        }
        for (String id : spine) {
            String href = manifest.get(id);
            if (href != null) chapters.add(normalise(base + URLDecoder.decode(href, "UTF-8")));
        }
        total = chapters.size();
        if (total == 0) throw new IOException("no chapters found");
        index = Math.min(index, total - 1);
        setUpWeb();
        loadChapter();
    }

    private String rootFile() throws Exception {
        XmlPullParser x = android.util.Xml.newPullParser();
        try (InputStream in = zip.getInputStream(zip.getEntry("META-INF/container.xml"))) {
            x.setInput(in, null);
            for (int e = x.getEventType(); e != XmlPullParser.END_DOCUMENT; e = x.next()) {
                if (e == XmlPullParser.START_TAG && x.getName().endsWith("rootfile")) {
                    return x.getAttributeValue(null, "full-path");
                }
            }
        }
        throw new IOException("not an EPUB");
    }

    /** "OEBPS/text/../images/a.png" -> "OEBPS/images/a.png" */
    private static String normalise(String path) {
        List<String> parts = new ArrayList<>();
        for (String p : path.split("/")) {
            if (p.isEmpty() || p.equals(".")) continue;
            if (p.equals("..")) {
                if (!parts.isEmpty()) parts.remove(parts.size() - 1);
            } else {
                parts.add(p);
            }
        }
        return String.join("/", parts);
    }

    // ---- text ----

    private void openText() throws IOException {
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        try (InputStream in = getContentResolver().openInputStream(Uri.parse(uri))) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0 && all.size() < 8_000_000) all.write(buf, 0, n);
        }
        String text = Passage.decode(all.toByteArray());
        // paragraphs, so read aloud can follow along
        StringBuilder html = new StringBuilder("<html><head><meta charset='utf-8'>"
                + "<meta name='viewport' content='width=device-width'></head><body dir='auto'>");
        for (String para : text.split("\\r?\\n\\s*\\n")) {
            if (para.trim().isEmpty()) continue;
            html.append("<p dir='auto' style='white-space:pre-wrap;margin:0 0 1em'>")
                    .append(Html.escapeHtml(para.replaceAll("^\\s*\\n|\\n\\s*$", ""))).append("</p>");
        }
        plainHtml = html.append("</body></html>").toString();
        total = 1;
        index = 0;
        setUpWeb();
        loadChapter();
    }

    // ---- web view for EPUB and text ----

    @SuppressLint("SetJavaScriptEnabled")
    private void setUpWeb() {
        web = new WebView(this);
        if (th.mono) web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.getSettings().setJavaScriptEnabled(true);  // only for text size, night mode and selection
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.setBackgroundColor(Color.TRANSPARENT);
        web.addJavascriptInterface(new Bridge(), "FP");
        GestureDetector turner = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                if (!pages || a == null || Math.abs(vx) < 1.5f * Math.abs(vy) || Math.abs(vx) < 600) return false;
                boolean forward = vx < 0 != bookRtl;  // a Persian book turns the other way
                turn(forward ? 1 : -1);
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                if (!pages) return false;
                float x = e.getX() / Math.max(1, web.getWidth());
                if (x > 0.28f && x < 0.72f) return false;
                boolean right = x >= 0.72f;
                turn(right != bookRtl ? 1 : -1);
                return true;
            }
        });
        web.setOnTouchListener((v, ev) -> {
            turner.onTouchEvent(ev);
            return false;
        });
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                String url = r.getUrl().toString();
                if (url.startsWith(HOST + "fp-font/")) {  // the bundled Persian font (any book, text too)
                    try {
                        return new WebResourceResponse("font/ttf", null,
                                getAssets().open("fonts/" + r.getUrl().getLastPathSegment()));
                    } catch (IOException ex) {
                        return new WebResourceResponse("text/plain", "utf-8", null);
                    }
                }
                // the text book itself (newer WebViews ask about it too), or a picture inside a chapter: nothing is fetched
                if (url.startsWith("data:")) return null;
                if (zip == null || !url.startsWith(HOST)) {
                    // a book may not load anything from the internet
                    return new WebResourceResponse("text/plain", "utf-8", null);
                }
                try {
                    String path = normalise(URLDecoder.decode(r.getUrl().getPath().substring(1), "UTF-8"));
                    ZipEntry e = zip.getEntry(path);
                    if (e == null) return new WebResourceResponse("text/plain", "utf-8", null);
                    return new WebResourceResponse(mime(path), "utf-8", zip.getInputStream(e));
                } catch (IOException ex) {
                    return new WebResourceResponse("text/plain", "utf-8", null);
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String url = r.getUrl().toString();
                if (url.startsWith(HOST)) {  // a link inside the book: follow it, keep the part number right
                    String path = normalise(r.getUrl().getPath().substring(1));
                    int i = chapters.indexOf(path);
                    if (i >= 0) index = i;
                    showWhere();
                    return false;
                }
                startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl()));  // web links open in the browser
                return true;
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                applyStyle();
                v.evaluateJavascript("/[\\u0600-\\u06FF]/.test((document.body.innerText||'').substring(0,600))",
                        r -> bookRtl = "true".equals(r));
                if (findText != null) showFound();
                v.evaluateJavascript(TAP_WORD, null);
                applyHighlights();
                int at = restoreScroll;
                restoreScroll = 0;
                if (at > 0) {
                    v.evaluateJavascript("window.scrollTo(0," + at + "*document.body.scrollHeight/1000)", null);
                }
                if (listening) collectAndSpeak(false);  // turned the page while listening
            }
        });
        body.addView(web);
    }

    private void loadChapter() {
        showWhere();
        if (web != null) web.clearMatches();
        if (plainHtml != null) web.loadDataWithBaseURL(HOST, plainHtml, "text/html", "utf-8", null);
        else web.loadUrl(HOST + Uri.encode(chapters.get(index), "/"));
        savePosition(0);
    }

    // ---- the volume buttons (and a keyboard's Page Down / Up, space) turn the page, without animation

    @Override
    public boolean onKeyDown(int code, KeyEvent e) {
        int dir = 0;
        if (code == KeyEvent.KEYCODE_PAGE_DOWN || code == KeyEvent.KEYCODE_SPACE) dir = 1;
        else if (code == KeyEvent.KEYCODE_PAGE_UP) dir = -1;
        else if (volumeKeys && !listening && code == KeyEvent.KEYCODE_VOLUME_DOWN) dir = 1;
        else if (volumeKeys && !listening && code == KeyEvent.KEYCODE_VOLUME_UP) dir = -1;
        if (dir == 0) return super.onKeyDown(code, e);
        turn(dir);
        return true;
    }

    @Override
    public boolean onKeyUp(int code, KeyEvent e) {  // no volume change on the way up either
        if (volumeKeys && !listening && (code == KeyEvent.KEYCODE_VOLUME_DOWN || code == KeyEvent.KEYCODE_VOLUME_UP)) {
            return true;
        }
        return super.onKeyUp(code, e);
    }

    /** One screen on (dir 1) or back (-1); at the end of the page or part, the next one. */
    private void turn(int dir) {
        if (web != null) {
            web.evaluateJavascript("(function(){var h=innerHeight*0.92,y=scrollY,end=document.documentElement.scrollHeight-innerHeight;"
                    + "if(" + dir + ">0&&y>=end-4)return 'next';if(" + dir + "<0&&y<=4)return 'prev';"
                    + "window.scrollTo(0,y+" + dir + "*h);"
                    + (pages ? "if(document.body.animate)document.body.animate([{opacity:.35,transform:'translateX('+("
                    + (bookRtl ? -dir : dir) + "*-24)+'px)'},{opacity:1,transform:'none'}],{duration:180,easing:'ease-out'});" : "")
                    + "return 'moved';})()", r -> {
                if ("\"next\"".equals(r)) go(index + 1);
                else if ("\"prev\"".equals(r)) go(index - 1, pages ? 1000 : 0);
            });
        } else if (pageScroll != null) {  // a PDF page taller than the screen: its next part first
            int y = pageScroll.getScrollY(), view = pageScroll.getHeight();
            int end = pageScroll.getChildAt(0) == null ? 0 : pageScroll.getChildAt(0).getHeight() - view;
            if (dir > 0 && y < end - 4) pageScroll.scrollTo(0, Math.min(end, y + view * 92 / 100));
            else if (dir < 0 && y > 4) pageScroll.scrollTo(0, Math.max(0, y - view * 92 / 100));
            else go(index + dir);
        }
    }

    private void applyStyle() {
        if (web == null) return;
        // Vazirmatn only for Persian / Arabic letters: Latin text keeps the tablet's own font
        String persian = "unicode-range:U+0600-06FF,U+0750-077F,U+08A0-08FF,U+FB50-FDFF,U+FE70-FEFF,U+200C-200D;";
        String fonts = vazir ? "@font-face{font-family:FPVazir;font-weight:400;src:url(" + HOST + "fp-font/Vazirmatn-Regular.ttf);"
                + persian + "}@font-face{font-family:FPVazir;font-weight:600 900;src:url(" + HOST
                + "fp-font/Vazirmatn-Bold.ttf);" + persian + "}" : "";
        String css = fonts + "html{font-size:" + zoom + "% !important;scroll-behavior:auto !important}"
                + (pages ? "html,body{overflow:hidden !important}" : "")
                + "body{max-width:44em;margin:0 auto !important;padding:1.2em 1.4em 4em !important;line-height:1.75;"
                + "font-family:" + (vazir ? "FPVazir," : "") + "sans-serif !important;"
                + (bold || themeBold() ? "font-weight:600 !important;" : "")
                + "background:" + css(paper) + " !important;color:" + css(ink) + " !important;"
                + "}img,svg{max-width:100% !important;height:auto !important}"
                + (!"original".equals(theme) ? "a{color:" + (night ? "#8e85ff" : "#5a4fd6") + "}"
                + "*{background-color:transparent !important;color:inherit !important}" : "")
                + ".fp-say{background-color:rgba(10,132,255,.18) !important;border-radius:6px}"
                + ".fp-yellow{background-color:#ffe066 !important;color:#000 !important}"
                + ".fp-green{background-color:#9be58f !important;color:#000 !important}"
                + ".fp-blue{background-color:#8fc8ff !important;color:#000 !important}"
                + ".fp-pink{background-color:#ffa3c2 !important;color:#000 !important}"
                + "::highlight(fp-yellow){background-color:#ffe066;color:#000}"
                + "::highlight(fp-green){background-color:#9be58f;color:#000}"
                + "::highlight(fp-blue){background-color:#8fc8ff;color:#000}"
                + "::highlight(fp-pink){background-color:#ffa3c2;color:#000}";
        web.evaluateJavascript("(function(){var s=document.getElementById('fp-style');"
                + "if(!s){s=document.createElement('style');s.id='fp-style';(document.head||document.body).appendChild(s);}"
                + "s.textContent=" + JSONObject.quote(css) + ";})()", null);
    }

    private static String css(int color) {
        return String.format(Locale.ROOT, "#%06x", color & 0xFFFFFF);
    }

    private static String mime(String path) {
        String p = path.toLowerCase(Locale.ROOT);
        if (p.endsWith(".xhtml") || p.endsWith(".xht")) return "application/xhtml+xml";
        if (p.endsWith(".html") || p.endsWith(".htm")) return "text/html";
        if (p.endsWith(".css")) return "text/css";
        if (p.endsWith(".png")) return "image/png";
        if (p.endsWith(".jpg") || p.endsWith(".jpeg")) return "image/jpeg";
        if (p.endsWith(".gif")) return "image/gif";
        if (p.endsWith(".svg")) return "image/svg+xml";
        if (p.endsWith(".webp")) return "image/webp";
        if (p.endsWith(".ttf") || p.endsWith(".otf")) return "font/" + p.substring(p.length() - 3);
        if (p.endsWith(".woff")) return "font/woff";
        if (p.endsWith(".woff2")) return "font/woff2";
        return "application/octet-stream";
    }

    // ---- AI and notes ----

    /** Selected text (EPUB / text), or "" */
    private void selection(java.util.function.Consumer<String> then) {
        if (web == null) {
            then.accept("");
            return;
        }
        web.evaluateJavascript("window.getSelection().toString()", v -> {
            String s = "";
            try {
                s = new JSONArray("[" + v + "]").getString(0).trim();
            } catch (Exception ignored) {
            }
            then.accept(s);
        });
    }

    /** The AI as a reading helper: summary, quiz, explain simply, key words, Persian summary. */
    private static final String[][] HELP = {
            {"note", "Summarise this part", "Summarise this part of “%s” in a few short lines."},
            {"target", "Quiz me on this part", "Ask me 5 questions about this part of “%s”, one at a time. Wait for my answer each time, "
                    + "tell me if I was right, then ask the next."},
            {"sparkles", "Explain like I’m 10", "Explain this part of “%s” as if I were 10 years old."},
            {"star", "Key words and meanings", "List the hardest words in this part of “%s” with a simple meaning "
                    + "and their Persian (فارسی) translation."},
            {"globe", "خلاصه به فارسی", "این بخش از کتاب «%s» را به فارسی ساده خلاصه کن."},
            {"list", "What happened so far", "I'm at this part of “%s”. Without spoilers beyond it, remind me what has happened so far."}};

    /** The reading helper's sheet, asking one AI (the main one, or another picked for this question). */
    private void askAi(String ai) {
        selection(sel -> {
            boolean fa = prefs.getBoolean("ai_persian", false);
            List<Sheet.Item> items = new ArrayList<>();
            int first = sel.isEmpty() ? 0 : -1;
            for (int n = first; n < HELP.length; n++) {
                int i = n;
                items.add(new Sheet.Item(i < 0 ? "Explain the selected text" : HELP[i][1], i < 0 ? "quote" : HELP[i][0], () -> {
                    String lang = fa ? "\n\nAnswer in Persian (فارسی)." : "";
                    if (i < 0) {
                        AiApp.ask(this, ai, "Explain this passage from “" + bookTitle + "”." + lang + "\n\n---\n" + Passage.clean(sel), null);
                        return;
                    }
                    String prompt = String.format(HELP[i][2], bookTitle) + lang;
                    if (pdf != null) {  // a PDF page goes to the AI as a picture
                        if (pageBitmap != null) AiApp.ask(this, ai, prompt + "\n\n(This is page " + (index + 1) + ".)", pageBitmap);
                        return;
                    }
                    // where the reader is, not the start of the book; "what happened so far" needs what came before
                    boolean soFar = i == HELP.length - 1;
                    web.evaluateJavascript(Passage.script(soFar ? 9000 : 0, soFar ? 500 : 9000), v -> {
                        String text = "";
                        try {
                            text = new JSONArray("[" + v + "]").getString(0).trim();
                        } catch (Exception ignored) {
                        }
                        AiApp.ask(this, ai, prompt + "\n\n---\n" + Passage.clean(text), null);
                    });
                }));
            }
            items.add(new Sheet.Item(fa ? "Answers in Persian: on" : "Answers in Persian: off", "globe", () -> {
                prefs.edit().putBoolean("ai_persian", !fa).apply();
                askAi(ai);
            }));
            items.add(items.size() - 1, AiApp.other(this, this::askAi));
            if (web != null) {
                boolean named = Mentions.canBeName(sel);
                items.add(items.size() - 2, new Sheet.Item(named ? L.t("Who is “{0}” again?", Mentions.tidy(sel)) : "Who is this character again?", "search", () -> {
                    if (named) WhoIs.show(this, sel, bookTitle, ai, this::mentions);
                    else WhoIs.ask(this, bookTitle, ai, this::mentions);
                }));
            }
            Sheet.menu(this, L.t("Reading helper · {0}", AiApp.name(ai)), items);
        });
    }



    /** Where a name comes up from the start of the book to the bottom of the screen, never further. */
    private void mentions(String name, java.util.function.Consumer<Mentions> then) {
        int part = index;
        web.evaluateJavascript(Passage.READ_SO_FAR, v -> worker.execute(() -> {
            List<String> read = new ArrayList<>();
            if (part > 0) {
                try (BookText book = new BookText(this, uri, type)) {
                    for (int p = 0; p < part && p < book.parts(); p++) for (String s : book.paragraphs(p)) read.add(Passage.clean(s));
                } catch (Exception ignored) {  // the part on the screen is still there
                }
            }
            try {
                JSONArray here = new JSONArray(new JSONArray("[" + v + "]").getString(0));
                for (int i = 0; i < here.length(); i++) read.add(Passage.clean(here.getString(i)));
            } catch (Exception ignored) {
            }
            Mentions found = new Mentions(name, read);
            main.post(() -> {
                if (!isDestroyed()) then.accept(found);
            });
        }));
    }

    private void note() {
        selection(sel -> {
            String place = "pdf".equals(type) ? L.t("{0}, page {1}", bookTitle, index + 1) : bookTitle;
            if (!sel.isEmpty()) {
                NotesActivity.addNote(this, "“" + sel + "”\n— " + place);
                L.toast(this, "Saved in Notes", Toast.LENGTH_SHORT).show();
                return;
            }
            EditText field = new EditText(this);
            field.setHint(L.t("Your note about {0}", place));
            field.setMinLines(3);
            new AlertDialog.Builder(this).setTitle(L.tr("Note")).setView(field)
                    .setPositiveButton(L.tr("Save"), (d, w) -> {
                        String t = field.getText().toString().trim();
                        if (t.isEmpty()) return;
                        NotesActivity.addNote(this, t + "\n— " + place);
                        L.toast(this, "Saved in Notes", Toast.LENGTH_SHORT).show();
                    })
                    .setNegativeButton(L.tr("Cancel"), null).show();
        });
    }

    // ---- double-tap a word ----

    /** Double-tap a word: FP.word(word, its sentence). */
    private static final String TAP_WORD = "(function(){if(window.fpTap)return;window.fpTap=1;var last=0,lx=0,ly=0;"
            + "document.addEventListener('click',function(e){if(e.target.closest&&e.target.closest('a'))return;"
            + "var now=Date.now(),dbl=now-last<400&&Math.abs(e.clientX-lx)<30&&Math.abs(e.clientY-ly)<30;"
            + "last=dbl?0:now;lx=e.clientX;ly=e.clientY;if(!dbl)return;"
            + "var r=document.caretRangeFromPoint(e.clientX,e.clientY);if(!r||r.startContainer.nodeType!=3)return;"
            + "var s=r.startContainer.nodeValue,o=r.startOffset,re=/[\\p{L}\\p{M}\\p{N}\\u200c'’-]/u,a=o,b=o;"
            + "while(a>0&&re.test(s[a-1]))a--;while(b<s.length&&re.test(s[b]))b++;var w=s.substring(a,b);if(!w)return;"
            + "var p=r.startContainer.parentNode.innerText||s,i=p.indexOf(w),j=i+w.length;"
            + "var st=Math.max(p.lastIndexOf('.',i),p.lastIndexOf('!',i),p.lastIndexOf('?',i),p.lastIndexOf('؟',i))+1;"
            + "var en=['.','!','?','؟'].map(function(c){return p.indexOf(c,j)}).filter(function(x){return x>=0});"
            + "en=en.length?Math.min.apply(null,en)+1:p.length;"
            + "FP.word(w,i<0?'':p.substring(st,en).trim().substring(0,400));},true);})()";

    public final class Bridge {  // public: the web view calls it by reflection
        @JavascriptInterface
        public void word(String word, String sentence) {
            main.post(() -> {
                if (!isDestroyed()) WordLookup.show(ReaderActivity.this, word, sentence == null ? "" : sentence, bookTitle,
                        () -> WhoIs.show(ReaderActivity.this, word, bookTitle, AiApp.main(ReaderActivity.this), ReaderActivity.this::mentions));
            });
        }
    }

    // ---- highlights ----

    /** Marks text in the page, ignoring spaces and line breaks; CSS highlights when the web view has them. */
    private static final String MARK = "(function(list){var api=window.CSS&&CSS.highlights&&window.Highlight,sets={};"
            + "function map(){var w=document.createTreeWalker(document.body,NodeFilter.SHOW_TEXT,null),n,nodes=[],all='',at=[];"
            + "while(n=w.nextNode()){var pn=n.parentNode;if(pn&&/^(SCRIPT|STYLE)$/.test(pn.nodeName))continue;var s=n.nodeValue;"
            + "for(var i=0;i<s.length;i++){if(/\\s/.test(s[i]))continue;all+=s[i];at.push([nodes.length,i]);}nodes.push(n);}"
            + "return{all:all,at:at,nodes:nodes};}"
            + "function find(q){q=q.replace(/\\s+/g,'');if(!q)return null;var m=map(),k=m.all.indexOf(q);if(k<0)return null;"
            + "var a=m.at[k],b=m.at[k+q.length-1],r=document.createRange();"
            + "r.setStart(m.nodes[a[0]],a[1]);r.setEnd(m.nodes[b[0]],b[1]+1);return r;}"
            + "function wrap(r,c){var root=r.commonAncestorContainer;if(root.nodeType==3)root=root.parentNode;"
            + "var w=document.createTreeWalker(root,NodeFilter.SHOW_TEXT,null),n,ts=[];while(n=w.nextNode())if(r.intersectsNode(n))ts.push(n);"
            + "var sc=r.startContainer,so=r.startOffset,ec=r.endContainer,eo=r.endOffset;"
            + "ts.forEach(function(t){var s=t===sc?so:0,e=t===ec?eo:t.nodeValue.length;if(e<=s)return;var mid=t;"
            + "if(s>0){mid=t.splitText(s);e-=s;}if(e<mid.nodeValue.length)mid.splitText(e);"
            + "var m=document.createElement('mark');m.className='fp-'+c;mid.parentNode.insertBefore(m,mid);m.appendChild(mid);});}"
            + "if(api)['yellow','green','blue','pink'].forEach(function(c){CSS.highlights.delete('fp-'+c)});"
            + "list.forEach(function(h){var r=find(h.t);if(!r)return;if(api)(sets[h.c]=sets[h.c]||[]).push(r);else wrap(r,h.c);});"
            + "if(api)for(var c in sets)CSS.highlights.set('fp-'+c,new Highlight(...sets[c]));})";

    private void applyHighlights() {
        if (web == null) return;
        JSONArray list = new JSONArray();
        for (ReadingData.Highlight h : ReadingData.highlights(this, uri)) {
            if (h.part != index) continue;
            try {
                list.put(new JSONObject().put("t", h.text).put("c", h.color));
            } catch (org.json.JSONException ignored) {
            }
        }
        if (list.length() > 0) web.evaluateJavascript(MARK + "(" + list + ")", null);
    }

    private void highlight() {
        if (web == null) {
            L.toast(this, "Highlights work in EPUB and text books. In a PDF, use 🗒 Note.", Toast.LENGTH_LONG).show();
            return;
        }
        selection(sel -> {
            if (sel.isEmpty()) {
                L.toast(this, "Select text first: long-press a word, then drag.", Toast.LENGTH_LONG).show();
                return;
            }
            String text = sel.length() > 5000 ? sel.substring(0, 5000) : sel;
            String[] color = {prefs.getString("hl_color", "yellow")};
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(th.dp(20), th.dp(8), th.dp(20), 0);
            box.addView(th.segmented(new String[][]{{"yellow", "🟡 Yellow"}, {"green", "🟢 Green"},
                    {"blue", "🔵 Blue"}, {"pink", "🩷 Pink"}}, color[0], c -> color[0] = c));
            EditText note = new EditText(this);
            note.setHint(L.tr("Add a note (optional)"));
            note.setMinLines(2);
            box.addView(note, th.fullWidth(10));
            new AlertDialog.Builder(this).setTitle(L.tr("Highlight"))
                    .setMessage(text.length() > 200 ? text.substring(0, 200) + "…" : text)
                    .setView(box)
                    .setPositiveButton(L.tr("Save"), (d, w) -> {
                        prefs.edit().putString("hl_color", color[0]).apply();
                        ReadingData.addHighlight(this, uri, bookTitle, index, text, color[0],
                                note.getText().toString().trim());
                        web.evaluateJavascript("window.getSelection().removeAllRanges()", null);
                        applyHighlights();
                    })
                    .setNegativeButton(L.tr("Cancel"), null).show();
        });
    }

    // ---- read aloud ----

    /** Numbers the paragraphs and returns their text, and the first one on screen. */
    private static final String PARAS = "(function(){var q='p,h1,h2,h3,h4,h5,h6,li,blockquote,pre,dd,dt,td,figcaption,div';"
            + "var els=document.body.querySelectorAll(q),out=[],start=-1;"
            + "for(var i=0;i<els.length;i++){var e=els[i];if(e.querySelector(q))continue;var t=(e.innerText||'').trim();if(!t)continue;"
            + "e.setAttribute('data-fp',out.length);if(start<0&&e.getBoundingClientRect().bottom>4)start=out.length;out.push(t);}"
            + "if(!out.length){var b=(document.body.innerText||'').trim();if(b){document.body.setAttribute('data-fp',0);out.push(b);}}"
            + "return JSON.stringify({p:out,s:Math.max(0,start)});})()";

    private void startListening() {
        if (web == null) {
            L.toast(this, "Read aloud works in EPUB and text books.", Toast.LENGTH_LONG).show();
            return;
        }
        listening = true;
        listenBar.setVisibility(View.VISIBLE);
        playButton.setText("⏸");
        if (tts == null) {
            rate = Math.max(0, Math.min(RATES.length - 1, prefs.getInt("tts_rate", 1)));
            rateButton.setText(rateLabel());
            tts = new TextToSpeech(this, status -> main.post(() -> {
                ttsReady = status == TextToSpeech.SUCCESS;
                if (!ttsReady) {
                    L.toast(this, "No text-to-speech engine. Install one from the app store "
                            + "(Google Speech Services, or eSpeak NG / RHVoice for Persian).", Toast.LENGTH_LONG).show();
                    stopListening();
                    return;
                }
                tts.setSpeechRate(RATES[rate]);
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override
                    public void onStart(String id) {
                        int k = Integer.parseInt(id.split(":")[0]);
                        main.post(() -> saying(k));
                    }

                    @Override
                    public void onDone(String id) {
                        if (id.endsWith(":end")) main.post(() -> partFinished());
                    }

                    @Override
                    public void onError(String id) {
                        onDone(id);
                    }
                });
                if (listening) collectAndSpeak(true);
            }));
            return;
        }
        if (ttsReady) collectAndSpeak(true);
    }

    private void collectAndSpeak(boolean fromScreen) {
        if (!ttsReady) return;
        web.evaluateJavascript(PARAS, v -> {
            try {
                JSONObject o = new JSONObject(new JSONArray("[" + v + "]").getString(0));
                JSONArray p = o.getJSONArray("p");
                paras = new ArrayList<>();
                for (int i = 0; i < p.length(); i++) paras.add(p.getString(i));
                speakFrom(fromScreen ? o.optInt("s") : 0);
            } catch (Exception e) {
                paras = new ArrayList<>();
                partFinished();
            }
        });
    }

    private void speakFrom(int from) {
        if (tts == null || !ttsReady || paras.isEmpty()) return;
        listening = true;
        playButton.setText("⏸");
        sayAt = Math.max(0, Math.min(from, paras.size() - 1));
        StringBuilder sample = new StringBuilder();
        for (int i = sayAt; i < paras.size() && sample.length() < 1500; i++) sample.append(paras.get(i));
        Locale lang = ReadingData.persian(sample.toString()) ? new Locale("fa", "IR")
                : "fa".equals(Locale.getDefault().getLanguage()) ? Locale.US : Locale.getDefault();
        if (tts.isLanguageAvailable(lang) < TextToSpeech.LANG_AVAILABLE && "fa".equals(lang.getLanguage())) {
            L.toast(this, "No Persian voice yet: install one (e.g. eSpeak NG or RHVoice) and pick it in "
                    + "Android Settings › Text-to-speech.", Toast.LENGTH_LONG).show();
        }
        tts.setLanguage(lang);
        int max = Math.max(500, TextToSpeech.getMaxSpeechInputLength() - 100);
        boolean first = true;
        for (int k = sayAt; k < paras.size(); k++) {
            String t = paras.get(k);
            List<String> chunks = new ArrayList<>();
            while (t.length() > max) {  // split long paragraphs at a sentence or a space
                int cut = Math.max(t.lastIndexOf(". ", max), t.lastIndexOf(' ', max));
                if (cut < max / 2) cut = max;
                chunks.add(t.substring(0, cut + 1));
                t = t.substring(cut + 1);
            }
            chunks.add(t);
            for (int j = 0; j < chunks.size(); j++) {
                boolean last = k == paras.size() - 1 && j == chunks.size() - 1;
                tts.speak(chunks.get(j), first ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD, null,
                        k + ":" + j + (last ? ":end" : ""));
                first = false;
            }
        }
    }

    private void saying(int k) {
        sayAt = k;
        if (web != null) web.evaluateJavascript("(function(){var o=document.querySelector('.fp-say');"
                + "if(o)o.classList.remove('fp-say');var e=document.querySelector('[data-fp=\"" + k + "\"]');"
                + "if(e){e.classList.add('fp-say');e.scrollIntoView({block:'center',behavior:'smooth'});}})()", null);
    }

    /** The end of this part: go on to the next one, unless the sleep timer says stop. */
    private void partFinished() {
        if (!listening) return;
        if (stopAtPartEnd || index + 1 >= total) {
            stopListening();
            return;
        }
        go(index + 1);  // onPageFinished carries on reading
    }

    private void pauseListening() {
        listening = false;
        if (tts != null) tts.stop();
        playButton.setText("▶");
    }

    private void resumeListening() {
        if (paras.isEmpty()) collectAndSpeak(true);
        else speakFrom(sayAt);
    }

    private void stopListening() {
        listening = false;
        stopAtPartEnd = false;
        main.removeCallbacks(sleepStop);
        if (tts != null) tts.stop();
        if (listenBar != null) {
            listenBar.setVisibility(View.GONE);
            sleepButton.setText("⏲");
        }
        if (web != null) web.evaluateJavascript("(function(){var o=document.querySelector('.fp-say');"
                + "if(o)o.classList.remove('fp-say');})()", null);
    }

    private void sleepTimer() {
        String[] names = {"Off", "15 minutes", "30 minutes", "60 minutes", "End of this part"};
        int[] minutes = {0, 15, 30, 60, -1};
        List<Sheet.Item> items = new ArrayList<>();
        for (int n = 0; n < names.length; n++) {
            int w = n;
            items.add(new Sheet.Item(names[w], w == 0 ? "close" : w == 4 ? "book" : "moon", () -> {
                main.removeCallbacks(sleepStop);
                stopAtPartEnd = minutes[w] < 0;
                if (minutes[w] > 0) main.postDelayed(sleepStop, minutes[w] * 60_000L);
                sleepButton.setText(minutes[w] == 0 ? "⏲" : minutes[w] < 0 ? L.tr("⏲ part") : L.t("⏲ {0}m", minutes[w]));
            }));
        }
        Sheet.menu(this, "Stop reading after", items);
    }

    // ---- audiobook: keeps reading with the screen off ----

    private void audiobook() {
        if (web == null) {
            L.toast(this, "Audiobook works with EPUB and text books.", Toast.LENGTH_LONG).show();
            return;
        }
        stopListening();
        web.evaluateJavascript(PARAS, v -> {
            float where = 0;
            try {
                JSONObject o = new JSONObject(new JSONArray("[" + v + "]").getString(0));
                int n = o.getJSONArray("p").length();
                where = n == 0 ? 0 : o.optInt("s") / (float) n;
            } catch (Exception ignored) {
            }
            AudiobookService.start(this, uri, bookTitle, type, index, where);
            L.toast(this, "🎧 Playing in the background: lock the screen any time. Controls are in the notification.",
                    Toast.LENGTH_LONG).show();
        });
    }

    // ---- share the book ----

    /** A free (Gutenberg) book is shared as its link; any other book as the file itself. */
    private void handoff() {
        java.util.regex.Matcher g = java.util.regex.Pattern.compile("gutenberg-(\\d+)\\.epub").matcher(uri);
        Intent send = new Intent(Intent.ACTION_SEND);
        if (g.find()) {
            send.setType("text/plain").putExtra(Intent.EXTRA_TEXT,
                    bookTitle + "\nhttps://www.gutenberg.org/ebooks/" + g.group(1));
        } else if ("content".equals(Uri.parse(uri).getScheme())) {
            send.setType("pdf".equals(type) ? "application/pdf" : "epub".equals(type) ? "application/epub+zip" : "text/plain")
                    .putExtra(Intent.EXTRA_STREAM, Uri.parse(uri)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } else {
            L.toast(this, "This book can't be shared from here.", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            startActivity(Intent.createChooser(send, L.t("Share “{0}”", bookTitle)));
        } catch (RuntimeException e) {
            L.toast(this, L.t("Couldn't share: {0}", e.getMessage()), Toast.LENGTH_SHORT).show();
        }
    }

    // ---- search in this book ----

    private void searchSheet() {
        if (pdf != null) {
            L.toast(this, "Search works in EPUB and text books.", Toast.LENGTH_LONG).show();
            return;
        }
        Sheet s = Sheet.titled(this, "Search in this book");
        EditText q = new EditText(this);
        q.setHint(L.tr("Words to find"));
        q.setSingleLine(true);
        q.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        q.setTextColor(th.text);
        q.setHintTextColor(th.secondary);
        q.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        q.setBackground(th.surface(th.mono ? th.card : th.dark ? 0xFF2C2C2E : 0xFFFFFFFF, th.dp(10)));
        q.setPadding(th.dp(12), th.dp(10), th.dp(12), th.dp(10));
        if (findText != null) q.setText(findText);
        s.add(q, 0);
        LinearLayout results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        s.add(results, 12);
        q.setOnEditorActionListener((v, action, ev) -> {
            String words = q.getText().toString().trim();
            if (words.length() < 2) return true;
            results.removeAllViews();
            results.addView(th.caption("Searching…"));
            worker.execute(() -> {
                List<int[]> hits = new ArrayList<>();
                List<String> snippets = new ArrayList<>();
                String low = words.toLowerCase(Locale.ROOT);
                try (BookText book = new BookText(this, uri, type)) {
                    for (int p = 0; p < book.parts() && hits.size() < 200; p++) {
                        String text = String.join("\n", book.paragraphs(p));
                        String lower = text.toLowerCase(Locale.ROOT);
                        int k = 0;
                        for (int at = lower.indexOf(low); at >= 0 && hits.size() < 200; at = lower.indexOf(low, at + low.length())) {
                            hits.add(new int[]{p, k++});
                            int a = Math.max(0, at - 50), b = Math.min(text.length(), at + low.length() + 70);
                            snippets.add((a > 0 ? "…" : "") + text.substring(a, b).replace('\n', ' ') + (b < text.length() ? "…" : ""));
                        }
                    }
                } catch (Exception e) {
                    snippets.clear();
                }
                main.post(() -> {
                    if (isDestroyed()) return;
                    results.removeAllViews();
                    if (hits.isEmpty()) {
                        results.addView(th.caption(L.t("Nothing found for “{0}”.", words)));
                        return;
                    }
                    results.addView(th.caption(L.t(hits.size() == 1 ? "{0} match" : "{0} matches", hits.size())));
                    List<View> rows = new ArrayList<>();
                    for (int i = 0; i < hits.size() && i < 100; i++) {
                        int[] h = hits.get(i);
                        LinearLayout r = th.row(null, 0, snippets.get(i), total > 1 ? L.t("Part {0}", h[0] + 1) : null, null);
                        ((TextView) ((LinearLayout) r.getChildAt(0)).getChildAt(0)).setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
                        th.click(r, v2 -> {
                            s.dismiss();
                            findText = words;
                            findAt = h[1];
                            if (h[0] == index) showFound();
                            else go(h[0]);
                        });
                        rows.add(r);
                    }
                    results.addView(th.group(rows.toArray(new View[0])), th.fullWidth(8));
                });
            });
            return true;
        });
        s.show();
        q.requestFocus();
    }

    /** Marks the words found by Search and scrolls to the chosen one. */
    private void showFound() {
        String words = findText;
        int which = findAt;
        web.setFindListener((active, count, done) -> {
            if (!done) return;
            web.setFindListener(null);
            for (int i = 0; i < Math.min(which, count - 1); i++) web.findNext(true);
        });
        web.findAllAsync(words);
    }

    // ---- bookmarks ----

    /** The first words at the top of the screen, and the place 0..1000 in this part. */
    private void here(java.util.function.BiConsumer<Integer, String> then) {
        if (web == null) {
            int pos = pageScroll == null || pageBitmap == null ? 0 : 1000 * pageScroll.getScrollY() / Math.max(1, pageBitmap.getHeight());
            then.accept(pos, L.t("Page {0}", index + 1));
            return;
        }
        web.evaluateJavascript("(function(){var els=document.querySelectorAll('p,h1,h2,h3,h4,h5,h6,li,blockquote,div'),t='';"
                + "for(var i=0;i<els.length;i++){var e=els[i];if(e.querySelector('p,div,li'))continue;"
                + "if(e.getBoundingClientRect().bottom>8&&(e.innerText||'').trim()){t=e.innerText.trim();break;}}"
                + "return JSON.stringify({p:Math.round(1000*scrollY/Math.max(1,document.body.scrollHeight)),t:t.substring(0,140)});})()", v -> {
            int pos = 0;
            String text = "";
            try {
                JSONObject o = new JSONObject(new JSONArray("[" + v + "]").getString(0));
                pos = o.optInt("p");
                text = o.optString("t");
            } catch (Exception ignored) {
            }
            then.accept(pos, text);
        });
    }

    private void bookmarksSheet() {
        here((pos, text) -> {
            List<ReadingData.Bookmark> marks = ReadingData.bookmarks(this, uri);
            ReadingData.Bookmark atHere = null;
            for (ReadingData.Bookmark m : marks) if (m.part == index && Math.abs(m.pos - pos) < 25) atHere = m;
            List<Sheet.Item> items = new ArrayList<>();
            ReadingData.Bookmark found = atHere;
            if (found == null) {
                items.add(new Sheet.Item("Bookmark this page", "bookmark", () -> {
                    ReadingData.addBookmark(this, uri, bookTitle, index, pos, text);
                    L.toast(this, "Bookmarked", Toast.LENGTH_SHORT).show();
                }));
            } else {
                items.add(new Sheet.Item("Remove this bookmark", "trash", true, () -> {
                    ReadingData.removeBookmark(this, found.time);
                    L.toast(this, "Bookmark removed", Toast.LENGTH_SHORT).show();
                }));
            }
            for (ReadingData.Bookmark m : marks) {
                String where = pdf != null ? L.t("Page {0}", m.part + 1)
                        : total > 1 ? L.t("Part {0}", m.part + 1) + " · " + L.t("{0}%", m.pos / 10) : L.t("{0}%", m.pos / 10);
                String label = m.text.isEmpty() || pdf != null ? where : where + "  ·  " + (m.text.length() > 70 ? m.text.substring(0, 70) + "…" : m.text);
                items.add(new Sheet.Item(label, m == found ? "bookmark" : "book", () -> {
                    if (m.part == index && web != null) {
                        web.evaluateJavascript("window.scrollTo(0," + m.pos + "*document.body.scrollHeight/1000)", null);
                    } else {
                        go(m.part, m.pos);
                    }
                }));
            }
            Sheet.menu(this, marks.isEmpty() ? L.tr("Bookmarks") : L.t(marks.size() == 1 ? "{0} bookmark" : "{0} bookmarks", marks.size()), items);
        });
    }

    // ---- "Previously in this book": after a few days away, the AI reminds you, without spoilers ----

    private View recapBanner() {
        BooksActivity.Book b = null;
        for (BooksActivity.Book x : BooksActivity.library(this)) if (x.uri.equals(uri)) b = x;
        if (b == null || b.opened <= 0 || b.finished() || b.progress() < 0.03f) return null;
        long days = (System.currentTimeMillis() - b.opened) / 86_400_000L;
        if (days < 3) return null;
        int pct = Math.round(b.progress() * 100);
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(th.surface(th.mono ? th.card : Theme.alpha(th.accent, 0x1F), th.dp(12)));
        box.setPadding(th.dp(12), th.dp(8), th.dp(6), th.dp(8));
        box.addView(th.icon("sparkles", th.accent, 22));
        TextView t = th.text(L.t("Back after {0} days? Get a short recap from {1}, with no spoilers.", days, AiApp.name(this)),
                14, th.text, false);
        t.setPaddingRelative(th.dp(10), 0, th.dp(6), 0);
        box.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView go = th.text("Recap", 15, th.accent, true);
        go.setPadding(th.dp(10), th.dp(8), th.dp(10), th.dp(8));
        box.addView(go);
        View close = th.icon("close", th.secondary, 20);
        close.setContentDescription(L.tr("Close"));
        box.addView(close);
        th.click(close, v -> box.setVisibility(View.GONE));
        th.click(go, v -> {
            box.setVisibility(View.GONE);
            recap(pct, days);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(th.dp(10), 0, th.dp(10), th.dp(8));
        box.setLayoutParams(lp);
        return box;
    }

    private void recap(int pct, long days) {
        String lang = prefs.getBoolean("ai_persian", false) || L.fa ? "\n\nAnswer in Persian (فارسی)." : "";
        String ask = "I'm coming back to the book “" + bookTitle + "” after " + days + " days. I'm about " + pct
                + "% of the way through" + (total > 1 ? " (" + ("pdf".equals(type) ? "page " : "part ") + (index + 1) + " of " + total + ")" : "")
                + ". Without any spoilers beyond this point, remind me in a few short paragraphs what has happened so far "
                + "and who the main people are." + lang;
        if (web == null) {
            AiApp.ask(this, ask, null);
            return;
        }
        // the text just before where I stopped, so the AI knows the place
        web.evaluateJavascript(Passage.script(6000, 500), v -> {
            String text = "";
            try {
                text = new JSONArray("[" + v + "]").getString(0).trim();
            } catch (Exception ignored) {
            }
            AiApp.ask(this, text.isEmpty() ? ask : ask + "\n\nThis is the text where I stopped:\n---\n" + Passage.clean(text), null);
        });
    }

    // ---- remember the place ----

    private void savePosition(int scroll) {
        BooksActivity.savePosition(this, uri, index, total, scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        readSince = SystemClock.elapsedRealtime();
    }

    @Override
    protected void onPause() {
        ReadingData.addSeconds(this, (SystemClock.elapsedRealtime() - readSince) / 1000);
        if (web != null) {
            web.evaluateJavascript("Math.round(1000*scrollY/Math.max(1,document.body.scrollHeight))", v -> {
                try {
                    savePosition(Integer.parseInt(v.trim()));
                } catch (NumberFormatException e) {
                    savePosition(0);
                }
            });
        } else if (pageScroll != null && pageBitmap != null) {
            savePosition(1000 * pageScroll.getScrollY() / Math.max(1, pageBitmap.getHeight()));
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        worker.execute(() -> {  // after any page still being drawn
            try {
                if (pdf != null) pdf.close();
                if (fd != null) fd.close();
            } catch (IOException ignored) {
            }
        });
        worker.shutdown();
        try {
            if (zip != null) zip.close();
        } catch (IOException ignored) {
        }
        main.removeCallbacks(sleepStop);
        if (tts != null) tts.shutdown();
        if (web != null) web.destroy();
        super.onDestroy();
    }
}
