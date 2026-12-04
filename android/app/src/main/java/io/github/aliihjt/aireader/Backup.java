package io.github.aliihjt.aireader;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;

/**
 * Back up and restore highlights, words, notes and reading time as one JSON file:
 * the same file as the iPhone web app's, so it also moves your data between devices.
 * Restoring adds to what is already here (nothing is deleted).
 */
final class Backup {
    static final int SAVE = 7301, OPEN = 7302;
    /** key in the file → key in this app's settings */
    static final String[][] KEYS = {{"highlights", "highlights"}, {"words", "vocab"}, {"notes", "notes"}, {"bookmarks", "bookmarks"}};

    private Backup() {
    }

    static void save(Activity a) {
        a.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/json").putExtra(Intent.EXTRA_TITLE, "ai-reader-backup.json"), SAVE);
    }

    static void open(Activity a) {
        a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*"), OPEN);
    }

    /** Call from onActivityResult; true when it was a backup request. */
    static boolean result(Activity a, int request, int code, Intent data) {
        if (request != SAVE && request != OPEN) return false;
        if (code != Activity.RESULT_OK || data == null || data.getData() == null) return true;
        Uri uri = data.getData();
        try {
            if (request == SAVE) {
                try (OutputStream out = a.getContentResolver().openOutputStream(uri, "wt")) {
                    if (out == null) throw new IOException("can't write there");
                    out.write(export(a).toString().getBytes(StandardCharsets.UTF_8));
                }
                toast(a, "Backed up. Keep the file somewhere safe (or send it to your other device).");
            } else {
                ByteArrayOutputStream buf = new ByteArrayOutputStream();
                try (InputStream in = a.getContentResolver().openInputStream(uri)) {
                    if (in == null) throw new IOException("can't read the file");
                    byte[] b = new byte[64 * 1024];
                    int n;
                    while ((n = in.read(b)) > 0) {
                        buf.write(b, 0, n);
                        if (buf.size() > 50_000_000) throw new IOException("the file is too big");
                    }
                }
                int added = restore(a, new JSONObject(buf.toString("UTF-8")));
                toast(a, L.t(added == 1 ? "Restored: {0} item added" : "Restored: {0} items added", added));
            }
        } catch (IOException | JSONException | RuntimeException e) {
            toast(a, L.t(request == SAVE ? "Couldn't back up: {0}" : "Couldn't restore: {0}", L.tr(e.getMessage())));
        }
        return true;
    }

    private static void toast(Context c, String s) {
        L.toast(c, s, Toast.LENGTH_LONG).show();
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE);
    }

    private static JSONArray arr(SharedPreferences p, String key) {
        try {
            return new JSONArray(p.getString(key, "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    static JSONObject export(Context c) throws JSONException {
        SharedPreferences p = prefs(c);
        JSONObject o = new JSONObject().put("app", "ai-reader").put("v", 1);
        for (String[] k : KEYS) o.put(k[0], arr(p, k[1]));
        o.put("minutes", new JSONObject(p.getString(ReadingData.MINUTES, "{}")));
        o.put("goal", ReadingData.goal(c));
        return o;
    }

    /** Adds the backup's items that aren't here yet; returns how many were added. */
    static int restore(Context c, JSONObject data) throws JSONException {
        if (!"ai-reader".equals(data.optString("app"))) throw new JSONException("this is not an AI Reader backup");
        SharedPreferences p = prefs(c);
        SharedPreferences.Editor e = p.edit();
        int added = 0;
        for (String[] k : KEYS) {
            JSONArray have = arr(p, k[1]), incoming = data.optJSONArray(k[0]);
            if (incoming == null) continue;
            Set<String> seen = new HashSet<>();
            for (int i = 0; i < have.length(); i++) seen.add(id(k[0], have.optJSONObject(i)));
            for (int i = 0; i < incoming.length(); i++) {
                JSONObject o = incoming.optJSONObject(i);
                if (o == null || !seen.add(id(k[0], o))) continue;
                have.put(o);
                added++;
            }
            e.putString(k[1], have.toString());
        }
        JSONObject mins = data.optJSONObject("minutes");
        if (mins != null) {  // reading time: the larger number for each day
            JSONObject all = new JSONObject(p.getString(ReadingData.MINUTES, "{}"));
            for (Iterator<String> it = mins.keys(); it.hasNext(); ) {
                String day = it.next();
                all.put(day, Math.max(all.optLong(day), mins.optLong(day)));
            }
            e.putString(ReadingData.MINUTES, all.toString());
        }
        e.apply();
        if (data.has("goal")) ReadingData.setGoal(c, data.optInt("goal", ReadingData.goal(c)));
        return added;
    }

    /** What makes two items the same: a word, a note's id, a highlight's time and text. */
    private static String id(String kind, JSONObject o) {
        if (o == null) return "";
        switch (kind) {
            case "words":
                return o.optString("word").toLowerCase(java.util.Locale.ROOT);
            case "notes":
                return o.optString("id") + "\n" + o.optString("text");
            default:
                return o.optLong("time") + "\n" + o.optString("text");
        }
    }
}
