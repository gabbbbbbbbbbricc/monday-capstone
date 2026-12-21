package kg.ecla.monday.security;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

/**
 * Encrypts what goes into the database and decrypts what comes out (AES-GCM).
 *
 * The key is made from the password at login. It is never written anywhere: it only lives in
 * this object, until forget() is called at logout. The database keeps just the salt.
 */
public final class Crypto {

    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private SecretKey key;

    private Crypto(SecretKey key) {
        this.key = key;
    }

    /** Makes the key from the password. The salt is a different one than that of the login hash. */
    static Crypto fromPassword(char[] password, String keySalt) throws GeneralSecurityException {
        byte[] salt = Base64.getDecoder().decode(keySalt);
        byte[] raw = PasswordUtil.pbkdf2(password, salt);
        try {
            return new Crypto(new SecretKeySpec(raw, "AES")); // the key object keeps its own copy
        } finally {
            Arrays.fill(raw, (byte) 0); // so the raw key bytes don't wait in memory for the garbage collector
        }
    }

    /** Returns a random IV followed by the encrypted bytes. Equal texts look different because of the IV. */
    public byte[] encrypt(byte[] plain) throws GeneralSecurityException {
        byte[] iv = new byte[IV_BYTES];
        new SecureRandom().nextBytes(iv);
        byte[] encrypted = cipher(Cipher.ENCRYPT_MODE, iv).doFinal(plain);
        return ByteBuffer.allocate(iv.length + encrypted.length).put(iv).put(encrypted).array();
    }

    /** Fails if the key is wrong or if the stored bytes were changed. */
    public byte[] decrypt(byte[] stored) throws GeneralSecurityException {
        if (stored.length < IV_BYTES) {
            throw new GeneralSecurityException("Damaged data");
        }
        byte[] iv = Arrays.copyOf(stored, IV_BYTES);
        return cipher(Cipher.DECRYPT_MODE, iv).doFinal(stored, IV_BYTES, stored.length - IV_BYTES);
    }

    /** Encrypted text is stored as Base64, which only uses ordinary letters. */
    public String encryptText(String plain) throws GeneralSecurityException {
        return Base64.getEncoder().encodeToString(encrypt(plain.getBytes(StandardCharsets.UTF_8)));
    }

    public String decryptText(String stored) throws GeneralSecurityException {
        try {
            return new String(decrypt(Base64.getDecoder().decode(stored)), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw new GeneralSecurityException("Damaged data", e); // not Base64
        }
    }

    /** At logout. Nothing can be read or written with this object any more. */
    public void forget() {
        if (key != null) {
            try {
                key.destroy(); // wipes the key bytes where Java allows it
            } catch (javax.security.auth.DestroyFailedException e) {
                // this kind of key cannot wipe itself; dropping it below still makes it unusable
            }
        }
        key = null;
    }

    private Cipher cipher(int mode, byte[] iv) throws GeneralSecurityException {
        if (key == null) {
            throw new GeneralSecurityException("Logged out");
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, key, new GCMParameterSpec(TAG_BITS, iv));
        return cipher;
    }
}
