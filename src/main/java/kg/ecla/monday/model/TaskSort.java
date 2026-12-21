package kg.ecla.monday.model;

import java.util.Comparator;
import java.util.List;

/** How the open tasks of a list are ordered. Chosen in a list's window; the same for every list. */
public enum TaskSort {
    DEADLINE("Nearest deadline"),
    NEWEST("Newest first"),
    OLDEST("Oldest first"),
    A_TO_Z("A to Z"),
    Z_TO_A("Z to A"),
    URGENT("Urgent first"),
    IMPORTANT("Important first");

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
        // Alphabetical the way people expect: "apple" next to "Apple", Russian letters in their own order.
        java.text.Collator collator = java.text.Collator.getInstance(java.util.Locale.ROOT);
        collator.setStrength(java.text.Collator.SECONDARY);
        Comparator<TaskItem> byTitle = Comparator.comparing(TaskItem::getText, collator);
        Comparator<TaskItem> byDeadline = Comparator.comparing(TaskItem::getDueAt, Comparator.nullsLast(Comparator.naturalOrder()));
        return switch (this) {
            case DEADLINE -> open.stream().sorted(byDeadline.thenComparing(task -> !task.isImportant())).toList();
            case NEWEST -> open.reversed();
            case OLDEST -> open;
            case A_TO_Z -> open.stream().sorted(byTitle).toList();
            case Z_TO_A -> open.stream().sorted(byTitle.reversed()).toList();
            case IMPORTANT -> open.stream().sorted(Comparator.comparing((TaskItem task) -> !task.isImportant())
                    .thenComparing(task -> !task.isUrgent()).thenComparing(byDeadline)).toList();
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
