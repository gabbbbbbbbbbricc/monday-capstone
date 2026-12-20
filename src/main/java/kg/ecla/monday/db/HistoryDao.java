package kg.ecla.monday.db;

import kg.ecla.monday.model.CompletionRecord;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** When tasks were finished, for the statistics. Stays even after a task is deleted. */
class HistoryDao {

    List<CompletionRecord> findAll(Connection connection, long userId) throws SQLException {
        List<CompletionRecord> history = new ArrayList<>();
        String sql = "SELECT completed_at, list_name FROM history WHERE user_id = ? ORDER BY id";
        try (PreparedStatement query = connection.prepareStatement(sql)) {
            query.setLong(1, userId);
            try (ResultSet row = query.executeQuery()) {
                while (row.next()) {
                    history.add(new CompletionRecord(
                            LocalDateTime.parse(row.getString("completed_at")), row.getString("list_name")));
                }
            }
        }
        return history;
    }

    /** Entries have no id in the app, and renaming a list changes many, so all are written again. */
    void replaceAll(Connection connection, long userId, List<CompletionRecord> history) throws SQLException {
        try (PreparedStatement delete = connection.prepareStatement("DELETE FROM history WHERE user_id = ?")) {
            delete.setLong(1, userId);
            delete.executeUpdate();
        }
        String sql = "INSERT INTO history (user_id, completed_at, list_name) VALUES (?, ?, ?)";
        try (PreparedStatement insert = connection.prepareStatement(sql)) {
            for (CompletionRecord record : history) {
                insert.setLong(1, userId);
                insert.setString(2, record.completedAt().toString());
                insert.setString(3, record.listName());
                insert.executeUpdate();
            }
        }
    }
}
