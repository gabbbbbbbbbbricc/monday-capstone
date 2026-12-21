package kg.ecla.monday.security;

import kg.ecla.monday.db.Database;
import kg.ecla.monday.db.UserDao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.*;

/** Creating accounts, logging in, and the 30 second pause after 5 wrong tries. */
class AuthServiceTest {

    /** A clock the test can move forward. */
    static class TestClock extends Clock {
        long millis = 1_000_000;
        @Override public ZoneId getZone() { return ZoneId.systemDefault(); }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return Instant.ofEpochMilli(millis); }
    }

    @TempDir Path folder;
    Database database;
    TestClock clock = new TestClock();
    AuthService auth;

    @BeforeEach
    void setUp() throws Exception {
        database = new Database(folder.resolve("test.db"));
        database.createTables();
        auth = new AuthService(new UserDao(database), clock);
    }

    private static String refusal(ThrowingRun run) {
        try {
            run.run();
            return "ok";
        } catch (AuthService.AuthException e) {
            return e.getMessage();
        } catch (Exception e) {
            return "error " + e;
        }
    }

    interface ThrowingRun {
        void run() throws Exception;
    }

    private void create(String name, String password) throws Exception {
        auth.createAccount(name, password.toCharArray(), password.toCharArray());
    }

    @Test
    void firstStartNeedsAnAccount() throws Exception {
        assertTrue(auth.needsAccount());
        create("Amina", "correct horse");
        assertFalse(auth.needsAccount());
    }

    @Test
    void accountRules() {
        assertEquals("Enter a username.", refusal(() -> create("  ", "longenough")));
        assertEquals("The password needs at least 8 characters.", refusal(() -> create("Amina", "1234567")));
        assertEquals("The two passwords are different.",
                refusal(() -> auth.createAccount("Amina", "longenough".toCharArray(), "longenougH".toCharArray())));
        assertEquals("ok", refusal(() -> create("Amina", "longenough")));
        assertEquals("This username is taken. Choose another one.", refusal(() -> create("Amina", "otherpassword")));
        assertEquals("ok", refusal(() -> create("Bek", "bekpassword")));
    }

    @Test
    void sameMessageForWrongNameAndWrongPassword() throws Exception {
        create("Amina", "correct horse");
        String wrongPassword = refusal(() -> auth.login("Amina", "wrong pass".toCharArray()));
        String wrongName = refusal(() -> auth.login("Nobody", "correct horse".toCharArray()));
        assertEquals("Invalid username or password.", wrongPassword);
        assertEquals(wrongPassword, wrongName);
        assertEquals("Amina", auth.login("Amina", "correct horse".toCharArray()).user().username());
    }

    @Test
    void fiveWrongTriesLockForThirtySecondsEvenAfterARestart() throws Exception {
        create("Amina", "correct horse");
        for (int i = 0; i < 5; i++) {
            refusal(() -> auth.login("Amina", "wrong pass".toCharArray()));
        }
        assertEquals(30, auth.secondsLocked());
        assertEquals("Too many wrong tries.", refusal(() -> auth.login("Amina", "correct horse".toCharArray())));
        AuthService restarted = new AuthService(new UserDao(database), clock);
        assertTrue(restarted.secondsLocked() > 0, "the pause is kept in the database");
        clock.millis += 30_000;
        assertEquals(0, restarted.secondsLocked());
        assertEquals("ok", refusal(() -> restarted.login("Amina", "correct horse".toCharArray())));
    }

    @Test
    void wrongTriesAreForgottenAfterARightLogin() throws Exception {
        create("Amina", "correct horse");
        for (int i = 0; i < 4; i++) {
            refusal(() -> auth.login("Amina", "wrong pass".toCharArray()));
        }
        auth.login("Amina", "correct horse".toCharArray());
        refusal(() -> auth.login("Amina", "wrong pass".toCharArray()));
        assertEquals(0, auth.secondsLocked());
    }
}
