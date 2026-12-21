package kg.ecla.monday.model;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The seven orders of a task list. Tasks are stored in the order they were added. */
class TaskSortTest {

    private static List<TaskItem> tasks() {
        TaskItem first = new TaskItem("banana");
        TaskItem urgent = new TaskItem("Cherry");
        urgent.setUrgent(true);
        TaskItem soon = new TaskItem("apple");
        soon.setDueAt(LocalDateTime.now().plusHours(2));
        TaskItem important = new TaskItem("date");
        important.setImportant(true);
        important.setDueAt(LocalDateTime.now().plusDays(3));
        TaskItem done = new TaskItem("done-1", "Already done", true, LocalDateTime.now());
        return List.of(first, urgent, soon, important, done);
    }

    private static List<String> order(TaskSort sort) {
        return sort.openTasks(tasks()).stream().map(TaskItem::getText).toList();
    }

    @Test
    void ordersAndDoneTasksLeftOut() {
        assertEquals(List.of("apple", "date", "banana", "Cherry"), order(TaskSort.DEADLINE));
        assertEquals(List.of("date", "apple", "Cherry", "banana"), order(TaskSort.NEWEST));
        assertEquals(List.of("banana", "Cherry", "apple", "date"), order(TaskSort.OLDEST));
        assertEquals(List.of("apple", "banana", "Cherry", "date"), order(TaskSort.A_TO_Z), "capital letters don't jump ahead");
        assertEquals(List.of("date", "Cherry", "banana", "apple"), order(TaskSort.Z_TO_A));
        assertEquals("Cherry", order(TaskSort.URGENT).get(0));
        assertEquals("date", order(TaskSort.IMPORTANT).get(0));
    }

    @Test
    void unknownSavedNameGivesTheDefault() {
        assertEquals(TaskSort.DEADLINE, TaskSort.of("SOMETHING_OLD"));
        assertEquals(TaskSort.A_TO_Z, TaskSort.of("A_TO_Z"));
    }
}
