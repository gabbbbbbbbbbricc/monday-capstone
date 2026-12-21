package kg.ecla.monday.db;

import kg.ecla.monday.model.Space;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/** The spaces (Study, Home, Work, ...) of a user. Their names are not secret, so not encrypted. */
class SpaceDao {

    List<Space> findAll(Connection connection, long userId) throws SQLException {
        List<Space> spaces = new ArrayList<>();
        String sql = "SELECT id, name, color FROM spaces WHERE user_id = ? ORDER BY position";
        try (PreparedStatement query = connection.prepareStatement(sql)) {
            query.setLong(1, userId);
            try (ResultSet row = query.executeQuery()) {
                while (row.next()) {
                    spaces.add(new Space(row.getString("id"), row.getString("name"), row.getString("color")));
                }
            }
        }
        return spaces;
    }

    /** Inserts new spaces and updates the others. Deleting comes later, after the stickers moved. */
    void saveAll(Connection connection, long userId, List<Space> spaces) throws SQLException {
        // Names must be unique; two spaces that swap names would clash for a moment, so free them first.
        try (PreparedStatement free = connection.prepareStatement(
                "UPDATE spaces SET name = id WHERE user_id = ?")) {
            free.setLong(1, userId);
            free.executeUpdate();
        }
        String sql = """
                INSERT INTO spaces (id, user_id, position, name, color) VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (id) DO UPDATE SET position = excluded.position, name = excluded.name,
                    color = excluded.color""";
        try (PreparedStatement write = connection.prepareStatement(sql)) {
            for (int i = 0; i < spaces.size(); i++) {
                Space space = spaces.get(i);
                write.setString(1, space.getId());
                write.setLong(2, userId);
                write.setInt(3, i);
                write.setString(4, space.getName());
                write.setString(5, space.getColor());
                write.executeUpdate();
            }
        }
    }

    /** Deletes the spaces that are not in the app any more. */
    void deleteMissing(Connection connection, long userId, List<Space> spaces) throws SQLException {
        DaoHelper.deleteMissing(connection, "spaces", userId, spaces.stream().map(Space::getId).toList());
    }
}
