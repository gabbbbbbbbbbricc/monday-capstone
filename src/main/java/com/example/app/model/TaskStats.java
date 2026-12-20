package com.example.app.model;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Progress, statistics and achievements, calculated from the current data.
 * Create a new TaskStats whenever you want fresh numbers; it's quick.
 *
 * - "Progress" counts the tasks that exist right now (done / total).
 * - "Activity" (per day, streaks, most active list) uses the completion history,
 *   so it still counts tasks you have since deleted.
 */
public class TaskStats {

    /** Progress of one list name (lists with the same name on different stickers are combined). */
    public record ListProgress(String name, int done, int total) {
        public double fraction() {
            return total == 0 ? 0 : (double) done / total;
        }
    }

    /** progress is shown on locked ones, such as "12 / 25"; empty when there is nothing to count. */
    public record Achievement(String title, String description, boolean unlocked, String progress) {
    }

    private static Achievement count(String title, String description, int have, int need) {
        return new Achievement(title, description, have >= need, Math.min(have, need) + " / " + need);
    }

    private static Achievement once(String title, String description, boolean unlocked) {
        return new Achievement(title, description, unlocked, "");
    }

    private int totalTasks;
    private int doneTasks;
    private final Map<String, int[]> listCounts = new LinkedHashMap<>(); // name -> {done, total}
    private final Map<LocalDate, Integer> completionsPerDay = new HashMap<>();
    private final Map<String, Integer> completionsPerList = new HashMap<>();
    private final int completedEver;
    private int notes;
    private int sketches;
    private int taskLists;
    private int importantDone;
    private int earlyDone;
    private boolean earlyBird;
    private boolean nightOwl;
    private boolean weekend;

    public TaskStats(AppData data) {
        for (Sticker sticker : data.getStickers()) {
            for (TaskList list : sticker.getTaskLists()) {
                int[] counts = listCounts.computeIfAbsent(list.getName(), name -> new int[2]);
                counts[0] += list.countDone();
                counts[1] += list.getTasks().size();
                doneTasks += list.countDone();
                totalTasks += list.getTasks().size();
            }
        }
        for (CompletionRecord record : data.getHistory()) {
            completionsPerDay.merge(record.completedAt().toLocalDate(), 1, Integer::sum);
            completionsPerList.merge(record.listName(), 1, Integer::sum);
        }
        completedEver = data.getHistory().size();

        java.util.Set<String> listNames = new java.util.HashSet<>();
        java.util.Set<LocalDate> saturdays = new java.util.HashSet<>();
        for (Sticker sticker : data.getStickers()) {
            switch (sticker.getType()) {
                case NOTE -> notes += sticker.getNoteText().isBlank() ? 0 : 1;
                case DRAWING -> sketches += sticker.getDrawing() == null ? 0 : 1;
                case TASK -> sticker.getTaskLists().forEach(list -> listNames.add(list.getName()));
            }
            for (TaskList list : sticker.getTaskLists()) {
                for (TaskItem task : list.getTasks()) {
                    if (task.isDone() && task.isImportant()) {
                        importantDone++;
                    }
                    if (task.isDone() && task.getDueAt() != null && task.getCompletedAt() != null
                            && task.getCompletedAt().isBefore(task.getDueAt().minusDays(1))) {
                        earlyDone++;
                    }
                }
            }
        }
        taskLists = listNames.size();
        for (CompletionRecord record : data.getHistory()) {
            int hour = record.completedAt().getHour();
            earlyBird |= hour >= 4 && hour < 8;
            nightOwl |= hour >= 23 || hour < 4;
            LocalDate day = record.completedAt().toLocalDate();
            if (day.getDayOfWeek() == java.time.DayOfWeek.SATURDAY) {
                saturdays.add(day);
            }
        }
        for (LocalDate saturday : saturdays) {
            weekend |= completionsPerDay.containsKey(saturday.plusDays(1));
        }
    }

    public int getTotalTasks() {
        return totalTasks;
    }

    public int getDoneTasks() {
        return doneTasks;
    }

    /** Share of current tasks that are done, from 0.0 to 1.0. */
    public double completionRate() {
        return totalTasks == 0 ? 0 : (double) doneTasks / totalTasks;
    }

