package kg.ecla.monday.model;

import java.util.Comparator;
import java.util.List;

/** How the open tasks of a list are ordered. Chosen in a list's window; the same for every list. */
public enum TaskSort {
    DEADLINE("Nearest deadline"),
    NEWEST("Newest first"),
    URGENT("Urgent first");

    private final String label;

    TaskSort(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** The tasks that are not done yet, in this order. Tasks are added at the end of the list. */
    public List<TaskItem> openTasks(List<TaskItem> tasks) {
        List<TaskItem> open = tasks.stream().filter(task -> !task.isDone()).toList();
        Comparator<TaskItem> byDeadline = Comparator.comparing(TaskItem::getDueAt, Comparator.nullsLast(Comparator.naturalOrder()));
        return switch (this) {
            case DEADLINE -> open.stream().sorted(byDeadline.thenComparing(task -> !task.isImportant())).toList();
            case NEWEST -> open.reversed();
            case URGENT -> open.stream().sorted(Comparator.comparing((TaskItem task) -> !task.isUrgent())
                    .thenComparing(task -> !task.isImportant()).thenComparing(byDeadline)).toList();
        };
    }

    /** Reads a saved name; anything unknown gives the default. */
    public static TaskSort of(String name) {
        for (TaskSort sort : values()) {
            if (sort.name().equals(name)) {
                return sort;
            }
        }
        return DEADLINE;
    }
}
