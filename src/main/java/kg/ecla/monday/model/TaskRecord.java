package kg.ecla.monday.model;

import java.time.LocalDateTime;

/** One row of the task table: a task with the names of its list and space, joined by the database. */
public record TaskRecord(String id, String title, String listName, String spaceName, LocalDateTime dueAt,
                         boolean important, boolean urgent, boolean done) {

    public boolean isOverdue(LocalDateTime now) {
        return !done && dueAt != null && dueAt.isBefore(now);
    }
}
