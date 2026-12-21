package kg.ecla.monday.db;

import kg.ecla.monday.model.AppData;
import kg.ecla.monday.model.CalendarLink;
import kg.ecla.monday.model.Space;
import kg.ecla.monday.model.Sticker;
import kg.ecla.monday.model.StickerType;
import kg.ecla.monday.model.TaskItem;
import kg.ecla.monday.security.AuthService;
import kg.ecla.monday.security.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Clock;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

/** Saving and loading through the DAOs: everything comes back, and secrets are not readable in the file. */
class AppStoreTest {

    @TempDir Path folder;
    Database database;
    AuthService auth;

    @BeforeEach
    void setUp() throws Exception {
        database = new Database(folder.resolve("test.db"));
        database.createTables();
        auth = new AuthService(new UserDao(database), Clock.systemUTC());
    }

    private Session account(String name) throws Exception {
        return auth.createAccount(name, "correct horse".toCharArray(), "correct horse".toCharArray());
    }

    @Test
    void savedDataComesBackAndSecretsAreEncrypted() throws Exception {
        AppStore store = new AppStore(database, account("Amina"));
        AppData data = store.load(); // the sample data of a new account
        Space work = data.addSpace("Work");
        Sticker list = data.createSticker(StickerType.TASK, work);
        data.renameTaskSticker(list, "Project");
        TaskItem task = new TaskItem("Secret plan for Friday");
        task.setDueAt(LocalDateTime.of(2027, 1, 15, 18, 0));
        task.setImportant(true);
        list.getSelectedList().getTasks().add(task);
        CalendarLink college = data.addCalendar("College", "https://example.invalid/calendar?token=verysecret", work);
        data.setFocusMinutes(45);
        assertTrue(store.save(data));

        AppData again = new AppStore(database, auth.login("Amina", "correct horse".toCharArray())).load();
        assertEquals(data.getSpaces().stream().map(Space::getName).toList(),
                again.getSpaces().stream().map(Space::getName).toList());
        Sticker back = again.getStickers().stream().filter(s -> s.getId().equals(list.getId())).findFirst().orElseThrow();
        assertEquals(work.getId(), back.getSpaceId());
        TaskItem backTask = back.getSelectedList().getTasks().get(0);
        assertEquals("Secret plan for Friday", backTask.getText());
        assertEquals(task.getDueAt(), backTask.getDueAt());
        assertTrue(backTask.isImportant());
        assertEquals(college.getUrl(), again.getCalendars().get(0).getUrl());
        assertEquals(45, again.getFocusMinutes());

        String file = new String(Files.readAllBytes(folder.resolve("test.db")), java.nio.charset.StandardCharsets.ISO_8859_1);
        assertFalse(file.contains("Secret plan"), "task titles are encrypted");
        assertFalse(file.contains("verysecret"), "calendar links are encrypted");
        assertFalse(file.contains("correct horse"), "the password is never stored");
    }

    @Test
    void eachAccountSeesOnlyItsOwnData() throws Exception {
        AppStore amina = new AppStore(database, account("Amina"));
        AppData aminaData = amina.load();
        aminaData.addSpace("Work");
        aminaData.setLightMode(true);
        amina.save(aminaData);

        AppStore bek = new AppStore(database, account("Bek"));
        AppData bekData = bek.load();
        assertNull(bekData.spaceNamed("Work"));
        assertFalse(bekData.isLightMode());
        bek.save(bekData);
        assertNotNull(new AppStore(database, auth.login("Amina", "correct horse".toCharArray())).load().spaceNamed("Work"));
    }

    @Test
    void taskTableJoinsListsAndSpaces() throws Exception {
        AppStore store = new AppStore(database, account("Amina"));
        AppData data = store.load();
        store.save(data);
        var rows = store.findTasks();
        assertFalse(rows.isEmpty());
        assertTrue(rows.stream().allMatch(row -> row.listName() != null && row.spaceName() != null));
        assertEquals(rows.size(), store.countByList().stream().mapToInt(r -> r.total()).sum());
    }

    @Test
    void foreignKeysAreOn() throws Exception {
        try (Connection connection = database.connect(); Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("PRAGMA foreign_keys")) {
            assertTrue(result.next());
            assertEquals(1, result.getInt(1));
        }
    }
}
