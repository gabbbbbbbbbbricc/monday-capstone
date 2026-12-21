package kg.ecla.monday.model;

import java.time.LocalDateTime;

/** One row of the task table: a task together with the name of its list, joined by the database. */
public record TaskRecord(String id, String title, String listName, ListArea area, LocalDateTime dueAt,
                         boolean important, boolean urgent, boolean done) {

    public boolean isOverdue(LocalDateTime now) {
        return !done && dueAt != null && dueAt.isBefore(now);
    }
}
