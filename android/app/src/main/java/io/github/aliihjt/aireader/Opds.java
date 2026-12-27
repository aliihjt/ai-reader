package io.github.aliihjt.aireader;

import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;
import org.xml.sax.helpers.DefaultHandler;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParserFactory;

/**
 * OPDS 1.x book catalogs (Calibre, Calibre-Web, Kavita, Komga, COPS…): reads the feeds and
 * talks to the server, with its user name and password when it has one.
 * Plain Java, no Android classes, so tests/test_opds.py can run it on a computer.
 */
final class Opds {
    private static final String ACQUIRE = "http://opds-spec.org/acquisition";
    private static final String IMAGE = "http://opds-spec.org/image";
    private static final int MAX_FEED = 8_000_000;

    private Opds() {
    }

    // ---- what a catalog contains ----

    /** A folder (open is set), or a book (file is set, or only other when no format can be read here). */
    static final class Entry {
        String title = "", author = "", about = "";
        /** A folder's feed. */
        String open = "";
        /** The book file, and its type: epub, pdf or txt. */
        String file = "", type = "";
        /** Formats this app can't read, such as MOBI, CBZ. */
        String other = "";
        String cover = "", thumb = "";

        boolean isBook() {
            return !file.isEmpty() || !other.isEmpty();
        }
    }

    static final class Feed {
        String title = "", next = "";
        /** The search address with {searchTerms} in it, or empty. */
        String search = "";
        /** Where the search address is described (OpenSearch), when it isn't in the feed itself. */
        String searchInfo = "";
        final List<Entry> entries = new ArrayList<>();
    }

    /** The server's answer is a web page or something else, not a catalog. */
    static final class NotACatalog extends IOException {
        NotACatalog() {
            super("not a book catalog");
        }
    }

    /** The server wants a user name and password, or refused these. */
    static final class LoginNeeded extends IOException {
        final boolean refused;

        LoginNeeded(boolean refused) {
            super("log-in needed");
            this.refused = refused;
        }
    }

    /** A password would cross the internet unencrypted. */
    static final class NotSafe extends IOException {
        NotSafe() {
            super("password over http");
        }
    }

    // ---- reading a feed ----

    static Feed parse(byte[] xml, String url) throws IOException {
        Reader r = new Reader(url);
        run(xml, r);
        if (!r.catalog) throw new NotACatalog();
        return r.feed;
    }

    /** The search address in an OpenSearch description, or empty. */
    static String searchTemplate(byte[] xml, String url) throws IOException {
        String[] found = {""};
        run(xml, new Quiet() {
            @Override
            public void startElement(String uri, String local, String q, Attributes a) {
                String type = low(a.getValue("type")), t = a.getValue("template");
                if (found[0].isEmpty() && "Url".equals(name(local, q)) && type.contains("atom+xml") && t != null) {
                    found[0] = resolve(url, t);
                }
            }
        });
        return found[0];
    }