    public List<ListProgress> listProgress() {
        List<ListProgress> result = new ArrayList<>();
        for (Map.Entry<String, int[]> entry : listCounts.entrySet()) {
            result.add(new ListProgress(entry.getKey(), entry.getValue()[0], entry.getValue()[1]));
        }
        return result;
    }

    public int completedOn(LocalDate day) {
        return completionsPerDay.getOrDefault(day, 0);
    }

    /** Days in a row (ending today, or yesterday if nothing is done yet today) with at least one completed task. */
    public int currentStreak() {
        LocalDate day = LocalDate.now();
        if (completedOn(day) == 0) {
            day = day.minusDays(1); // today isn't over yet, so the streak is still alive
        }
        int streak = 0;
        while (completedOn(day) > 0) {
            streak++;
            day = day.minusDays(1);
        }
        return streak;
    }

    /** The longest run of consecutive active days ever. */
    public int longestStreak() {
        List<LocalDate> days = new ArrayList<>(completionsPerDay.keySet());
        Collections.sort(days);
        int best = 0;
        int run = 0;
        LocalDate previous = null;
        for (LocalDate day : days) {
            run = (previous != null && previous.plusDays(1).equals(day)) ? run + 1 : 1;
            best = Math.max(best, run);
            previous = day;
        }
        return best;
    }

    /** Most tasks completed on a single day. */
    public int bestDay() {
        int best = 0;
        for (int count : completionsPerDay.values()) {
            best = Math.max(best, count);
        }
        return best;
    }

    /** The list with the most completed tasks in the history. */
    public String mostActiveList() {
        String best = "None yet";
        int bestCount = 0;
        for (Map.Entry<String, Integer> entry : completionsPerList.entrySet()) {
            if (entry.getValue() > bestCount) {
                best = entry.getKey();
                bestCount = entry.getValue();
            }
        }
        return best;
    }

    /** Average completions per day over the 7 days before today. */
    public double averagePerDayLastWeek() {
        LocalDate today = LocalDate.now();
        int sum = 0;
        for (int i = 1; i <= 7; i++) {
            sum += completedOn(today.minusDays(i));
        }
        return sum / 7.0;
    }

    private boolean anyListCleared() {
        for (int[] counts : listCounts.values()) {
            if (counts[1] > 0 && counts[0] == counts[1]) {
                return true;
            }
        }
        return false;
    }

    /** Milestones. Each one is unlocked or still locked. */
    public List<Achievement> achievements() {
        return List.of(
                count("First Step", "Complete your first task", completedEver, 1),
                count("High Five", "Complete 5 tasks", completedEver, 5),
                count("Making Waves", "Complete 10 tasks", completedEver, 10),
                count("Task Master", "Complete 25 tasks", completedEver, 25),
                count("School of Fish", "Complete 50 tasks", completedEver, 50),
                count("Whale of a Job", "Complete 100 tasks", completedEver, 100),
                count("Deep Sea Legend", "Complete 250 tasks", completedEver, 250),
                once("List Cleared", "Finish every task in a list", anyListCleared()),
                count("Busy Day", "Complete 5 tasks in one day", bestDay(), 5),
                count("Tidal Wave", "Complete 10 tasks in one day", bestDay(), 10),
                count("On a Roll", "Complete tasks 3 days in a row", longestStreak(), 3),
                count("Week Warrior", "Complete tasks 7 days in a row", longestStreak(), 7),
                count("Long Migration", "Complete tasks 30 days in a row", longestStreak(), 30),
                count("Ahead of the Tide", "Finish 5 tasks more than a day before their deadline", earlyDone, 5),
                count("First Things First", "Finish 10 important tasks", importantDone, 10),
                once("Early Bird", "Complete a task before 8 in the morning", earlyBird),
                once("Night Swimmer", "Complete a task after 11 at night", nightOwl),
                once("Weekend Wave", "Complete tasks on a Saturday and the Sunday after", weekend),
                count("Organised Ocean", "Have 5 task lists", taskLists, 5),
                count("Message in a Bottle", "Write 3 notes", notes, 3),
                count("Sea Painter", "Make 3 sketches", sketches, 3));
    }
}
