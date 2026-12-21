package kg.ecla.monday.db;

import kg.ecla.monday.storage.DataFolder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

/** The SQLite database: one file in the user's home folder. Creates the tables on first use. */
public final class Database {

    private final Path file;

    public Database(Path file) {
        this.file = file;
    }

    /** The database of the app itself, in Monday's data folder. */
    public static Database open() throws SQLException {
        Database database = new Database(DataFolder.path().resolve("monday.db"));
        database.createTables();
        return database;
    }

    Path file() {
        return file.toAbsolutePath();
    }

    /** Making and restoring backups of this database. */
    public Backup backup() {
        return new Backup(this);
    }

    /** A new connection. Use it in try-with-resources, so it is always closed. */
    public Connection connect() throws SQLException {
        Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file);
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON"); // SQLite needs this for each connection
        } catch (SQLException e) {
            connection.close();
            throw e;
        }
        return connection;
    }

    public void createTables() throws SQLException {
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
        } catch (IOException e) {
            throw new SQLException("Could not create the data folder", e);
        }
        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS users (
                        id            INTEGER PRIMARY KEY,
                        username      TEXT NOT NULL UNIQUE COLLATE NOCASE,
                        password_hash TEXT NOT NULL,
                        key_salt      TEXT NOT NULL
                    )""");
            // Always exactly one row: wrong logins are counted for the app, not for a name, so
            // the lockout doesn't give away which names exist.
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS login_lock (
                        id              INTEGER PRIMARY KEY CHECK (id = 1),
                        failed_attempts INTEGER NOT NULL,
                        locked_until    INTEGER NOT NULL
                    )""");
            statement.execute("INSERT OR IGNORE INTO login_lock VALUES (1, 0, 0)");
            createDataTables(statement);
        }
    }

    /** Columns marked "encrypted" hold AES-GCM text (Base64) or bytes; only the DAOs can read them. */
    private static void createDataTables(Statement statement) throws SQLException {
        statement.execute("""
                CREATE TABLE IF NOT EXISTS settings (
                    user_id INTEGER NOT NULL REFERENCES users (id) ON DELETE CASCADE,
                    name    TEXT NOT NULL,
                    value   TEXT NOT NULL, -- encrypted
                    PRIMARY KEY (user_id, name)
                )""");
        statement.execute("""
                CREATE TABLE IF NOT EXISTS history (
                    id           INTEGER PRIMARY KEY,
                    user_id      INTEGER NOT NULL REFERENCES users (id) ON DELETE CASCADE,
                    completed_at TEXT NOT NULL,
                    list_name    TEXT NOT NULL
                )""");
        statement.execute("""
                CREATE TABLE IF NOT EXISTS spaces (
                    id       TEXT NOT NULL PRIMARY KEY,
                    user_id  INTEGER NOT NULL REFERENCES users (id) ON DELETE CASCADE,
                    position INTEGER NOT NULL,
                    name     TEXT NOT NULL,
                    color    TEXT NOT NULL,
                    UNIQUE (user_id, name)
                )""");
        statement.execute("""
                CREATE TABLE IF NOT EXISTS calendars (
                    id       TEXT NOT NULL PRIMARY KEY,
                    user_id  INTEGER NOT NULL REFERENCES users (id) ON DELETE CASCADE,
                    space_id TEXT NOT NULL REFERENCES spaces (id),
                    position INTEGER NOT NULL,
                    name     TEXT NOT NULL,
                    url      TEXT NOT NULL -- encrypted: the link opens the calendar without a password
                )""");
        statement.execute(stickersTable("stickers"));
        moveAreasToSpaces(statement);
        statement.execute("""
                CREATE TABLE IF NOT EXISTS task_lists (
                    id         TEXT NOT NULL PRIMARY KEY,
                    sticker_id TEXT NOT NULL REFERENCES stickers (id) ON DELETE CASCADE,
                    name       TEXT NOT NULL,
                    full_name  TEXT -- the course's full name, for lists made from a calendar
                )""");
        if (!hasColumn(statement, "task_lists", "full_name")) {
            statement.execute("ALTER TABLE task_lists ADD COLUMN full_name TEXT");
        }
        statement.execute("""
                CREATE TABLE IF NOT EXISTS tasks (
                    id            TEXT NOT NULL PRIMARY KEY,
                    list_id       TEXT NOT NULL REFERENCES task_lists (id) ON DELETE CASCADE,
                    position      INTEGER NOT NULL,
                    title         TEXT NOT NULL, -- encrypted
                    due_at        TEXT,
                    important     INTEGER NOT NULL,
                    urgent        INTEGER NOT NULL,
                    repeat_rule   TEXT NOT NULL,
                    source_id     TEXT NOT NULL,
                    reminder_step INTEGER NOT NULL,
                    done          INTEGER NOT NULL,
                    completed_at  TEXT
                )""");
        statement.execute("CREATE INDEX IF NOT EXISTS tasks_by_list ON tasks (list_id)");

        statement.execute("""
                CREATE TABLE IF NOT EXISTS pictures (
                    name    TEXT NOT NULL PRIMARY KEY,
                    user_id INTEGER NOT NULL REFERENCES users (id) ON DELETE CASCADE,
                    content BLOB NOT NULL -- encrypted
                )""");
    }

    /** The stickers table. Its name is a parameter so the update below can build a new one. */
    private static String stickersTable(String name) {
        return """
                CREATE TABLE IF NOT EXISTS %s (
                    id              TEXT NOT NULL PRIMARY KEY,
                    user_id         INTEGER NOT NULL REFERENCES users (id) ON DELETE CASCADE,
                    position        INTEGER NOT NULL,
                    type            TEXT NOT NULL CHECK (type IN ('TASK', 'NOTE', 'DRAWING')),
                    theme           TEXT NOT NULL,
                    space_id        TEXT NOT NULL REFERENCES spaces (id),
                    calendar_id     TEXT REFERENCES calendars (id) ON DELETE SET NULL,
                    opacity         REAL NOT NULL,
                    display_mode    TEXT NOT NULL,
                    is_open         INTEGER NOT NULL,
                    window_x        REAL,
                    window_y        REAL,
                    window_width    REAL NOT NULL,
                    window_height   REAL NOT NULL,
                    widget_width    REAL NOT NULL,
                    widget_height   REAL NOT NULL,
                    text_size       TEXT NOT NULL,
                    font            TEXT NOT NULL,
                    title           TEXT NOT NULL, -- encrypted
                    note_text       TEXT NOT NULL, -- encrypted
                    note_rich       TEXT NOT NULL, -- encrypted
                    pictures        TEXT NOT NULL,
                    pinned_pictures TEXT NOT NULL
                )""".formatted(name);
    }

    private static boolean hasColumn(Statement statement, String table, String column) throws SQLException {
        try (java.sql.ResultSet columns = statement.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (columns.next()) {
                if (columns.getString("name").equals(column)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The column that marked the four fixed areas, in the order they became spaces. */
    private static final List<String[]> OLD_AREAS = List.of(new String[] {"MY", "My", "theme-lagoon"},
            new String[] {"HOME", "Home", "theme-coral"}, new String[] {"STUDY", "Study", "theme-kelp"},
            new String[] {"MOODLE", "Moodle", "theme-jellyfish"});

    /**
     * Databases (and backups) from before spaces mark each sticker with a fixed area ("study" yes/no
     * in the oldest ones). This makes the spaces My, Home, Study (and Moodle if used) for every user
     * and builds the stickers table anew with a space_id instead. SQLite cannot change a column into
     * a foreign key, so the table is copied: new table, copy the rows, drop the old one, rename.
     * Foreign keys are off meanwhile, or dropping the old table would delete every task list.
     */
    private static void moveAreasToSpaces(Statement statement) throws SQLException {
        boolean hasArea = hasColumn(statement, "stickers", "area");
        boolean hasStudy = hasColumn(statement, "stickers", "study");
        if (!hasArea && !hasStudy) {
            return;
        }
        String area = hasArea ? "area" : "CASE WHEN study = 1 THEN 'STUDY' ELSE 'MY' END";
        statement.execute("PRAGMA foreign_keys = OFF");
        try {
            statement.execute("BEGIN");
            for (int i = 0; i < OLD_AREAS.size(); i++) {
                String[] old = OLD_AREAS.get(i);
                statement.execute("INSERT OR IGNORE INTO spaces (id, user_id, position, name, color) "
                        + "SELECT lower(hex(randomblob(16))), users.id, " + i + ", '" + old[1] + "', '" + old[2] + "' "
                        + "FROM users WHERE " + (old[0].equals("MOODLE")
                        ? "EXISTS (SELECT 1 FROM stickers WHERE stickers.user_id = users.id AND " + area + " = 'MOODLE')" : "1"));
            }
            statement.execute(stickersTable("stickers_new"));
            String name = "CASE " + area + OLD_AREAS.stream().map(old -> " WHEN '" + old[0] + "' THEN '" + old[1] + "'")
                    .reduce("", String::concat) + " ELSE 'My' END";
            statement.execute("""
                    INSERT INTO stickers_new
                    SELECT id, user_id, position, type, theme,
                           (SELECT spaces.id FROM spaces WHERE spaces.user_id = stickers.user_id AND spaces.name = %s),
                           NULL, opacity, display_mode, is_open, window_x, window_y, window_width, window_height,
                           widget_width, widget_height, text_size, font, title, note_text, note_rich, pictures,
                           pinned_pictures
                    FROM stickers""".formatted(name));
            statement.execute("DROP TABLE stickers");
            statement.execute("ALTER TABLE stickers_new RENAME TO stickers");
            try (java.sql.ResultSet broken = statement.executeQuery("PRAGMA foreign_key_check")) {
                if (broken.next()) {
                    throw new SQLException("The update to spaces left a broken link in " + broken.getString(1));
                }
            }
            statement.execute("COMMIT");
        } catch (SQLException e) {
            statement.execute("ROLLBACK");
            throw e;
        } finally {
            statement.execute("PRAGMA foreign_keys = ON");
        }
    }
}
