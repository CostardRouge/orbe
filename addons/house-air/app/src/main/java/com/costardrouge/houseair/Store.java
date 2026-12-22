package com.costardrouge.houseair;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** The broker's address and user, its password sealed with a key that never leaves the Android Keystore. */
final class Store {
    static final String TOPIC = "tv/climat";
    static final int DEFAULT_PORT = 443;
    private static final String KEY = "broker-password", PROVIDER = "AndroidKeyStore", CIPHER = "AES/GCM/NoPadding";
    private static final int IV = 12;

    final SharedPreferences prefs;

    Store(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences("broker", Context.MODE_PRIVATE);
    }

    String host() {
        return prefs.getString("host", "");
    }

    int port() {
        return prefs.getInt("port", DEFAULT_PORT);
    }

    String user() {
        return prefs.getString("user", "");
    }

    boolean demo() {
        return prefs.getBoolean("demo", false);
    }

    boolean hasPassword() {
        return prefs.contains("password");
    }

    boolean ready() {
        return !host().isEmpty() && !user().isEmpty() && hasPassword();
    }

    /** password null keeps the one already saved, unless the broker changed: it must not be sent to another host. */
    void save(String host, int port, String user, String password, boolean demo) throws GeneralSecurityException {
        SharedPreferences.Editor edit = prefs.edit();
        if (password != null) edit.putString("password", seal(password));
        else if (!host.equals(host())) edit.remove("password");
        edit.putString("host", host).putInt("port", port).putString("user", user).putBoolean("demo", demo);
        edit.remove("last").apply();
    }

    String password() throws GeneralSecurityException {
        byte[] sealed = Base64.decode(prefs.getString("password", ""), Base64.NO_WRAP);
        if (sealed.length <= IV) throw new GeneralSecurityException("No password");
        Cipher cipher = Cipher.getInstance(CIPHER);
        cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, sealed, 0, IV));
        return new String(cipher.doFinal(sealed, IV, sealed.length - IV), StandardCharsets.UTF_8);
    }

    private static String seal(String text) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance(CIPHER);
        cipher.init(Cipher.ENCRYPT_MODE, key());
        byte[] iv = cipher.getIV(), sealed = cipher.doFinal(text.getBytes(StandardCharsets.UTF_8));
        byte[] both = Arrays.copyOf(iv, IV + sealed.length);
        System.arraycopy(sealed, 0, both, IV, sealed.length);
        return Base64.encodeToString(both, Base64.NO_WRAP);
    }

    private static SecretKey key() throws GeneralSecurityException {
        try {
            KeyStore store = KeyStore.getInstance(PROVIDER);
            store.load(null);
            SecretKey key = (SecretKey) store.getKey(KEY, null);
            if (key != null) return key;
        } catch (java.io.IOException e) {
            throw new GeneralSecurityException(e);
        }
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER);
        generator.init(new KeyGenParameterSpec.Builder(KEY,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build());
        return generator.generateKey();
    }
}
