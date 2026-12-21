package kg.ecla.monday.security;

import kg.ecla.monday.db.UserDao;
import kg.ecla.monday.db.UserDao.LoginLock;
import kg.ecla.monday.model.User;

import java.security.GeneralSecurityException;
import java.sql.SQLException;
import java.time.Clock;
import java.util.Arrays;
import java.util.Optional;

/** The rules for accounts: creating one, logging in, and the pause after too many wrong tries. */
public class AuthService {

    public static final int MIN_PASSWORD_LENGTH = 8;
    private static final int MAX_USERNAME_LENGTH = 40;
    private static final int MAX_ATTEMPTS = 5;
    private static final long LOCK_MILLIS = 30_000;

    /** A refused account or login. The message is meant for the user. */
    public static class AuthException extends Exception {
        public AuthException(String message) {
            super(message);
        }
    }

    private final UserDao users;
    private final Clock clock;

    public AuthService(UserDao users, Clock clock) {
        this.users = users;
        this.clock = clock;
    }

    /** True on the very first start, when an account has to be created. More can be made later. */
    public boolean needsAccount() throws SQLException {
        return !users.hasUsers();
    }

    public Session createAccount(String username, char[] password, char[] repeated)
            throws AuthException, SQLException, GeneralSecurityException {
        String name = username.strip();
        if (name.isEmpty()) {
            throw new AuthException("Enter a username.");
        }
        if (name.length() > MAX_USERNAME_LENGTH) {
            throw new AuthException("The username can have at most " + MAX_USERNAME_LENGTH + " characters.");
        }
        if (password.length < MIN_PASSWORD_LENGTH) {
            throw new AuthException("The password needs at least " + MIN_PASSWORD_LENGTH + " characters.");
        }
        if (!Arrays.equals(password, repeated)) {
            throw new AuthException("The two passwords are different.");
        }
        if (users.findByUsername(name).isPresent()) {
            throw new AuthException("This username is taken. Choose another one.");
        }
        users.insert(name, PasswordUtil.hash(password), PasswordUtil.newSalt());
        return openSession(users.findByUsername(name).orElseThrow(), password);
    }

    public Session login(String username, char[] password)
            throws AuthException, SQLException, GeneralSecurityException {
        if (secondsLocked() > 0) {
            throw new AuthException("Too many wrong tries.");
        }
        Optional<User> user = users.findByUsername(username.strip());
        if (user.isPresent() && PasswordUtil.verify(password, user.get().passwordHash())) {
            users.saveLock(new LoginLock(0, 0));
            return openSession(user.get(), password);
        }
        if (user.isEmpty()) {
            PasswordUtil.hash(password); // takes as long as a real check, so time gives nothing away
        }
        countWrongLogin();
        throw new AuthException("Invalid username or password.");
    }

    /** What a password change needs; made beside the window, because hashing takes a moment. */
    public record PasswordChange(long userId, String passwordHash, String keySalt, Crypto newCrypto) {
    }

    /**
     * Checks the current password and the rules for the new one, and makes the new hash and key.
     * Nothing is stored yet. A wrong current password counts as a wrong login.
     */
    public PasswordChange preparePasswordChange(String username, char[] current, char[] fresh, char[] repeated)
            throws AuthException, SQLException, GeneralSecurityException {
        if (secondsLocked() > 0) {
            throw new AuthException("Too many wrong tries. Try again in " + secondsLocked() + " s.");
        }
        User user = users.findByUsername(username).orElseThrow(() -> new AuthException("The account is gone."));
        if (!PasswordUtil.verify(current, user.passwordHash())) {
            countWrongLogin();
            throw new AuthException("The current password is not right.");
        }
        if (fresh.length < MIN_PASSWORD_LENGTH) {
            throw new AuthException("The new password needs at least " + MIN_PASSWORD_LENGTH + " characters.");
        }
        if (!Arrays.equals(fresh, repeated)) {
            throw new AuthException("The two new passwords are different.");
        }
        if (Arrays.equals(fresh, current)) {
            throw new AuthException("The new password is the same as the current one.");
        }
        users.saveLock(new LoginLock(0, 0));
        String keySalt = PasswordUtil.newSalt();
        return new PasswordChange(user.id(), PasswordUtil.hash(fresh), keySalt, Crypto.fromPassword(fresh, keySalt));
    }

    /** Stores the new password and encrypts everything again with the new key (one transaction). */
    public void applyPasswordChange(PasswordChange change, Crypto current) throws SQLException, GeneralSecurityException {
        users.changePassword(change.userId(), change.passwordHash(), change.keySalt(), current, change.newCrypto());
        change.newCrypto().forget(); // the user logs in again with the new password
    }

    /** Makes the key to the user's data. It has its own salt, so it has nothing to do with the stored hash. */
    private static Session openSession(User user, char[] password) throws GeneralSecurityException {
        return new Session(user, Crypto.fromPassword(password, user.keySalt()));
    }

    /** How long logging in is still blocked. Kept in the database, so a restart doesn't help. */
    public long secondsLocked() throws SQLException {
        long left = users.readLock().lockedUntil() - clock.millis();
        // Never more than the full pause, even if the computer's clock was set back.
        return left <= 0 ? 0 : (Math.min(left, LOCK_MILLIS) + 999) / 1000;
    }

    private void countWrongLogin() throws SQLException {
        int failed = users.readLock().failedAttempts() + 1;
        users.saveLock(failed >= MAX_ATTEMPTS
                ? new LoginLock(0, clock.millis() + LOCK_MILLIS)
                : new LoginLock(failed, 0));
    }
}
