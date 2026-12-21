package kg.ecla.monday.db;

import kg.ecla.monday.model.ListReport;
import kg.ecla.monday.model.TaskRecord;
import kg.ecla.monday.security.Crypto;

import java.security.GeneralSecurityException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Reads the task table and the report. Only SELECTs: changes go through the other DAOs. */
class ReportDao {

    private final Crypto crypto;

    ReportDao(Crypto crypto) {
        this.crypto = crypto;
    }

    /** Every task with the names of its list and space: four tables put together with JOIN. */
    List<TaskRecord> findTasks(Connection connection, long userId) throws SQLException, GeneralSecurityException {
        String sql = """
                SELECT tasks.id, tasks.title, task_lists.name AS list_name, spaces.name AS space_name, tasks.due_at,
                       tasks.important, tasks.urgent, tasks.done
                FROM tasks
                JOIN task_lists ON task_lists.id = tasks.list_id
                JOIN stickers ON stickers.id = task_lists.sticker_id
                JOIN spaces ON spaces.id = stickers.space_id
                WHERE stickers.user_id = ?
                ORDER BY tasks.done, tasks.due_at IS NULL, tasks.due_at, task_lists.name, tasks.position""";
        List<TaskRecord> records = new ArrayList<>();
        try (PreparedStatement query = connection.prepareStatement(sql)) {
            query.setLong(1, userId);
            try (ResultSet row = query.executeQuery()) {
                while (row.next()) {
                    String dueAt = row.getString("due_at");
                    records.add(new TaskRecord(row.getString("id"), crypto.decryptText(row.getString("title")),
                            row.getString("list_name"), row.getString("space_name"), dueAt == null ? null : LocalDateTime.parse(dueAt),
                            row.getBoolean("important"), row.getBoolean("urgent"), row.getBoolean("done")));
                }
            }
        }
        return records;
    }

    /** Counts the tasks of each list. LEFT JOIN, so that a list without tasks is in the report too. */
    List<ListReport> countByList(Connection connection, long userId, LocalDateTime now) throws SQLException {
        String sql = """
                SELECT task_lists.name,
                       COUNT(tasks.id) AS total,
                       COUNT(CASE WHEN tasks.done = 1 THEN 1 END) AS done,
                       COUNT(CASE WHEN tasks.done = 0 AND tasks.due_at < ? THEN 1 END) AS overdue
                FROM task_lists
                JOIN stickers ON stickers.id = task_lists.sticker_id
                LEFT JOIN tasks ON tasks.list_id = task_lists.id
                WHERE stickers.user_id = ?
                GROUP BY task_lists.id
                ORDER BY task_lists.name""";
        List<ListReport> report = new ArrayList<>();
        try (PreparedStatement query = connection.prepareStatement(sql)) {
            query.setString(1, now.toString()); // "2026-12-24T18:00": the text order is the time order
            query.setLong(2, userId);
            try (ResultSet row = query.executeQuery()) {
                while (row.next()) {
                    report.add(new ListReport(row.getString("name"), row.getInt("total"),
                            row.getInt("done"), row.getInt("overdue")));
                }
            }
        }
        return report;
    }
}
