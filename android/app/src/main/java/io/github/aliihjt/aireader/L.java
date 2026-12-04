package io.github.aliihjt.aireader;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

/**
 * The interface language (Settings › Language): English or Persian (فارسی).
 * English text is the key; i18n/fa.json (shared with the iPhone web app) gives the Persian.
 * Sentences with numbers or names are templates: L.t("{0} minutes a day", 20).
 */
final class L {
    static final String PREF = "lang";
    static final Locale FA = new Locale("fa", "IR");

    static boolean fa;
    private static String loaded;
    private static final Map<String, String> WORDS = new HashMap<>();
    private static Typeface regular, bold;

    private L() {
    }

    /** "auto", "en" or "fa"; auto follows the device language. */
    static String choice(Context c) {
        return c.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).getString(PREF, "auto");
    }

    static void init(Context c) {
        String l = choice(c);
        boolean f = "fa".equals(l) || !"en".equals(l) && "fa".equals(Locale.getDefault().getLanguage());
        if (String.valueOf(f).equals(loaded)) return;
        loaded = String.valueOf(f);
        fa = f;
        WORDS.clear();
        if (!fa) return;
        try (InputStream in = c.getAssets().open("fa.json")) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            JSONObject o = new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
            for (Iterator<String> k = o.keys(); k.hasNext(); ) {
                String key = k.next();
                WORDS.put(key, o.getString(key));
            }
            regular = Typeface.createFromAsset(c.getAssets(), "fonts/Vazirmatn-Regular.ttf");
            bold = Typeface.createFromAsset(c.getAssets(), "fonts/Vazirmatn-Bold.ttf");
        } catch (Exception e) {
            fa = false;  // no word list: stay in English rather than half-translate
        }
    }

    /** A context whose layout runs right-to-left in Persian (dialogs and sheets included). */
    static Context wrap(Context base) {
        init(base);
        Configuration conf = new Configuration(base.getResources().getConfiguration());
        conf.setLocale(fa ? FA : Locale.ENGLISH);
        conf.setLayoutDirection(fa ? FA : Locale.ENGLISH);
        return base.createConfigurationContext(conf);
    }

    /** Fixed text in the interface language. */
    static String tr(CharSequence s) {
        if (s == null) return null;
        String k = s.toString();
        if (!fa) return k;
        String v = WORDS.get(k);
        return v == null ? k : v;
    }

    /** A template: {0}, {1}… are replaced by the arguments (numbers in Persian digits). */
    static String t(String s, Object... args) {
        String out = tr(s);
        for (int i = 0; i < args.length; i++) out = out.replace("{" + i + "}", num(args[i]));
        return out;
    }

    static String num(Object o) {
        if (o instanceof Number) return NumberFormat.getInstance(fa ? FA : Locale.ENGLISH).format(o);
        return String.valueOf(o);
    }

    /** Locale for dates and numbers on screen. */
    static Locale locale() {
        return fa ? FA : Locale.getDefault();
    }

    /** The interface font: Vazirmatn in Persian, the system font otherwise. */
    static Typeface font(boolean heavy, String family) {
        if (fa && regular != null) return heavy ? bold : regular;
        return Typeface.create(family, heavy && "sans-serif".equals(family) ? Typeface.BOLD : Typeface.NORMAL);
    }

    static Toast toast(Context c, CharSequence text, int length) {
        return Toast.makeText(c, tr(text), length);
    }
}
