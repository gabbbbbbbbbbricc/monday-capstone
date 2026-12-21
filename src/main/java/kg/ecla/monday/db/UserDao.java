package kg.ecla.monday.db;

import kg.ecla.monday.model.User;
import kg.ecla.monday.security.Crypto;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.security.GeneralSecurityException;
import java.util.Optional;

/** All SQL about accounts and wrong logins. Values only ever go in through "?" placeholders. */
public class UserDao {

    /** Wrong logins in a row, and until when logging in is blocked (milliseconds since 1970). */
    public record LoginLock(int failedAttempts, long lockedUntil) {
    }

    private final Database database;

    public UserDao(Database database) {
        this.database = database;
    }

    public boolean hasUsers() throws SQLException {
        try (Connection connection = database.connect();
             PreparedStatement query = connection.prepareStatement("SELECT 1 FROM users LIMIT 1");
             ResultSet result = query.executeQuery()) {
            return result.next();
        }
    }

    public Optional<User> findByUsername(String username) throws SQLException {
        String sql = "SELECT id, username, password_hash, key_salt FROM users WHERE username = ?";
        try (Connection connection = database.connect();
             PreparedStatement query = connection.prepareStatement(sql)) {
            query.setString(1, username);
            try (ResultSet result = query.executeQuery()) {
                if (!result.next()) {
                    return Optional.empty();
                }
                return Optional.of(new User(result.getLong("id"), result.getString("username"),
                        result.getString("password_hash"), result.getString("key_salt")));
            }
        }
    }

    public void insert(String username, String passwordHash, String keySalt) throws SQLException {
        String sql = "INSERT INTO users (username, password_hash, key_salt) VALUES (?, ?, ?)";
        try (Connection connection = database.connect();
             PreparedStatement insert = connection.prepareStatement(sql)) {
            insert.setString(1, username);
            insert.setString(2, passwordHash);
            insert.setString(3, keySalt);
            insert.executeUpdate();
        }
    }

    /**
     * A new password: every encrypted value of the user is decrypted with the old key and encrypted
     * with the new one, and the new hash and key salt are stored. All of it is one transaction: if
     * anything fails, nothing is changed and the old password still works.
     */
    public void changePassword(long userId, String passwordHash, String keySalt, Crypto from, Crypto to)
            throws SQLException, GeneralSecurityException {
        try (Connection connection = database.connect()) {
            connection.setAutoCommit(false);
            try {
                String ofUser = " WHERE user_id = ?";
                reencrypt(connection, userId, from, to, false,
                        "SELECT name, value FROM settings" + ofUser,
                        "UPDATE settings SET value = ? WHERE user_id = ? AND name = ?");
                reencrypt(connection, userId, from, to, false,
                        "SELECT id, url FROM calendars" + ofUser,
                        "UPDATE calendars SET url = ? WHERE user_id = ? AND id = ?");
                reencrypt(connection, userId, from, to, false,
                        "SELECT id, title, note_text, note_rich FROM stickers" + ofUser,
                        "UPDATE stickers SET title = ?, note_text = ?, note_rich = ? WHERE user_id = ? AND id = ?");
                reencrypt(connection, userId, from, to, false,
                        "SELECT tasks.id, tasks.title FROM tasks JOIN task_lists ON task_lists.id = tasks.list_id "
                                + "JOIN stickers ON stickers.id = task_lists.sticker_id WHERE stickers.user_id = ?",
                        "UPDATE tasks SET title = ? WHERE list_id IN (SELECT task_lists.id FROM task_lists JOIN stickers "
                                + "ON stickers.id = task_lists.sticker_id WHERE stickers.user_id = ?) AND id = ?");
                reencrypt(connection, userId, from, to, true,
                        "SELECT name, content FROM pictures" + ofUser,
                        "UPDATE pictures SET content = ? WHERE user_id = ? AND name = ?");
                try (PreparedStatement update = connection.prepareStatement(
                        "UPDATE users SET password_hash = ?, key_salt = ? WHERE id = ?")) {
                    update.setString(1, passwordHash);
                    update.setString(2, keySalt);
                    update.setLong(3, userId);
                    if (update.executeUpdate() != 1) {
                        throw new SQLException("No such account");
                    }
                }
                connection.commit();
            } catch (SQLException | GeneralSecurityException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        }
    }

    /**
     * The select gives a key first, then the encrypted columns. The update sets the encrypted
     * columns, then takes the user id and the key.
     */
    private static void reencrypt(Connection connection, long userId, Crypto from, Crypto to, boolean bytes,
                                  String select, String update) throws SQLException, GeneralSecurityException {
        try (PreparedStatement query = connection.prepareStatement(select);
             PreparedStatement write = connection.prepareStatement(update)) {
            query.setLong(1, userId);
            try (ResultSet row = query.executeQuery()) {
                int columns = row.getMetaData().getColumnCount() - 1;
                while (row.next()) {
                    for (int i = 1; i <= columns; i++) {
                        if (bytes) {
                            write.setBytes(i, to.encrypt(from.decrypt(row.getBytes(i + 1))));
                        } else {
                            write.setString(i, to.encryptText(from.decryptText(row.getString(i + 1))));
                        }
                    }
                    write.setLong(columns + 1, userId);
                    write.setString(columns + 2, row.getString(1));
                    write.executeUpdate();
                }
            }
        }
    }

    public LoginLock readLock() throws SQLException {
        String sql = "SELECT failed_attempts, locked_until FROM login_lock WHERE id = 1";
        try (Connection connection = database.connect();
             PreparedStatement query = connection.prepareStatement(sql);
             ResultSet result = query.executeQuery()) {
            result.next();
            return new LoginLock(result.getInt("failed_attempts"), result.getLong("locked_until"));
        }
    }

    public void saveLock(LoginLock lock) throws SQLException {
        String sql = "UPDATE login_lock SET failed_attempts = ?, locked_until = ? WHERE id = 1";
        try (Connection connection = database.connect();
             PreparedStatement update = connection.prepareStatement(sql)) {
            update.setInt(1, lock.failedAttempts());
            update.setLong(2, lock.lockedUntil());
            update.executeUpdate();
        }
    }
}
