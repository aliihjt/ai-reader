package io.github.aliihjt.aireader;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.List;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * The book servers added in Discover › Your book servers. The whole list is kept encrypted with a key that never
 * leaves this device (addresses can hold secret keys too), and it isn't in the backup file.
 */
final class Catalogs {
    private static final String PREF = "servers", KEY = "aireader-servers";

    private Catalogs() {
    }

    static final class Item {
        String id = "", name = "", url = "", user = "", password = "";

        Opds.Server server() {
            return new Opds.Server(url, user, password);
        }

        /** The name, or the address without its secret parts. */
        String label() {
            return name.isEmpty() ? host() : name;
        }

        String host() {
            try {
                java.net.URL u = new java.net.URL(url);
                return u.getHost() + (u.getPort() < 0 ? "" : ":" + u.getPort());
            } catch (java.net.MalformedURLException e) {
                return url;
            }
        }
    }

    static List<Item> all(Context c) {
        List<Item> out = new ArrayList<>();
        String saved = c.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).getString(PREF, "");
        if (saved.isEmpty()) return out;
        try {
            JSONArray a = new JSONArray(decrypt(saved));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Item s = new Item();
                s.id = o.getString("id");
                s.name = o.optString("name");
                s.url = o.getString("url");
                s.user = o.optString("user");
                s.password = o.optString("password");
                out.add(s);
            }
        } catch (GeneralSecurityException | java.io.IOException | JSONException | RuntimeException e) {
            out.clear();  // moved from another device: its key stayed there
        }
        return out;
    }

    static Item get(Context c, String id) {
        for (Item s : all(c)) if (s.id.equals(id)) return s;
        return null;
    }

    /** Adds the server, or replaces the one with the same id. */
    static void save(Context c, Item item) throws GeneralSecurityException, java.io.IOException {
        List<Item> list = all(c);
        int at = -1;
        for (int i = 0; i < list.size(); i++) if (list.get(i).id.equals(item.id)) at = i;
        if (at < 0) list.add(item);
        else list.set(at, item);
        write(c, list);
    }

    static void remove(Context c, String id) throws GeneralSecurityException, java.io.IOException {
        List<Item> list = all(c);
        list.removeIf(s -> s.id.equals(id));
        write(c, list);
    }

    private static void write(Context c, List<Item> list) throws GeneralSecurityException, java.io.IOException {
        JSONArray a = new JSONArray();
        try {
            for (Item s : list) {
                a.put(new JSONObject().put("id", s.id).put("name", s.name).put("url", s.url)
                        .put("user", s.user).put("password", s.password));
            }
        } catch (JSONException e) {
            throw new java.io.IOException(e);
        }
        c.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).edit()
                .putString(PREF, list.isEmpty() ? "" : encrypt(a.toString())).apply();
    }

    private static SecretKey key() throws GeneralSecurityException, java.io.IOException {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        SecretKey k = (SecretKey) store.getKey(KEY, null);
        if (k != null) return k;
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return g.generateKey();
    }

    private static String encrypt(String s) throws GeneralSecurityException, java.io.IOException {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key());
        return Base64.encodeToString(c.getIV(), Base64.NO_WRAP) + "."
                + Base64.encodeToString(c.doFinal(s.getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP);
    }

    private static String decrypt(String s) throws GeneralSecurityException, java.io.IOException {
        int dot = s.indexOf('.');
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(s.substring(0, dot), Base64.NO_WRAP)));
        return new String(c.doFinal(Base64.decode(s.substring(dot + 1), Base64.NO_WRAP)), StandardCharsets.UTF_8);
    }
}
