package fr.adeux;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/** Le code commun donne la clé AES et l'adresse du salon : le serveur ne voit que des données chiffrées. */
final class Crypt {
    final String base;
    private final SecretKeySpec key;
    private final SecureRandom rnd = new SecureRandom();

    Crypt(String code) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(code.toCharArray(), "a-deux-v1".getBytes(StandardCharsets.UTF_8), 120000, 384);
        byte[] b = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        key = new SecretKeySpec(Arrays.copyOf(b, 32), "AES");
        StringBuilder h = new StringBuilder("adeux1/");
        for (int i = 32; i < 48; i++) h.append(Character.forDigit((b[i] >> 4) & 15, 16)).append(Character.forDigit(b[i] & 15, 16));
        base = h.toString();
    }

    byte[] seal(String s) throws Exception {
        byte[] iv = new byte[12];
        rnd.nextBytes(iv);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv));
        byte[] x = c.doFinal(s.getBytes(StandardCharsets.UTF_8));
        byte[] o = Arrays.copyOf(iv, 12 + x.length);
        System.arraycopy(x, 0, o, 12, x.length);
        return o;
    }

    String open(byte[] b) throws Exception {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, b, 0, 12));
        return new String(c.doFinal(b, 12, b.length - 12), StandardCharsets.UTF_8);
    }
}
