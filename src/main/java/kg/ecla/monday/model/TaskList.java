package kg.ecla.monday.model;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** A named list of tasks, such as "Housework" or "School". */
public class TaskList {

    private final String id;
    private String name;
    /** For a list made from a calendar: the course's full name (the name may be shortened). */
    private String fullName;
    private final List<TaskItem> tasks = new ArrayList<>();

    public TaskList(String name) {
        this(UUID.randomUUID().toString(), name);
    }

    /** For a list that comes from the database. */
    public TaskList(String id, String name) {
        this.id = id;
        this.name = name;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    /** The full name of a calendar course, or the name itself. */
    public String getFullName() {
        return fullName == null ? name : fullName;
    }

    /** null if the list is not from a calendar. */
    public String getCalendarName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    /** Use AppData.renameTaskSticker() instead, which keeps the history in step. */
    void setName(String name) {
        this.name = name;
    }

    /** The tasks in this list. You may add and remove items directly. */
    public List<TaskItem> getTasks() {
        return tasks;
    }

    public int countDone() {
        int count = 0;
        for (TaskItem task : tasks) {
            if (task.isDone()) {
                count++;
            }
        }
        return count;
    }
}
