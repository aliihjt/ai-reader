package io.github.aliihjt.aireader;

import android.content.Context;
import android.net.Uri;
import android.text.Html;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Save a web article as a book: downloads the page, keeps the title, headings and paragraphs
 * (no menus, ads or scripts) and saves them as a text book in the Library.
 */
final class Article {
    static final int MAX = 5 * 1024 * 1024;
    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.DOTALL;
    private static final Pattern LINK = Pattern.compile("https?://\\S+", Pattern.CASE_INSENSITIVE);

    final String title, url;
    final List<String> paragraphs;

    private Article(String title, String url, List<String> paragraphs) {
        this.title = title;
        this.url = url;
        this.paragraphs = paragraphs;
    }

    /** The first web address in some shared or pasted text, or null. */
    static String link(CharSequence text) {
        if (text == null) return null;
        Matcher m = LINK.matcher(text);
        return m.find() ? m.group().replaceAll("[)\\]}>,.;:!?'\"]+$", "") : null;
    }

    /** Downloads and cleans a page (call off the main thread). */
    static Article fetch(String address) throws IOException {
        String url = address;
        HttpURLConnection con = null;
        for (int hop = 0; hop < 6; hop++) {
            con = (HttpURLConnection) new URL(url).openConnection();
            con.setInstanceFollowRedirects(false);
            con.setConnectTimeout(20_000);
            con.setReadTimeout(30_000);
            con.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) AIReader");
            con.setRequestProperty("Accept", "text/html,application/xhtml+xml,text/plain");
            int code = con.getResponseCode();
            if (code < 300 || code >= 400) break;
            String to = con.getHeaderField("Location");
            con.disconnect();
            if (to == null) throw new IOException("redirect");
            url = new URL(new URL(url), to).toString();
            if (!url.startsWith("http")) throw new IOException("redirect");
        }
        if (con.getResponseCode() >= 400) throw new IOException(con.getResponseCode() + " " + con.getResponseMessage());
        String type = con.getContentType() == null ? "" : con.getContentType().toLowerCase(Locale.ROOT);
        if (!type.isEmpty() && !type.contains("html") && !type.startsWith("text/")) throw new IOException("not a web page");
        byte[] data;
        try (InputStream in = con.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            for (int n; (n = in.read(buf)) > 0; ) {
                out.write(buf, 0, n);
                if (out.size() > MAX) throw new IOException("too big");
            }
            data = out.toByteArray();
        } finally {
            con.disconnect();
        }
        String html = new String(data, charset(type, data));
        if (type.startsWith("text/plain")) return plain(html, url);
        return parse(html, url);
    }

    /** The page's charset: from the header, else from a <meta> tag, else UTF-8. */
    private static Charset charset(String type, byte[] data) {
        Matcher m = Pattern.compile("charset=[\"']?([\\w-]+)", Pattern.CASE_INSENSITIVE).matcher(type);
        if (!m.find()) {
            m = Pattern.compile("<meta[^>]+charset=[\"']?([\\w-]+)", Pattern.CASE_INSENSITIVE)
                    .matcher(new String(data, 0, Math.min(data.length, 4096), StandardCharsets.ISO_8859_1));
            if (!m.find()) return StandardCharsets.UTF_8;
        }
        try {
            return Charset.forName(m.group(1));
        } catch (Exception e) {
            return StandardCharsets.UTF_8;
        }
    }

    private static Article plain(String text, String url) {
        List<String> ps = new ArrayList<>();
        for (String p : text.split("\\r?\\n\\s*\\n")) if (!p.trim().isEmpty()) ps.add(p.trim());
        String title = ps.isEmpty() ? host(url) : ps.get(0);
        return new Article(title.length() > 120 ? title.substring(0, 120) : title, url, ps);
    }

    /** Title + the article's headings, paragraphs, list items and quotes, in order. */
    static Article parse(String html, String url) {
        String title = meta(html, "og:title");
        if (title == null) {
            Matcher t = Pattern.compile("<title[^>]*>(.*?)</title>", FLAGS).matcher(html);
            title = t.find() ? text(t.group(1)) : "";
        }
        if (title.isEmpty()) title = host(url);
        String body = html.replaceAll("(?is)<!--.*?-->", " ")
                .replaceAll("(?is)<(script|style|noscript|svg|nav|header|footer|aside|form|button|iframe|template|figure)\\b.*?</\\1\\s*>", " ");
        String region = largest(body, "article");
        if (region == null) region = largest(body, "main");
        if (region == null) {
            Matcher b = Pattern.compile("<body[^>]*>(.*)</body>", FLAGS).matcher(body);
            region = b.find() ? b.group(1) : body;
        }
        List<String> ps = new ArrayList<>();
        Matcher m = Pattern.compile("<(h[1-4]|p|li|blockquote|pre)\\b[^>]*>(.*?)</\\1\\s*>", FLAGS).matcher(region);
        int chars = 0;
        while (m.find()) {
            String p = text(m.group(2));
            if (p.isEmpty() || (ps.isEmpty() && p.equals(title))) continue;
            ps.add(p);
            chars += p.length();
        }
        if (chars < 200) {  // few <p> tags: maybe the text is in plain lines instead
            List<String> lines = new ArrayList<>();
            int all = 0;
            for (String line : Html.fromHtml(region, Html.FROM_HTML_MODE_LEGACY).toString().split("\\n")) {
                String p = line.replace('\uFFFC', ' ').replaceAll("\\s+", " ").trim();
                if (p.length() > 1) {
                    lines.add(p);
                    all += p.length();
                }
            }
            if (all > 2 * chars) return new Article(title, url, lines);
        }
        return new Article(title, url, ps);
    }

    private static String meta(String html, String property) {
        Matcher m = Pattern.compile("<meta[^>]+property=[\"']" + Pattern.quote(property) + "[\"'][^>]*content=[\"']([^\"']+)", FLAGS)
                .matcher(html);
        return m.find() ? text(m.group(1)) : null;
    }

    /** The longest <tag>…</tag> block (pages often have several <article>s), or null. */
    private static String largest(String html, String tag) {
        Matcher m = Pattern.compile("<" + tag + "\\b[^>]*>(.*?)</" + tag + "\\s*>", FLAGS).matcher(html);
        String best = null;
        while (m.find()) if (best == null || m.group(1).length() > best.length()) best = m.group(1);
        return best;
    }

    private static String text(String html) {
        return Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY).toString().replace('\uFFFC', ' ').replaceAll("\\s+", " ").trim();
    }

    private static String host(String url) {
        String h = Uri.parse(url).getHost();
        return h == null ? url : h.replaceFirst("^www\\.", "");
    }

    /** Saves it as a text book and adds it to the Library; returns its uri. */
    String save(Context c) throws IOException {
        File dir = new File(c.getFilesDir(), "books");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("no space");
        File f = new File(dir, "article-" + System.currentTimeMillis() + ".txt");
        StringBuilder sb = new StringBuilder(title).append("\n\n").append(url).append("\n\n");
        for (String p : paragraphs) sb.append(p).append("\n\n");
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(sb.toString().getBytes(StandardCharsets.UTF_8));
        }
        String uri = Uri.fromFile(f).toString();
        BooksActivity.addBook(c, uri, title, "txt", host(url));
        return uri;
    }
}
