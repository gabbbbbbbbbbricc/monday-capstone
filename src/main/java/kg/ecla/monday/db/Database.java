package kg.ecla.monday.db;

import kg.ecla.monday.storage.StickerStorage;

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
        Database database = new Database(StickerStorage.dataFolder().resolve("monday.db"));
        database.createTables();
        return database;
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
        }
    }
}
