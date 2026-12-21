package kg.ecla.monday.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** SQL shared by several DAOs. */
final class DaoHelper {

    private DaoHelper() {
    }

    /**
     * Deletes the user's rows of a table whose ids are not in keep. The table name is one of our
     * own constants, never typed by the user; the values all go through "?" placeholders.
     */
    static void deleteMissing(Connection connection, String table, long userId, List<String> keep) throws SQLException {
        Set<String> gone = new HashSet<>();
        try (PreparedStatement query = connection.prepareStatement("SELECT id FROM " + table + " WHERE user_id = ?")) {
            query.setLong(1, userId);
            try (ResultSet row = query.executeQuery()) {
                while (row.next()) {
                    gone.add(row.getString("id"));
                }
            }
        }
        keep.forEach(gone::remove);
        try (PreparedStatement delete = connection.prepareStatement("DELETE FROM " + table + " WHERE id = ?")) {
            for (String id : gone) {
                delete.setString(1, id);
                delete.executeUpdate();
            }
        }
    }
}
