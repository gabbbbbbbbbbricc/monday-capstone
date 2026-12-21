package kg.ecla.monday.model;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * One task: its text, an optional deadline, and whether it is important or done.
 * When it is ticked we also remember WHEN, so the statistics can count tasks per day.
 * To tick or untick a task, use AppData.setTaskDone(), which also updates the history.
 */
public class TaskItem {

    private final String id;           // never changes, so the database can find the task again
    private String text;
    private boolean important;
    private boolean urgent;
    private Repeat repeat = Repeat.NONE;
    private String sourceId = "";      // id in the college calendar; empty for your own tasks
    /** After ticking a repeating task: the new task for next time, and the rhythm it took over. */
    private TaskItem next;
    private Repeat repeatBefore;
    private LocalDateTime dueAt;       // null = no deadline; 23:59 = "that day, no exact time"
    private int remindersShown;        // 0 = none yet, 1 = "3 days" passed, 2 = "a day", 3 = "an hour"
    private boolean done;
    private LocalDateTime completedAt; // null while the task is not done

    public TaskItem(String text) {
        this(UUID.randomUUID().toString(), text, false, null);
    }

    /** A done copy of the task, with the time it was finished (for tasks read from elsewhere). */
    public static TaskItem finished(TaskItem task, LocalDateTime completedAt) {
        TaskItem done = new TaskItem(task.id, task.text, true, completedAt);
        done.important = task.important;
        done.urgent = task.urgent;
        done.repeat = task.repeat;
        done.sourceId = task.sourceId;
        done.dueAt = task.dueAt;
        done.remindersShown = task.remindersShown;
        return done;
    }

    /** For a task that comes from the database. */
    public TaskItem(String id, String text, boolean done, LocalDateTime completedAt) {
        this.id = id;
        this.text = text;
        this.done = done;
        this.completedAt = done ? completedAt : null;
    }

    public String getId() {
        return id;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public boolean isImportant() {
        return important;
    }

    public void setImportant(boolean important) {
        this.important = important;
    }

    public boolean isUrgent() {
        return urgent;
    }

    public void setUrgent(boolean urgent) {
        this.urgent = urgent;
    }

    public Repeat getRepeat() {
        return repeat;
    }

    public void setRepeat(Repeat repeat) {
        this.repeat = repeat;
    }

    public String getSourceId() {
        return sourceId;
    }

    public void setSourceId(String sourceId) {
        this.sourceId = sourceId;
    }

    /** Hands the rhythm over to a new task with the next deadline, or returns null if it doesn't repeat. */
    TaskItem startNext(LocalDateTime now) {
        if (repeat == Repeat.NONE || dueAt == null) {
            return null;
        }
        next = new TaskItem(text);
        next.important = important;
        next.urgent = urgent;
        next.repeat = repeat;
        next.dueAt = repeat.next(dueAt, now);
        repeatBefore = repeat;
        repeat = Repeat.NONE;
        return next;
    }

    /** Undoes startNext(): returns the task to remove again, or null. */
    TaskItem takeBackNext() {
        TaskItem task = next;
        if (task != null && !task.isDone()) {
            repeat = repeatBefore;
            next = null;
            return task;
        }
        return null;
    }

    public LocalDateTime getDueAt() {
        return dueAt;
    }

    /** Sets or (with null) removes the deadline. A changed deadline is reminded about again. */
    public void setDueAt(LocalDateTime dueAt) {
        if (dueAt == null || !dueAt.equals(this.dueAt)) {
            remindersShown = 0;
        }
        this.dueAt = dueAt;
    }

    public int getRemindersShown() {
        return remindersShown;
    }

    public void setRemindersShown(int remindersShown) {
        this.remindersShown = remindersShown;
    }

    public boolean isDone() {
        return done;
    }

    /** When the task was ticked, or null (not done, or done before timestamps existed). */
    public LocalDateTime getCompletedAt() {
        return completedAt;
    }

    void markDone(LocalDateTime when) {
        done = true;
        completedAt = when;
    }

    void markNotDone() {
        done = false;
        completedAt = null;
    }
}
