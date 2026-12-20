package com.example.app.model;

import java.time.LocalDateTime;

/**
 * One entry in the completion history: "a task in list X was completed at time Y".
 * The history is kept separately from the tasks, so achievements and statistics are not
 * lost when you delete completed tasks.
 */
public record CompletionRecord(LocalDateTime completedAt, String listName) {
}
