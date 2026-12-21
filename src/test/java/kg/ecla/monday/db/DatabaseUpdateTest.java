package kg.ecla.monday.db;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.*;

/** A database of the version before spaces is updated by itself, without losing anything. */
class DatabaseUpdateTest {

    @TempDir Path folder;

    private static String one(Statement statement, String sql) throws SQLException {
        try (ResultSet result = statement.executeQuery(sql)) {
            StringBuilder text = new StringBuilder();
            while (result.next()) {
                text.append(result.getString(1)).append(' ');
            }
            return text.toString().strip();
        }
    }

    @Test
    void areasBecomeSpaces() throws Exception {
        Path file = folder.resolve("old.db");
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + file); Statement st = c.createStatement()) {
            st.execute("CREATE TABLE users (id INTEGER PRIMARY KEY, username TEXT NOT NULL UNIQUE, password_hash TEXT NOT NULL, key_salt TEXT NOT NULL)");
            st.execute("INSERT INTO users VALUES (1, 'amina', 'x', 'y'), (2, 'other', 'x', 'y')");
            st.execute("CREATE TABLE stickers (id TEXT NOT NULL PRIMARY KEY, user_id INTEGER NOT NULL REFERENCES users (id) ON DELETE CASCADE, position INTEGER NOT NULL, type TEXT NOT NULL, theme TEXT NOT NULL, area TEXT NOT NULL, opacity REAL NOT NULL, display_mode TEXT NOT NULL, is_open INTEGER NOT NULL, window_x REAL, window_y REAL, window_width REAL NOT NULL, window_height REAL NOT NULL, widget_width REAL NOT NULL, widget_height REAL NOT NULL, text_size TEXT NOT NULL, font TEXT NOT NULL, title TEXT NOT NULL, note_text TEXT NOT NULL, note_rich TEXT NOT NULL, pictures TEXT NOT NULL, pinned_pictures TEXT NOT NULL)");
            String row = "', 'theme-kelp', '%s', 1, 'NORMAL', 0, NULL, NULL, 400, 500, 300, 200, 'MEDIUM', 'Segoe UI', 'enc', 'enc', 'enc', '', '')";
            st.execute("INSERT INTO stickers VALUES ('s1', 1, 0, 'TASK" + row.formatted("STUDY") + ", ('s2', 1, 1, 'TASK"
                    + row.formatted("MOODLE") + ", ('s3', 1, 2, 'NOTE" + row.formatted("MY") + ", ('s4', 2, 0, 'TASK" + row.formatted("HOME"));
            st.execute("CREATE TABLE task_lists (id TEXT NOT NULL PRIMARY KEY, sticker_id TEXT NOT NULL REFERENCES stickers (id) ON DELETE CASCADE, name TEXT NOT NULL)");
            st.execute("INSERT INTO task_lists VALUES ('l1', 's1', 'Java'), ('l2', 's2', 'Databases'), ('l4', 's4', 'Home')");
            st.execute("CREATE TABLE tasks (id TEXT NOT NULL PRIMARY KEY, list_id TEXT NOT NULL REFERENCES task_lists (id) ON DELETE CASCADE, position INTEGER NOT NULL, title TEXT NOT NULL, due_at TEXT, important INTEGER NOT NULL, urgent INTEGER NOT NULL, repeat_rule TEXT NOT NULL, source_id TEXT NOT NULL, reminder_step INTEGER NOT NULL, done INTEGER NOT NULL, completed_at TEXT)");
            st.execute("INSERT INTO tasks VALUES ('t1', 'l1', 0, 'enc', NULL, 0, 0, 'NONE', '', 0, 0, NULL), ('t2', 'l2', 0, 'enc', NULL, 0, 0, 'NONE', 'moodle-1', 0, 0, NULL)");
        }

        Database database = new Database(file);
        database.createTables();
        database.createTables(); // a second start changes nothing

        try (Connection c = database.connect(); Statement st = c.createStatement()) {
            assertEquals("4/3/2", one(st, "SELECT (SELECT count(*) FROM stickers) || '/' || (SELECT count(*) FROM task_lists) || '/' || (SELECT count(*) FROM tasks)"));
            assertEquals("space_id,calendar_id", one(st, "SELECT group_concat(name) FROM pragma_table_info('stickers') WHERE name IN ('area', 'space_id', 'calendar_id')"));
            assertEquals("s1=Study,s2=Moodle,s3=My,s4=Home", one(st, "SELECT group_concat(id || '=' || name) FROM (SELECT stickers.id, spaces.name FROM stickers JOIN spaces ON spaces.id = stickers.space_id ORDER BY stickers.id)"));
            assertEquals("1:My,Home,Study,Moodle 2:My,Home,Study", one(st, "SELECT user_id || ':' || group_concat(name) FROM (SELECT * FROM spaces ORDER BY user_id, position) GROUP BY user_id"));
            assertEquals("0", one(st, "SELECT count(*) FROM pragma_foreign_key_check"));
            assertThrows(SQLException.class, () -> st.executeUpdate("UPDATE stickers SET space_id = 'nowhere' WHERE id = 's1'"));
            assertThrows(SQLException.class, () -> st.executeUpdate("DELETE FROM spaces WHERE name = 'Study'"));
        }
    }
}
