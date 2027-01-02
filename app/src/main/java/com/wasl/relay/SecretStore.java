package com.wasl.relay;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

public final class SecretStore {
    private static final String PREF = "wasl_secret", KEY = "pw", ALIAS = "wasl_relay_pw_key";

    private SecretStore() {}

    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (!ks.containsAlias(ALIAS)) {
            KeyGenerator kg = KeyGenerator.getInstance("AES", "AndroidKeyStore");
            kg.init(new KeyGenParameterSpec.Builder(ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build());
            kg.generateKey();
        }
        return (SecretKey) ks.getKey(ALIAS, null);
    }

    private static String enc(String plain) {
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key());
            return Base64.encodeToString(c.getIV(), Base64.NO_WRAP) + ":" +
                    Base64.encodeToString(c.doFinal(plain.getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP);
        } catch (Exception e) {
            return null;
        }
    }

    private static String dec(String stored) {
        try {
            String[] s = stored.split(":");
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(s[0], Base64.NO_WRAP)));
            return new String(c.doFinal(Base64.decode(s[1], Base64.NO_WRAP)), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    static boolean has(Context c) { return c.getSharedPreferences(PREF, 0).contains(KEY); }

    static boolean hasNamed(Context c, String n) { return c.getSharedPreferences(PREF, 0).contains("n_" + n); }

    static void clear(Context c) { c.getSharedPreferences(PREF, 0).edit().remove(KEY).commit(); }

    static void clearNamed(Context c, String n) { c.getSharedPreferences(PREF, 0).edit().remove("n_" + n).commit(); }

    static boolean save(Context c, String pw) {
        String e = enc(pw);
        return e != null && c.getSharedPreferences(PREF, 0).edit().putString(KEY, e).commit();
    }

    static boolean save(Context c, String name, String val) {
        String e = enc(val);
        return e != null && c.getSharedPreferences(PREF, 0).edit().putString("n_" + name, e).commit();
    }

    static String load(Context c) {
        String s = c.getSharedPreferences(PREF, 0).getString(KEY, null);
        if (s == null) return null;
        String v = dec(s);
        return (v != null && PasswordPolicy.check(v) == null) ? v : null;
    }

    public static String loadNamed(Context c, String name) {
        String s = c.getSharedPreferences(PREF, 0).getString("n_" + name, null);
        return s == null ? null : dec(s);
    }
}
