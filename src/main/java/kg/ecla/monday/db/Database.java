package kg.ecla.monday.db;

import kg.ecla.monday.storage.DataFolder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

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
                CREATE TABLE IF NOT EXISTS stickers (
                    id              TEXT NOT NULL PRIMARY KEY,
                    user_id         INTEGER NOT NULL REFERENCES users (id) ON DELETE CASCADE,
                    position        INTEGER NOT NULL,
                    type            TEXT NOT NULL CHECK (type IN ('TASK', 'NOTE', 'DRAWING')),
                    theme           TEXT NOT NULL,
                    area            TEXT NOT NULL CHECK (area IN ('MY', 'HOME', 'STUDY', 'MOODLE')),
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
                )""");
        statement.execute("""
                CREATE TABLE IF NOT EXISTS task_lists (
                    id         TEXT NOT NULL PRIMARY KEY,
                    sticker_id TEXT NOT NULL REFERENCES stickers (id) ON DELETE CASCADE,
                    name       TEXT NOT NULL
                )""");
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
        moveStudyToArea(statement);
        statement.execute("""
                CREATE TABLE IF NOT EXISTS pictures (
                    name    TEXT NOT NULL PRIMARY KEY,
                    user_id INTEGER NOT NULL REFERENCES users (id) ON DELETE CASCADE,
                    content BLOB NOT NULL -- encrypted
                )""");
    }

    /**
     * Databases (and backups) from before the four areas have a yes/no "study" column instead of
     * "area". This turns it into "area": study lists become STUDY, the rest MY. Runs only once.
     */
    private static void moveStudyToArea(Statement statement) throws SQLException {
        boolean hasStudy = false;
        try (java.sql.ResultSet columns = statement.executeQuery("PRAGMA table_info(stickers)")) {
            while (columns.next()) {
                hasStudy |= columns.getString("name").equals("study");
            }
        }
        if (!hasStudy) {
            return;
        }
        statement.execute("ALTER TABLE stickers ADD COLUMN area TEXT NOT NULL DEFAULT 'MY'"
                + " CHECK (area IN ('MY', 'HOME', 'STUDY', 'MOODLE'))");
        statement.execute("UPDATE stickers SET area = CASE WHEN study = 1 THEN 'STUDY' ELSE 'MY' END");
        statement.execute("ALTER TABLE stickers DROP COLUMN study");
    }
}
