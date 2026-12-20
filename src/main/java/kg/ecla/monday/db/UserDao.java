package kg.ecla.monday.db;

import kg.ecla.monday.model.User;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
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
