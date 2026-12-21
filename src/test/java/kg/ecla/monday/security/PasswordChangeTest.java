package kg.ecla.monday.security;

import kg.ecla.monday.db.AppStore;
import kg.ecla.monday.db.Database;
import kg.ecla.monday.db.UserDao;
import kg.ecla.monday.model.AppData;
import kg.ecla.monday.model.TaskItem;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Clock;

import static org.junit.jupiter.api.Assertions.*;

/** A new password encrypts everything again, all or nothing, and only for that account. */
class PasswordChangeTest {

    @TempDir Path folder;
    Database database;
    AuthService auth;

    @BeforeEach
    void setUp() throws Exception {
        database = new Database(folder.resolve("test.db"));
        database.createTables();
        auth = new AuthService(new UserDao(database), Clock.systemUTC());
    }

    private AppStore makeAccount(String name, String password, String secret) throws Exception {
        AppStore store = new AppStore(database, auth.createAccount(name, password.toCharArray(), password.toCharArray()));
        AppData data = store.load();
        data.getStickers().stream().filter(s -> !s.getTaskLists().isEmpty()).findFirst().orElseThrow()
                .getSelectedList().getTasks().add(new TaskItem(secret));
        data.addCalendar("College", "https://example.invalid/" + secret, data.getSpaces().get(0));
        data.setAvatar("avatar-of-" + secret);
        assertTrue(store.save(data));
        return store;
    }

    private static String refusal(ThrowingRun run) {
        try {
            run.run();
            return "ok";
        } catch (AuthService.AuthException e) {
            return e.getMessage();
        } catch (Exception e) {
            return "error " + e.getClass().getSimpleName();
        }
    }

    interface ThrowingRun {
        void run() throws Exception;
    }

    private static boolean hasTask(AppData data, String text) {
        return data.getStickers().stream().flatMap(s -> s.getTaskLists().stream())
                .flatMap(l -> l.getTasks().stream()).anyMatch(t -> t.getText().equals(text));
    }

    @Test
    void newPasswordOpensEverythingAndTheOldOneNothing() throws Exception {
        AppStore amina = makeAccount("Amina", "old password", "amina-secret");
        makeAccount("Bek", "bek password", "bek-secret");

        amina.applyPasswordChange(amina.preparePasswordChange("old password".toCharArray(),
                "new password".toCharArray(), "new password".toCharArray()));

        assertEquals("Invalid username or password.", refusal(() -> auth.login("Amina", "old password".toCharArray())));
        AppData back = new AppStore(database, auth.login("Amina", "new password".toCharArray())).load();
        assertTrue(hasTask(back, "amina-secret"));
        assertEquals("https://example.invalid/amina-secret", back.getCalendars().get(0).getUrl());
        assertEquals("avatar-of-amina-secret", back.getAvatar());

        AppData bek = new AppStore(database, auth.login("Bek", "bek password".toCharArray())).load();
        assertTrue(hasTask(bek, "bek-secret"), "the other account is not touched");
    }

    @Test
    void rulesForTheNewPassword() throws Exception {
        AppStore amina = makeAccount("Amina", "old password", "x");
        assertEquals("The current password is not right.",
                refusal(() -> amina.preparePasswordChange("wrong one".toCharArray(), "new password".toCharArray(), "new password".toCharArray())));
        assertEquals("The new password needs at least 8 characters.",
                refusal(() -> amina.preparePasswordChange("old password".toCharArray(), "short".toCharArray(), "short".toCharArray())));
        assertEquals("The two new passwords are different.",
                refusal(() -> amina.preparePasswordChange("old password".toCharArray(), "new password".toCharArray(), "new passworD".toCharArray())));
        assertEquals("The new password is the same as the current one.",
                refusal(() -> amina.preparePasswordChange("old password".toCharArray(), "old password".toCharArray(), "old password".toCharArray())));
        assertEquals("ok", refusal(() -> auth.login("Amina", "old password".toCharArray())), "nothing was changed");
    }

    @Test
    void wrongCurrentPasswordCountsAsAWrongLogin() throws Exception {
        AppStore amina = makeAccount("Amina", "old password", "x");
        for (int i = 0; i < 5; i++) {
            refusal(() -> amina.preparePasswordChange("wrong one".toCharArray(), "new password".toCharArray(), "new password".toCharArray()));
        }
        assertTrue(auth.secondsLocked() > 0);
    }

    @Test
    void ifAnythingFailsNothingChanges() throws Exception {
        AppStore amina = makeAccount("Amina", "old password", "amina-secret");
        // A damaged value that cannot be decrypted, found after some rows were already done.
        try (Connection connection = database.connect(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO pictures (name, user_id, content) VALUES ('broken.png', 1, x'00112233445566778899aabbccddeeff00')");
        }
        AuthService.PasswordChange change = amina.preparePasswordChange("old password".toCharArray(),
                "new password".toCharArray(), "new password".toCharArray());
        assertThrows(Exception.class, () -> amina.applyPasswordChange(change));
        assertEquals("Invalid username or password.", refusal(() -> auth.login("Amina", "new password".toCharArray())));
        AppData back = new AppStore(database, auth.login("Amina", "old password".toCharArray())).load();
        assertTrue(hasTask(back, "amina-secret"), "the old password still opens everything");
    }
}
