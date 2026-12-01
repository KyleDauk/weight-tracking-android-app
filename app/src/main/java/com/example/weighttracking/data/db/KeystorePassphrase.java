/*
 * File:     KeystorePassphrase.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  Creates the database passphrase once and keeps it encrypted under a key held by the Android Keystore.
 */
package com.example.weighttracking.data.db;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.SecureRandom;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Key management for encryption at rest.
 *
 * The passphrase is 32 random bytes from SecureRandom, hex-encoded. It is
 * never written in plain form: it is stored only after AES-GCM encryption
 * with a 256-bit key that lives in the Android Keystore. On devices with
 * secure hardware that key never leaves it, and in every case it cannot be
 * read out by the app or copied to another device. So the database file,
 * the stored passphrase, and the source code are each useless on their own.
 *
 * Trade-off: if the Keystore key is lost (for example after a factory reset)
 * the database cannot be decrypted. That is acceptable because backups are
 * disabled, so there is no copy elsewhere that should stay readable.
 */
public final class KeystorePassphrase {

    private static final String KEYSTORE = "AndroidKeyStore";
    private static final String KEY_ALIAS = "weight_tracking_database_key";
    private static final String PREFS = "database_key";
    private static final String PREF_WRAPPED = "wrapped_passphrase";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_TAG_BITS = 128;
    private static final int PASSPHRASE_BYTES = 32;

    private KeystorePassphrase() {
    }

    /** The passphrase, created and stored on first use. */
    public static byte[] getOrCreate(Context context) throws GeneralSecurityException {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        SecretKey key = getOrCreateKey();
        String wrapped = prefs.getString(PREF_WRAPPED, null);
        if (wrapped != null) {
            return unwrap(key, wrapped);
        }

        byte[] random = new byte[PASSPHRASE_BYTES];
        new SecureRandom().nextBytes(random);
        byte[] passphrase = toHex(random).getBytes(StandardCharsets.US_ASCII);
        // commit(), not apply(): the passphrase must be on disk before any
        // database is encrypted with it.
        if (!prefs.edit().putString(PREF_WRAPPED, wrap(key, passphrase)).commit()) {
            throw new GeneralSecurityException("Could not store the database passphrase");
        }
        return passphrase;
    }

    private static SecretKey getOrCreateKey() throws GeneralSecurityException {
        KeyStore keyStore = KeyStore.getInstance(KEYSTORE);
        try {
            keyStore.load(null);
        } catch (java.io.IOException e) {
            throw new GeneralSecurityException("Android Keystore unavailable", e);
        }
        KeyStore.Entry entry = keyStore.getEntry(KEY_ALIAS, null);
        if (entry instanceof KeyStore.SecretKeyEntry) {
            return ((KeyStore.SecretKeyEntry) entry).getSecretKey();
        }
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE);
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build());
        return generator.generateKey();
    }

    /** "iv:ciphertext", both Base64. The Keystore picks a fresh random IV. */
    private static String wrap(SecretKey key, byte[] plain) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.ENCRYPT_MODE, key);
        byte[] sealed = cipher.doFinal(plain);
        return Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP) + ":"
                + Base64.encodeToString(sealed, Base64.NO_WRAP);
    }

    private static byte[] unwrap(SecretKey key, String stored) throws GeneralSecurityException {
        int split = stored.indexOf(':');
        if (split < 1) {
            throw new GeneralSecurityException("Stored database passphrase is malformed");
        }
        byte[] iv = Base64.decode(stored.substring(0, split), Base64.NO_WRAP);
        byte[] sealed = Base64.decode(stored.substring(split + 1), Base64.NO_WRAP);
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
        // GCM authenticates as it decrypts, so a tampered value throws here.
        return cipher.doFinal(sealed);
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(Character.forDigit((b >> 4) & 0xF, 16));
            sb.append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }
}
