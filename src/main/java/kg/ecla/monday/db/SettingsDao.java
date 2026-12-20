package kg.ecla.monday.db;

import kg.ecla.monday.security.Crypto;

import java.security.GeneralSecurityException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;

/** Settings as name and value. The values are encrypted: one of them is the secret calendar link. */
class SettingsDao {

    private final Crypto crypto;

    SettingsDao(Crypto crypto) {
        this.crypto = crypto;
    }

    Map<String, String> findAll(Connection connection, long userId) throws SQLException, GeneralSecurityException {
        Map<String, String> settings = new HashMap<>();
        String sql = "SELECT name, value FROM settings WHERE user_id = ?";
        try (PreparedStatement query = connection.prepareStatement(sql)) {
            query.setLong(1, userId);
            try (ResultSet row = query.executeQuery()) {
                while (row.next()) {
                    settings.put(row.getString("name"), crypto.decryptText(row.getString("value")));
                }
            }
        }
        return settings;
    }

    void save(Connection connection, long userId, Map<String, String> settings)
            throws SQLException, GeneralSecurityException {
        String sql = """
                INSERT INTO settings (user_id, name, value) VALUES (?, ?, ?)
                ON CONFLICT (user_id, name) DO UPDATE SET value = excluded.value""";
        try (PreparedStatement write = connection.prepareStatement(sql)) {
            for (Map.Entry<String, String> setting : settings.entrySet()) {
                write.setLong(1, userId);
                write.setString(2, setting.getKey());
                write.setString(3, crypto.encryptText(setting.getValue()));
                write.executeUpdate();
            }
        }
    }
}
