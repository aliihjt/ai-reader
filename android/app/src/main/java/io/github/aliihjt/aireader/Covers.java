package io.github.aliihjt.aireader;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.util.Xml;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.xmlpull.v1.XmlPullParser;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Book covers, like Apple Books: the EPUB's own cover picture or the PDF's first
 * page (made once, kept as a small JPEG in the app's files), else a designed
 * cover in the book's own colour with its title and author. Always 2:3.
 */
final class Covers {
    private Covers() {
    }

    private static final ExecutorService WORK = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final android.util.LruCache<String, Bitmap> MEMORY = new android.util.LruCache<String, Bitmap>(12 * 1024 * 1024) {
        @Override
        protected int sizeOf(String k, Bitmap b) {
            return b.getByteCount();
        }
    };
    private static final java.util.Set<String> NONE = java.util.Collections.synchronizedSet(new java.util.HashSet<>());

    /** Keeps a 2:3 shape whatever width it is given. */
    static final class Cover extends FrameLayout {
        TextView title;
        float titleSize;  // in sp, when every word fits the width

        Cover(Context c) {
            super(c);
        }

        @Override
        protected void onMeasure(int w, int h) {
            int width = MeasureSpec.getSize(w);
            if (title != null) {  // a long word gets smaller letters instead of being split over two lines
                View words = (View) title.getParent();
                float room = width - words.getPaddingLeft() - words.getPaddingRight() - 1, longest = 0;
                title.setTextSize(titleSize);
                for (String word : title.getText().toString().split("\\s+")) longest = Math.max(longest, title.getPaint().measureText(word));
                if (room > 0 && longest > room) title.setTextSize(titleSize * Math.max(0.6f, room / longest));
            }
            super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(Math.round(width * 1.5f), MeasureSpec.EXACTLY));
        }
    }

    private static final int[][] HUES = {{250, 52}, {214, 60}, {12, 58}, {154, 38}, {334, 50}, {32, 66}, {192, 52}, {282, 42}, {0, 0}};

    private static int hsl(float h, float s, float l) {
        float c = (1 - Math.abs(2 * l - 1)) * s, x = c * (1 - Math.abs((h / 60f) % 2 - 1)), m = l - c / 2;
        float r, g, b;
        if (h < 60) { r = c; g = x; b = 0; } else if (h < 120) { r = x; g = c; b = 0; } else if (h < 180) { r = 0; g = c; b = x; }
        else if (h < 240) { r = 0; g = x; b = c; } else if (h < 300) { r = x; g = 0; b = c; } else { r = c; g = 0; b = x; }
        return Color.rgb(Math.round((r + m) * 255), Math.round((g + m) * 255), Math.round((b + m) * 255));
    }

    /** The cover of a book, any width (the height follows). */
    static View of(Context c, Theme th, BooksActivity.Book b, boolean small) {
        Cover box = new Cover(c);
        float radius = th.dp(small ? 3 : 4);
        box.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius);
            }
        });
        box.setClipToOutline(true);
        if (!th.mono) box.setElevation(th.dp(small ? 2 : 5));

        int[] hue = HUES[Math.abs((b.uri + b.title).hashCode()) % HUES.length];
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{
                hsl(hue[0], hue[1] / 100f, 0.50f), hsl((hue[0] + 24) % 360, hue[1] / 100f, 0.27f)});
        if (th.mono) {
            g = Theme.round(th.card, radius);
            g.setStroke(Math.max(1, th.dp(1.25f)), th.outline);
        }
        box.setBackground(g);
        if (!small) {
            LinearLayout words = new LinearLayout(c);
            words.setOrientation(LinearLayout.VERTICAL);
            words.setPadding(th.dp(14), th.dp(18), th.dp(12), th.dp(12));
            View rule = new View(c);
            rule.setBackgroundColor(th.mono ? th.text : 0x8CFFFFFF);
            words.addView(rule, new LinearLayout.LayoutParams(th.dp(22), Math.max(1, th.dp(1.5f))));
            TextView title = new TextView(c);
            title.setText(b.title);
            title.setTextColor(th.mono ? th.text : Color.WHITE);
            title.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
            title.setTextSize(15 * Ui.scale);
            title.setMaxLines(6);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            title.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
            title.setLineSpacing(0, 1.05f);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, 0, 1f);
            tlp.topMargin = th.dp(12);
            words.addView(title, tlp);
            box.title = title;
            box.titleSize = 15 * Ui.scale;
            String by = b.author.isEmpty() ? ("pdf".equals(b.type) ? "PDF" : "txt".equals(b.type) ? "TEXT" : "") : b.author;
            TextView author = th.text(by.toUpperCase(java.util.Locale.ROOT), 9.5f, th.mono ? th.text : 0xD0FFFFFF, true);
            author.setLetterSpacing(0.08f);
            author.setSingleLine(true);
            author.setEllipsize(android.text.TextUtils.TruncateAt.END);
            words.addView(author);
            box.addView(words, new FrameLayout.LayoutParams(-1, -1));
        }
        // the spine: a soft shadow and highlight on the left edge
        View spine = new View(c);
        spine.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0x33000000, 0x1FFFFFFF, 0x0F000000, 0x00000000}));
        box.addView(spine, new FrameLayout.LayoutParams(th.dp(small ? 4 : 12), -1, Gravity.START));

        if (!"txt".equals(b.type)) {
            ImageView pic = new ImageView(c);
            pic.setScaleType(ImageView.ScaleType.CENTER_CROP);
            box.addView(pic, box.getChildCount() - 1, new FrameLayout.LayoutParams(-1, -1));
            load(c, b, pic, th.mono);
        }
        return box;
    }

    private static String key(String uri) {
        return Integer.toHexString(uri.hashCode()) + "-" + Integer.toHexString(uri.length());
    }

    private static void load(Context c, BooksActivity.Book b, ImageView into, boolean mono) {
        String k = key(b.uri);
        Bitmap mem = MEMORY.get(k);
        if (mem != null) {
            show(into, mem, mono);
            return;
        }
        if (NONE.contains(k)) return;
        Context app = c.getApplicationContext();
        WORK.execute(() -> {
            Bitmap bmp = null;
            File f = new File(app.getFilesDir(), "covers/" + k + ".jpg");
            try {
                if (!f.exists()) make(app, b, f);
                if (f.exists()) bmp = BitmapFactory.decodeFile(f.getPath());
            } catch (Exception | OutOfMemoryError ignored) {  // moved, deleted or broken: the designed cover stays
            }
            if (bmp == null) {
                NONE.add(k);
                return;
            }
            MEMORY.put(k, bmp);
            Bitmap done = bmp;
            MAIN.post(() -> show(into, done, mono));
        });
    }

    private static void show(ImageView into, Bitmap bmp, boolean mono) {
        into.setImageBitmap(bmp);
        if (mono) {  // a black & white screen: grey covers, no colour
            android.graphics.ColorMatrix m = new android.graphics.ColorMatrix();
            m.setSaturation(0);
            into.setColorFilter(new android.graphics.ColorMatrixColorFilter(m));
        }
        into.setAlpha(0f);
        into.animate().alpha(1f).setDuration(180).start();
    }

    private static void make(Context c, BooksActivity.Book b, File out) throws Exception {
        Bitmap bmp = "pdf".equals(b.type) ? pdfPage(c, b.uri) : epubCover(c, b.uri);
        if (bmp == null) return;
        File dir = out.getParentFile();
        if (dir != null) dir.mkdirs();
        try (OutputStream o = new FileOutputStream(out)) {
            bmp.compress(Bitmap.CompressFormat.JPEG, 85, o);
        }
        bmp.recycle();
    }

    private static Bitmap pdfPage(Context c, String uri) throws Exception {
        try (ParcelFileDescriptor fd = c.getContentResolver().openFileDescriptor(Uri.parse(uri), "r");
             PdfRenderer r = new PdfRenderer(fd)) {
            PdfRenderer.Page p = r.openPage(0);
            int w = 360, h = Math.min(900, Math.round(w * (float) p.getHeight() / p.getWidth()));
            Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            bmp.eraseColor(Color.WHITE);
            p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            p.close();
            return bmp;
        }
    }

    /** The EPUB's cover picture: EPUB 3 "cover-image", EPUB 2 <meta name="cover">, or an image called cover. */
    private static Bitmap epubCover(Context c, String uri) throws Exception {
        Map<String, byte[]> small = new HashMap<>();  // container.xml and the .opf
        Map<String, byte[]> pictures = new HashMap<>();
        try (InputStream in = c.getContentResolver().openInputStream(Uri.parse(uri));
             ZipInputStream zip = new ZipInputStream(in)) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                String n = e.getName(), lower = n.toLowerCase(java.util.Locale.ROOT);
                boolean text = n.equals("META-INF/container.xml") || lower.endsWith(".opf");
                boolean pic = lower.matches(".*\\.(jpe?g|png|gif|webp)$");
                if (!text && !pic) continue;
                byte[] data = readAll(zip, pic ? 8_000_000 : 1_000_000);
                if (text) small.put(n, data);
                else pictures.put(n, data);
            }
        }
        String opf = attr(small.get("META-INF/container.xml"), "rootfile", "full-path");
        if (opf == null || !small.containsKey(opf)) return null;
        String base = opf.contains("/") ? opf.substring(0, opf.lastIndexOf('/') + 1) : "";
        XmlPullParser x = Xml.newPullParser();
        x.setInput(new java.io.ByteArrayInputStream(small.get(opf)), null);
        Map<String, String> hrefs = new HashMap<>();
        String coverId = null, coverHref = null, guess = null;
        for (int ev = x.getEventType(); ev != XmlPullParser.END_DOCUMENT; ev = x.next()) {
            if (ev != XmlPullParser.START_TAG) continue;
            String tag = x.getName().replaceAll(".*:", "");
            if (tag.equals("meta") && "cover".equals(x.getAttributeValue(null, "name"))) coverId = x.getAttributeValue(null, "content");
            if (!tag.equals("item")) continue;
            String id = x.getAttributeValue(null, "id"), href = x.getAttributeValue(null, "href");
            String props = String.valueOf(x.getAttributeValue(null, "properties")), type = String.valueOf(x.getAttributeValue(null, "media-type"));
            if (href == null) continue;
            hrefs.put(id, href);
            if (props.contains("cover-image")) coverHref = href;
            if (guess == null && type.startsWith("image/") && (String.valueOf(id) + href).toLowerCase(java.util.Locale.ROOT).contains("cover")) guess = href;
        }
        if (coverHref == null && coverId != null) coverHref = hrefs.get(coverId);
        if (coverHref == null) coverHref = guess;
        if (coverHref == null) return null;
        byte[] data = pictures.get(normalise(base + URLDecoder.decode(coverHref, "UTF-8")));
        if (data == null) return null;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, o);
        o.inSampleSize = 1;
        while (o.outWidth / (o.inSampleSize * 2) >= 360) o.inSampleSize *= 2;
        o.inJustDecodeBounds = false;
        Bitmap full = BitmapFactory.decodeByteArray(data, 0, data.length, o);
        if (full == null) return null;
        int w = Math.min(360, full.getWidth()), h = Math.round(w * (float) full.getHeight() / full.getWidth());
        Bitmap scaled = Bitmap.createScaledBitmap(full, w, Math.min(h, 900), true);
        if (scaled != full) full.recycle();
        return scaled;
    }

    private static String attr(byte[] xml, String tag, String name) throws Exception {
        if (xml == null) return null;
        XmlPullParser x = Xml.newPullParser();
        x.setInput(new java.io.ByteArrayInputStream(xml), null);
        for (int ev = x.getEventType(); ev != XmlPullParser.END_DOCUMENT; ev = x.next()) {
            if (ev == XmlPullParser.START_TAG && x.getName().endsWith(tag)) return x.getAttributeValue(null, name);
        }
        return null;
    }

    private static byte[] readAll(InputStream in, int max) throws java.io.IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[32 * 1024];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
            if (out.size() > max) break;
        }
        return out.toByteArray();
    }

    private static String normalise(String path) {
        java.util.List<String> parts = new java.util.ArrayList<>();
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

    /** Forget a removed book's cover. */
    static void forget(Context c, String uri) {
        String k = key(uri);
        MEMORY.remove(k);
        NONE.remove(k);
        new File(c.getFilesDir(), "covers/" + k + ".jpg").delete();
    }
}
