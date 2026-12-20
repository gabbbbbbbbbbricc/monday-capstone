package kg.ecla.monday.security;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Turns passwords into hashes. A hash can't be turned back into the password; at login the typed
 * password is hashed in the same way and the two hashes are compared.
 *
 * PBKDF2 repeats the hashing 600,000 times, so trying out millions of passwords takes far too
 * long. The random salt makes two equal passwords give different hashes.
 */
public final class PasswordUtil {

    private static final int ITERATIONS = 600_000;
    private static final int KEY_BITS = 256;
    private static final int SALT_BYTES = 16;

    private PasswordUtil() {
    }

    /** Returns "salt:hash", which is what the database stores. */
    public static String hash(char[] password) throws GeneralSecurityException {
        String salt = newSalt();
        byte[] hash = pbkdf2(password, Base64.getDecoder().decode(salt));
        return salt + ":" + Base64.getEncoder().encodeToString(hash);
    }

    /** True if the password belongs to the stored "salt:hash". */
    public static boolean verify(char[] password, String stored) throws GeneralSecurityException {
        String[] parts = stored.split(":");
        byte[] salt = Base64.getDecoder().decode(parts[0]);
        byte[] expected = Base64.getDecoder().decode(parts[1]);
        // isEqual always takes the same time, so the time says nothing about how much was right.
        return MessageDigest.isEqual(expected, pbkdf2(password, salt));
    }

    public static String newSalt() {
        byte[] salt = new byte[SALT_BYTES];
        new SecureRandom().nextBytes(salt);
        return Base64.getEncoder().encodeToString(salt);
    }

    static byte[] pbkdf2(char[] password, byte[] salt) throws GeneralSecurityException {
        PBEKeySpec spec = new PBEKeySpec(password, salt, ITERATIONS, KEY_BITS);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } finally {
            spec.clearPassword();
        }
    }
}
