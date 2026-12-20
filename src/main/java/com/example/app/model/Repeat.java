package com.example.app.model;

import java.time.LocalDateTime;

/** How often a task comes back after it is done. */
public enum Repeat {

    NONE("Once"),
    DAILY("Every day"),
    WEEKLY("Every week"),
    MONTHLY("Every month");

    private final String title;

    Repeat(String title) {
        this.title = title;
    }

    public String getTitle() {
        return title;
    }

    /** The first date after "now" in this rhythm, counted from the old deadline. */
    LocalDateTime next(LocalDateTime dueAt, LocalDateTime now) {
        LocalDateTime next = dueAt;
        // Counting from the original date keeps "the 31st" from turning into "the 28th" for good.
        for (int i = 1; next.equals(dueAt) || !next.isAfter(now); i++) {
            next = switch (this) {
                case DAILY -> dueAt.plusDays(i);
                case WEEKLY -> dueAt.plusWeeks(i);
                case MONTHLY -> dueAt.plusMonths(i);
                case NONE -> throw new IllegalStateException("This task does not repeat");
            };
        }
        return next;
    }

    public static Repeat fromName(String name) {
        for (Repeat repeat : values()) {
            if (repeat.name().equals(name)) {
                return repeat;
            }
        }
        return NONE;
    }
}
