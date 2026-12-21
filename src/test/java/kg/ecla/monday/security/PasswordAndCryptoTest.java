package kg.ecla.monday.security;

import org.junit.jupiter.api.Test;

import java.security.GeneralSecurityException;

import static org.junit.jupiter.api.Assertions.*;

/** The password hash and the AES-GCM encryption. */
class PasswordAndCryptoTest {

    private static final char[] PASSWORD = "correct horse".toCharArray();

    @Test
    void hashIsNotThePasswordAndChecksIt() throws Exception {
        String hash = PasswordUtil.hash(PASSWORD);
        assertFalse(hash.contains("correct horse"));
        assertTrue(PasswordUtil.verify(PASSWORD, hash));
        assertFalse(PasswordUtil.verify("correct horsE".toCharArray(), hash));
    }

    @Test
    void samePasswordGivesDifferentHashesBecauseOfTheSalt() throws Exception {
        assertNotEquals(PasswordUtil.hash(PASSWORD), PasswordUtil.hash(PASSWORD));
    }

    @Test
    void encryptsAndDecryptsText() throws Exception {
        Crypto crypto = Crypto.fromPassword(PASSWORD, PasswordUtil.newSalt());
        String stored = crypto.encryptText("Привет, Lab 3");
        assertFalse(stored.contains("Lab 3"));
        assertEquals("Привет, Lab 3", crypto.decryptText(stored));
    }

    @Test
    void sameTextLooksDifferentEachTime() throws Exception {
        Crypto crypto = Crypto.fromPassword(PASSWORD, PasswordUtil.newSalt());
        assertNotEquals(crypto.encryptText("same"), crypto.encryptText("same"));
    }

    @Test
    void wrongKeyCannotRead() throws Exception {
        String salt = PasswordUtil.newSalt();
        String stored = Crypto.fromPassword(PASSWORD, salt).encryptText("secret");
        Crypto other = Crypto.fromPassword("wrong password".toCharArray(), salt);
        assertThrows(GeneralSecurityException.class, () -> other.decryptText(stored));
    }

    @Test
    void changedBytesAreNoticed() throws Exception {
        Crypto crypto = Crypto.fromPassword(PASSWORD, PasswordUtil.newSalt());
        byte[] stored = crypto.encrypt("secret".getBytes());
        stored[stored.length - 1] ^= 1;
        assertThrows(GeneralSecurityException.class, () -> crypto.decrypt(stored));
    }

    @Test
    void afterLogoutTheKeyIsGone() throws Exception {
        Crypto crypto = Crypto.fromPassword(PASSWORD, PasswordUtil.newSalt());
        String stored = crypto.encryptText("secret");
        crypto.forget();
        assertThrows(Exception.class, () -> crypto.decryptText(stored));
    }
}