    /** Fills in the words; the other OpenSearch fields are left out. */
    static String searchUrl(String template, String words) {
        String w;
        try {
            w = URLEncoder.encode(words, "UTF-8").replace("+", "%20");
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
        return template.replaceAll("\\{searchTerms\\??\\}", Matcher.quoteReplacement(w))
                .replaceAll("\\{start(Page|Index)\\??\\}", "1").replaceAll("\\{[^}]*\\}", "");
    }

    private static class Quiet extends DefaultHandler {
        @Override
        public InputSource resolveEntity(String publicId, String systemId) {
            return new InputSource(new StringReader(""));  // never fetch or open what a feed points to
        }

        @Override
        public void fatalError(org.xml.sax.SAXParseException e) throws SAXException {
            throw e;
        }
    }

    private static void run(byte[] xml, DefaultHandler h) throws IOException {
        try {
            SAXParserFactory f = SAXParserFactory.newInstance();
            f.setNamespaceAware(true);
            XMLReader x = f.newSAXParser().getXMLReader();
            x.setContentHandler(h);
            x.setEntityResolver(h);
            x.setErrorHandler(h);
            x.parse(new InputSource(new ByteArrayInputStream(xml)));
        } catch (SAXException | ParserConfigurationException e) {
            throw new NotACatalog();
        }
    }

    private static String name(String local, String q) {
        if (local != null && !local.isEmpty()) return local;
        return q.substring(q.indexOf(':') + 1);
    }

    private static final class Reader extends Quiet {
        final Feed feed = new Feed();
        boolean catalog;
        private String base;
        private Entry entry;
        private boolean inAuthor, root = true;
        private String field = "";  // the text element being read
        private int depth, fieldDepth;
        private boolean summary;
        private final StringBuilder text = new StringBuilder();

        Reader(String url) {
            base = url;
        }

        @Override
        public void startElement(String uri, String local, String q, Attributes a) {
            String n = name(local, q);
            depth++;
            if (root) {
                root = false;
                catalog = n.equals("feed") || n.equals("entry");
                String b = a.getValue("xml:base");
                if (b != null) base = resolve(base, b).isEmpty() ? base : resolve(base, b);
            }
            if (!catalog) return;
            if (!field.isEmpty()) {  // tags inside a description: a new line for each paragraph
                if (n.equals("p") || n.equals("br") || n.equals("div") || n.equals("li")) text.append('\n');
                return;
            }
            switch (n) {
                case "entry":
                    entry = new Entry();
                    break;
                case "author":
                    inAuthor = true;
                    break;
                case "link":
                    link(a);
                    break;
                case "title":
                case "name":
                case "summary":
                case "content":
                    field = n;
                    fieldDepth = depth;
                    text.setLength(0);
                    break;
                default:
            }
        }

        @Override
        public void characters(char[] c, int start, int length) {
            if (!field.isEmpty()) text.append(c, start, length);
        }

        @Override
        public void endElement(String uri, String local, String q) {
            String n = name(local, q);
            if (!field.isEmpty() && depth == fieldDepth) {
                String s = text.toString();
                if (field.equals("title")) {
                    if (entry != null) entry.title = oneLine(s);
                    else feed.title = oneLine(s);
                } else if (field.equals("name")) {
                    if (entry != null && inAuthor && !oneLine(s).isEmpty()) {
                        entry.author += (entry.author.isEmpty() ? "" : ", ") + oneLine(s);
                    }
                } else if (entry != null && (entry.about.isEmpty() || field.equals("summary") && !summary)) {
                    entry.about = plain(s);
                    summary = field.equals("summary");
                }
                field = "";
            } else if (field.isEmpty()) {
                if (n.equals("author")) inAuthor = false;
                if (n.equals("entry") && entry != null) {
                    if (entry.isBook()) entry.open = "";
                    if (entry.isBook() || !entry.open.isEmpty()) feed.entries.add(entry);
                    entry = null;
                    summary = false;
                }
            }
            depth--;
        }

        private void link(Attributes a) {
            String rel = low(a.getValue("rel")), type = low(a.getValue("type")), raw = a.getValue("href");
            if (raw == null) return;
            String href = resolve(base, raw);
            if (href.isEmpty()) return;
            boolean atom = type.contains("atom+xml");
            if (entry == null) {
                if (rel.equals("next")) feed.next = href;
                if (rel.equals("search")) {
                    if (raw.contains("{searchTerms")) feed.search = href;
                    else if (type.contains("opensearchdescription")) feed.searchInfo = href;
                }
                return;
            }
            if (rel.startsWith(IMAGE) || rel.startsWith("http://opds-spec.org/cover") || rel.startsWith("x-stanza-cover-image")) {
                if (rel.contains("thumbnail")) entry.thumb = href;
                else entry.cover = href;
            } else if (rel.startsWith(ACQUIRE)) {
                // buying and borrowing need the shop's own page
                if (atom || rel.endsWith("/buy") || rel.endsWith("/borrow") || rel.endsWith("/subscribe") || rel.endsWith("/sample")) return;
                String t = fileType(type, href);
                if (t.isEmpty()) {
                    String f = formatName(type, href);
                    if (!f.isEmpty() && !entry.other.contains(f)) entry.other += (entry.other.isEmpty() ? "" : ", ") + f;
                } else if (entry.file.isEmpty() || rank(t) < rank(entry.type)) {
                    entry.file = href;
                    entry.type = t;
                }
            } else if (atom && !rel.equals("self") && !rel.equals("related")
                    && (entry.open.isEmpty() || rel.equals("subsection"))) {
                entry.open = href;
            }
        }
    }

    private static int rank(String type) {
        return type.equals("epub") ? 0 : type.equals("pdf") ? 1 : 2;
    }

    /** epub, pdf or txt; empty when the app can't read it. */
    private static String fileType(String type, String href) {
        if (type.contains("epub")) return "epub";
        if (type.startsWith("application/pdf")) return "pdf";
        if (type.startsWith("text/plain")) return "txt";
        if (type.isEmpty() || type.contains("octet-stream")) {
            String e = extension(href);
            return e.equals("epub") || e.equals("pdf") || e.equals("txt") ? e : "";
        }
        return "";
    }

    private static String formatName(String type, String href) {
        String e = extension(href);
        if (e.isEmpty()) {
            e = type.replaceAll(";.*", "").replaceAll(".*/", "").replaceAll("^(x-|vnd\\.)+", "")
                    .replaceAll("\\+zip$", "").replace("comicbook", "cbz").replace("mobipocket-ebook", "mobi");
        }
        return e.length() > 12 ? "" : e.toUpperCase(Locale.ROOT);
    }

    private static String extension(String href) {
        String path = href.replaceAll("[?#].*", "");
        Matcher m = Pattern.compile("\\.([A-Za-z0-9]{2,5})$").matcher(path);
        return m.find() ? m.group(1).toLowerCase(Locale.ROOT) : "";
    }

    private static String low(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }

    private static String oneLine(String s) {
        return s.replaceAll("\\s+", " ").trim();
    }

    /** A description without its HTML tags. */
    static String plain(String s) {
        return s.replaceAll("(?i)<(br|/p|/div|/li)[^>]*>", "\n").replaceAll("<[^>]{0,2000}>", "")
                .replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
                .replace("&#39;", "'").replace("&amp;", "&")
                .replaceAll("[ \\t\\x0B\\f\\r]+", " ").replaceAll(" ?\\n[ \\n]*", "\n").trim();
    }

    /** A link in a feed as a full web address; empty when it isn't one. */
    static String resolve(String base, String href) {
        try {
            String h = href.trim().replace(" ", "%20");
            if (h.startsWith("?")) h = base.replaceAll("[?#].*", "") + h;  // Java's URL would lose the last part of the path
            URL u = new URL(new URL(base), h);
            return u.getProtocol().equals("http") || u.getProtocol().equals("https") ? u.toString() : "";
        } catch (MalformedURLException e) {
            return "";
        }
    }

    // ---- the address people type ----

    /** "192.168.1.5:8083/opds" → "http://…" at home, "https://…" elsewhere; null when it isn't an address. */
    static String address(String typed) {
        String s = typed.trim().replace(" ", "%20");
        if (s.regionMatches(true, 0, "opds://", 0, 7)) s = s.substring(7);
        boolean named = s.matches("(?i)https?://.*");
        try {
            URL u = new URL(named ? s : "http://" + s);
            String host = u.getHost();
            if (host.isEmpty() || !host.matches("[A-Za-z0-9._\\-]+|\\[[0-9A-Fa-f:.]+\\]")) return null;
            if (u.getUserInfo() != null) return null;  // the name and password have their own fields
            if (named) return u.toString();
            boolean ip = host.matches("[\\d.]+") || host.startsWith("[");
            boolean home = ip ? isHome(InetAddress.getByName(host))
                    : !host.contains(".") || host.matches("(?i).*\\.(local|lan|home|internal|home\\.arpa)");
            return home ? u.toString() : "https://" + s;
        } catch (IOException e) {
            return null;
        }
    }

    /** An address inside a home network (or Tailscale's), not on the internet. */
    static boolean isHome(InetAddress a) {
        byte[] b = a.getAddress();
        return a.isLoopbackAddress() || a.isSiteLocalAddress() || a.isLinkLocalAddress()
                || b.length == 4 && (b[0] & 0xFF) == 100 && (b[1] & 0xC0) == 64
                || b.length == 16 && (b[0] & 0xFE) == 0xFC;
    }

    // ---- talking to the server ----

    /** One server: its address, and a user name and password (or empty). The password only ever goes to this server. */
    static final class Server {
        final String url, user, password;
        private volatile boolean basic;

        Server(String url, String user, String password) {
            this.url = url;
            this.user = user == null ? "" : user;
            this.password = password == null ? "" : password;
        }

        /** The catalog at the server's address, or where servers usually keep it when that is a web page. */
        String find() throws IOException {
            IOException first;
            try {
                feed(url);
                return url;
            } catch (NotACatalog | FileMissing e) {
                first = e;
            }
            String base = url.replaceAll("[?#].*", "").replaceAll("/+$", "");
            for (String path : new String[]{"/opds", "/opds/v1.2/catalog", "/feed.php"}) {
                if (base.endsWith(path)) continue;
                try {
                    feed(base + path);
                    return base + path;
                } catch (NotACatalog | FileMissing ignored) {  // try the next one
                }
            }
            throw first instanceof FileMissing ? new NotACatalog() : first;
        }

        Feed feed(String address) throws IOException {
            String[] at = {address};
            byte[] b = bytes(at, MAX_FEED);
            return parse(b, at[0]);
        }

        Feed search(Feed f, String words) throws IOException {
            String t = f.search;
            if (t.isEmpty()) {
                String[] at = {f.searchInfo};
                t = searchTemplate(bytes(at, MAX_FEED), at[0]);
            }
            if (t.isEmpty()) throw new NotACatalog();
            return feed(searchUrl(t, words));
        }

        /** A small file (a feed or a cover). at[0] becomes the address after redirects. */
        byte[] bytes(String[] at, int max) throws IOException {
            HttpURLConnection c = open(at[0]);
            try (InputStream in = c.getInputStream()) {
                at[0] = c.getURL().toString();
                ByteArrayOutputStream all = new ByteArrayOutputStream();
                byte[] buf = new byte[16 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) {
                    all.write(buf, 0, n);
                    if (all.size() > max) throw new IOException("the answer is too big");
                }
                return all.toByteArray();
            } finally {
                c.disconnect();
            }
        }

        /** An opened connection with a good answer. Follows redirects itself, so the password can't go to another site. */
        HttpURLConnection open(String address) throws IOException {
            URL u = new URL(address);
            String digest = null;
            boolean tried = false;
            for (int hop = 0; hop < 10; hop++) {
                u = secured(u);
                boolean ours = !user.isEmpty() && sameServer(u, new URL(url));
                if (ours && u.getProtocol().equals("https") && digest == null) basic = true;
                String login = !ours ? null : digest != null ? digest : basic ? basicLogin() : null;
                if (login != null) checkSafe(u);
                HttpURLConnection c = connect(u);
                if (login != null) c.setRequestProperty("Authorization", login);
                int code = c.getResponseCode();
                if (code == 401) {
                    Map<String, String> d = digestChallenge(c);
                    c.disconnect();
                    if (!ours) throw new LoginNeeded(false);
                    if (d != null && (digest == null || "true".equalsIgnoreCase(d.get("stale")))) {
                        basic = false;
                        digest = digestLogin(d, "GET", u.getFile().isEmpty() ? "/" : u.getFile());
                        continue;
                    }
                    if (d != null || login != null || tried) throw new LoginNeeded(true);
                    tried = basic = true;
                    continue;
                }
                if (code >= 300 && code < 400 && c.getHeaderField("Location") != null) {
                    String to = resolve(u.toString(), c.getHeaderField("Location"));
                    c.disconnect();
                    if (to.isEmpty()) throw new IOException("redirect");
                    URL next = new URL(to);
                    if (u.getProtocol().equals("https") && !secured(next).getProtocol().equals("https")) throw new IOException("redirect");
                    u = next;
                    digest = null;  // it was made for the old address
                    continue;
                }
                if (code == 404 || code == 410) {
                    c.disconnect();
                    throw new FileMissing();
                }
                if (code != 200) {
                    c.disconnect();
                    throw new IOException("HTTP " + code);
                }
                if (ours && login == null && digest == null) {
                    // open to guests: ask again with the name, for that person's own books
                    c.disconnect();
                    basic = true;
                    continue;
                }
                return c;
            }
            throw new IOException("redirect");
        }

        private static HttpURLConnection connect(URL u) throws IOException {
            HttpURLConnection c = (HttpURLConnection) u.openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(15_000);
            c.setReadTimeout(30_000);
            c.setRequestProperty("User-Agent", "AIReader");
            c.setRequestProperty("Accept", "application/atom+xml, application/xml;q=0.9, */*;q=0.8");
            return c;
        }

        /** A server behind https sometimes writes http in its own links. */
        private URL secured(URL u) throws MalformedURLException {
            URL s = new URL(url);
            if (s.getProtocol().equals("https") && u.getProtocol().equals("http") && u.getHost().equalsIgnoreCase(s.getHost())) {
                return new URL("https", s.getHost(), s.getPort(), u.getFile());
            }
            return u;
        }

        private static void checkSafe(URL u) throws IOException {
            if (u.getProtocol().equals("http") && !isHome(InetAddress.getByName(u.getHost()))) throw new NotSafe();
        }

        private String basicLogin() {
            return "Basic " + Base64.getEncoder().encodeToString((user + ":" + password).getBytes(StandardCharsets.UTF_8));
        }

        private String digestLogin(Map<String, String> d, String method, String path) throws IOException {
            byte[] r = new byte[8];
            new SecureRandom().nextBytes(r);
            StringBuilder cnonce = new StringBuilder();
            for (byte b : r) cnonce.append(String.format(Locale.ROOT, "%02x", b));
            return digest(d, user, password, method, path, cnonce.toString());
        }
    }

    /** HTTP 404. */
    static final class FileMissing extends IOException {
        FileMissing() {
            super("not found on the server");
        }
    }

    static boolean sameServer(URL a, URL b) {
        int pa = a.getPort() < 0 ? a.getDefaultPort() : a.getPort(), pb = b.getPort() < 0 ? b.getDefaultPort() : b.getPort();
        return a.getProtocol().equals(b.getProtocol()) && a.getHost().equalsIgnoreCase(b.getHost()) && pa == pb;
    }

    /** The server's Digest question (Calibre's own server asks this way), or null. */
    private static Map<String, String> digestChallenge(HttpURLConnection c) {
        for (Map.Entry<String, List<String>> h : c.getHeaderFields().entrySet()) {
            if (!"WWW-Authenticate".equalsIgnoreCase(h.getKey())) continue;
            for (String v : h.getValue()) {
                Map<String, String> d = challenge(v);
                if (d != null) return d;
            }
        }
        return null;
    }

    static Map<String, String> challenge(String header) {
        Matcher at = Pattern.compile("(?i)(^|,)\\s*digest\\s").matcher(header);
        if (!at.find()) return null;
        Map<String, String> d = new HashMap<>();
        Matcher m = Pattern.compile("([A-Za-z]+)\\s*=\\s*(?:\"([^\"]*)\"|([^\\s,]+))").matcher(header.substring(at.end()));
        while (m.find()) d.put(m.group(1).toLowerCase(Locale.ROOT), m.group(2) != null ? m.group(2) : m.group(3));
        String alg = d.get("algorithm");
        if (d.get("nonce") == null || alg != null && !alg.equalsIgnoreCase("MD5") && !alg.equalsIgnoreCase("SHA-256")) return null;
        return d;
    }

    /** The Digest answer (RFC 7616). */
    static String digest(Map<String, String> d, String user, String password, String method, String path, String cnonce) throws IOException {
        String alg = d.get("algorithm") == null ? "MD5" : d.get("algorithm").toUpperCase(Locale.ROOT);
        String realm = d.get("realm") == null ? "" : d.get("realm"), nonce = d.get("nonce"), nc = "00000001";
        boolean qop = d.get("qop") != null && java.util.Arrays.asList(d.get("qop").split("\\s*,\\s*")).contains("auth");
        String a1 = hash(alg, user + ":" + realm + ":" + password), a2 = hash(alg, method + ":" + path);
        String answer = hash(alg, a1 + ":" + nonce + (qop ? ":" + nc + ":" + cnonce + ":auth:" : ":") + a2);
        String q = "\"";
        return "Digest username=" + q + user.replace("\\", "\\\\").replace(q, "\\\"") + q + ", realm=" + q + realm + q
                + ", nonce=" + q + nonce + q + ", uri=" + q + path + q + ", response=" + q + answer + q + ", algorithm=" + alg
                + (qop ? ", qop=auth, nc=" + nc + ", cnonce=" + q + cnonce + q : "")
                + (d.get("opaque") == null ? "" : ", opaque=" + q + d.get("opaque") + q);
    }

    private static String hash(String alg, String s) throws IOException {
        try {
            StringBuilder out = new StringBuilder();
            for (byte b : MessageDigest.getInstance(alg).digest(s.getBytes(StandardCharsets.UTF_8))) {
                out.append(String.format(Locale.ROOT, "%02x", b));
            }
            return out.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    /** A short name for the file of a book, the same every time (the address may hold a secret key). */
    static String fileName(String url, String type) throws IOException {
        return "catalog-" + hash("SHA-256", url).substring(0, 16) + "." + type;
    }

    /** True when a downloaded file starts like a book of this type (a log-in page doesn't). */
    static boolean looksRight(byte[] start, int n, String type) {
        String s = new String(start, 0, Math.min(n, 1024), StandardCharsets.ISO_8859_1);
        if (type.equals("epub")) return s.startsWith("PK");
        if (type.equals("pdf")) return s.contains("%PDF");
        return !s.trim().toLowerCase(Locale.ROOT).matches("(?s)<(!doctype html|html).*");
    }
}
