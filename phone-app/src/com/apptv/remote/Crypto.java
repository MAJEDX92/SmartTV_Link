package com.apptv.remote;

import android.util.Base64;

import java.security.SecureRandom;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** تشفير AES-256-GCM لكل ما يمر عبر الإنترنت: الوسيط لا يستطيع قراءة الأوامر أو صور الشاشة. */
final class Crypto {
    private Crypto() {}
    private static final SecureRandom RNG = new SecureRandom();

    static String encrypt(String keyB64, byte[] plain) throws Exception {
        byte[] iv = new byte[12];
        RNG.nextBytes(iv);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(Base64.decode(keyB64, Base64.NO_WRAP), "AES"), new GCMParameterSpec(128, iv));
        byte[] ct = c.doFinal(plain);
        byte[] out = new byte[iv.length + ct.length];
        System.arraycopy(iv, 0, out, 0, iv.length);
        System.arraycopy(ct, 0, out, iv.length, ct.length);
        return Base64.encodeToString(out, Base64.NO_WRAP);
    }

    static byte[] decrypt(String keyB64, String data) throws Exception {
        byte[] in = Base64.decode(data, Base64.NO_WRAP);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(Base64.decode(keyB64, Base64.NO_WRAP), "AES"), new GCMParameterSpec(128, in, 0, 12));
        return c.doFinal(in, 12, in.length - 12);
    }

    static String newKey() {
        byte[] k = new byte[32];
        RNG.nextBytes(k);
        return Base64.encodeToString(k, Base64.NO_WRAP);
    }

    static String newRoom() {
        byte[] r = new byte[16];
        RNG.nextBytes(r);
        StringBuilder sb = new StringBuilder();
        for (byte b : r) sb.append(String.format(java.util.Locale.US, "%02x", b));
        return sb.toString();
    }
}
