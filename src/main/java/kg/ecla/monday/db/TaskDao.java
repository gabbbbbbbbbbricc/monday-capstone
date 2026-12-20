package kg.ecla.monday.db;

import kg.ecla.monday.model.Repeat;
import kg.ecla.monday.model.TaskItem;
import kg.ecla.monday.model.TaskList;
import kg.ecla.monday.security.Crypto;

import java.security.GeneralSecurityException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The tasks. Their titles are encrypted here, so the rest of the app only sees normal text. */
class TaskDao {

    private final Crypto crypto;

    TaskDao(Crypto crypto) {
        this.crypto = crypto;
    }

    /** Puts every task of the user into its list. The lists are found by their id. */
    void loadInto(Connection connection, long userId, Map<String, TaskList> lists)
            throws SQLException, GeneralSecurityException {
        String sql = """
                SELECT tasks.*
                FROM tasks
                JOIN task_lists ON task_lists.id = tasks.list_id
                JOIN stickers ON stickers.id = task_lists.sticker_id
                WHERE stickers.user_id = ?
                ORDER BY tasks.position""";
        try (PreparedStatement query = connection.prepareStatement(sql)) {
            query.setLong(1, userId);
            try (ResultSet row = query.executeQuery()) {
                while (row.next()) {
                    lists.get(row.getString("list_id")).getTasks().add(read(row));
                }
            }
        }
    }

    private TaskItem read(ResultSet row) throws SQLException, GeneralSecurityException {
        TaskItem task = new TaskItem(row.getString("id"), crypto.decryptText(row.getString("title")),
                row.getBoolean("done"), time(row.getString("completed_at")));
        task.setDueAt(time(row.getString("due_at")));
        task.setRemindersShown(row.getInt("reminder_step")); // after the deadline, which resets it
        task.setImportant(row.getBoolean("important"));
        task.setUrgent(row.getBoolean("urgent"));
        task.setRepeat(Repeat.fromName(row.getString("repeat_rule")));
        task.setSourceId(row.getString("source_id"));
        return task;
    }

    /** Makes the table the same as the list: deletes removed tasks, then inserts or updates the others. */
    void saveList(Connection connection, TaskList list) throws SQLException, GeneralSecurityException {
        deleteMissing(connection, list);
        List<TaskItem> tasks = list.getTasks();
        for (int i = 0; i < tasks.size(); i++) {
            save(connection, list.getId(), i, tasks.get(i));
        }
    }

    private static void deleteMissing(Connection connection, TaskList list) throws SQLException {
        Set<String> gone = new HashSet<>();
        try (PreparedStatement query = connection.prepareStatement("SELECT id FROM tasks WHERE list_id = ?")) {
            query.setString(1, list.getId());
            try (ResultSet row = query.executeQuery()) {
                while (row.next()) {
                    gone.add(row.getString("id"));
                }
            }
        }
        list.getTasks().forEach(task -> gone.remove(task.getId()));
        try (PreparedStatement delete = connection.prepareStatement("DELETE FROM tasks WHERE id = ?")) {
            for (String id : gone) {
                delete.setString(1, id);
                delete.executeUpdate();
            }
        }
    }

    private void save(Connection connection, String listId, int position, TaskItem task)
            throws SQLException, GeneralSecurityException {
        String sql = """
                INSERT INTO tasks (id, list_id, position, title, due_at, important, urgent,
                    repeat_rule, source_id, reminder_step, done, completed_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (id) DO UPDATE SET
                    list_id = excluded.list_id, position = excluded.position, title = excluded.title,
                    due_at = excluded.due_at, important = excluded.important, urgent = excluded.urgent,
                    repeat_rule = excluded.repeat_rule, source_id = excluded.source_id,
                    reminder_step = excluded.reminder_step, done = excluded.done,
                    completed_at = excluded.completed_at""";
        try (PreparedStatement write = connection.prepareStatement(sql)) {
            write.setString(1, task.getId());
            write.setString(2, listId);
            write.setInt(3, position);
            write.setString(4, crypto.encryptText(task.getText()));
            write.setString(5, text(task.getDueAt()));
            write.setBoolean(6, task.isImportant());
            write.setBoolean(7, task.isUrgent());
            write.setString(8, task.getRepeat().name());
            write.setString(9, task.getSourceId());
            write.setInt(10, task.getRemindersShown());
            write.setBoolean(11, task.isDone());
            write.setString(12, text(task.getCompletedAt()));
            write.executeUpdate();
        }
    }

    private static LocalDateTime time(String text) {
        return text == null ? null : LocalDateTime.parse(text);
    }

    private static String text(LocalDateTime time) {
        return time == null ? null : time.toString();
    }
}
