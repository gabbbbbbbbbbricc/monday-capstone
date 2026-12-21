package kg.ecla.monday.db;

import org.sqlite.SQLiteConfig;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

/**
 * Copies the whole database into one file and back, with SQLite's own "backup to" and
 * "restore from". The copy is byte for byte, so what is encrypted stays encrypted: a backup can
 * only be read with the password the account had when the backup was made.
 */
public final class Backup {

    /** A backup that could not be made or used. The message is meant for the user. */
    public static class BackupException extends Exception {
        public BackupException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /** The current data is copied here before a restore, so a wrong restore can be undone. */
    public static final String BEFORE_RESTORE = "monday-before-restore.db";

    private static final List<String> TABLES = List.of(
            "users", "login_lock", "settings", "history", "stickers", "task_lists", "tasks", "pictures");

    private final Database database;

    Backup(Database database) {
        this.database = database;
    }

    /** Writes a copy of the database to the file. An existing file is replaced. */
    public void saveTo(Path target) throws BackupException {
        Path file = target.toAbsolutePath();
        refuseOwnFile(file);
        // First into a temporary file next to it: if anything goes wrong, the old file stays as it was.
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        try (Connection connection = database.connect(); Statement statement = connection.createStatement()) {
            Files.deleteIfExists(temp);
            statement.executeUpdate("backup to " + quoted(temp));
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (SQLException | IOException e) {
            deleteQuietly(temp);
            throw new BackupException("The backup could not be written there. Try another folder.", e);
        }
    }

    /**
     * Replaces the whole database with the backup. The current state is kept as BEFORE_RESTORE in
     * the data folder first. Afterwards nobody may keep using the data of before: log out.
     */
    public void restoreFrom(Path source) throws BackupException {
        Path file = source.toAbsolutePath();
        refuseOwnFile(file);
        checkIsMondayBackup(file);
        saveTo(database.file().resolveSibling(BEFORE_RESTORE));
        try (Connection connection = database.connect(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("restore from " + quoted(file));
        } catch (SQLException e) {
            throw new BackupException("The backup could not be restored. Your data was not changed.", e);
        }
        try {
            database.createTables(); // a backup of an older version may lack newer tables
        } catch (SQLException e) {
            throw new BackupException("The backup was restored, but could not be updated.", e);
        }
    }

    /** Opens the file read-only and looks for Monday's tables and an account. */
    private static void checkIsMondayBackup(Path file) throws BackupException {
        SQLiteConfig readOnly = new SQLiteConfig();
        readOnly.setReadOnly(true); // a file that doesn't exist is then not created either
        String sql = "SELECT name FROM sqlite_master WHERE type = 'table'";
        try (Connection connection = readOnly.createConnection("jdbc:sqlite:" + file);
             Statement statement = connection.createStatement()) {
            List<String> tables = new java.util.ArrayList<>();
            try (ResultSet row = statement.executeQuery(sql)) {
                while (row.next()) {
                    tables.add(row.getString("name"));
                }
            }
            if (!tables.containsAll(TABLES)) {
                throw new SQLException("Tables are missing");
            }
            try (ResultSet row = statement.executeQuery("SELECT COUNT(*) FROM users")) {
                if (!row.next() || row.getInt(1) == 0) {
                    throw new SQLException("No account");
                }
            }
        } catch (SQLException e) {
            throw new BackupException("This file is not a Monday backup.", e);
        }
    }

    private void refuseOwnFile(Path file) throws BackupException {
        try {
            if (Files.exists(file) && Files.isSameFile(file, database.file())) {
                throw new BackupException("This is the file Monday is using right now. Choose another one.", null);
            }
        } catch (IOException e) {
            throw new BackupException("This file can't be used.", e);
        }
    }

    /** The command reads the path between double quotes, and Windows paths never contain one. */
    private static String quoted(Path file) throws SQLException {
        String path = file.toString();
        if (path.contains("\"")) {
            throw new SQLException("A path with a double quote can't be used");
        }
        return "\"" + path + "\"";
    }

    private static void deleteQuietly(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            System.err.println("Could not delete " + file + ": " + e.getMessage());
        }
    }
}
