package kg.ecla.monday.ui;

import kg.ecla.monday.model.TaskItem;
import javafx.scene.control.Label;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

/** Turns deadlines into short readable text ("Today 18:00 · 5 h left"). */
final class Deadlines {

    /** Stored as the time when only a day was chosen. */
    static final LocalTime END_OF_DAY = LocalTime.of(23, 59);

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH);
    /** For dates more than half a year away, so "Jun 7" of a later year is not mistaken for this one. */
    private static final DateTimeFormatter DAY_AND_YEAR = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter TIME_24 = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter TIME_12 = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);
    /** Typed into the time field in AM/PM mode; the AM/PM button sits next to it. */
    private static final DateTimeFormatter FIELD_12 = DateTimeFormatter.ofPattern("hh:mm", Locale.ENGLISH);

    private static boolean twelveHours = false;

    private Deadlines() {
    }

    static boolean isTwelveHours() {
        return twelveHours;
    }

    /** Set from the settings: 18:00 or 6:00 PM. */
    static void setTwelveHours(boolean twelveHours) {
        Deadlines.twelveHours = twelveHours;
    }

    /** A time the way the user likes to read it. */
    static String time(LocalTime time) {
        return (twelveHours ? TIME_12 : TIME_24).format(time);
    }

    static boolean isOverdue(TaskItem task) {
        return !task.isDone() && task.getDueAt() != null && task.getDueAt().isBefore(LocalDateTime.now());
    }

    static String text(LocalDateTime dueAt) {
        long days = ChronoUnit.DAYS.between(LocalDate.now(), dueAt.toLocalDate());
        String day = days == 0 ? "Today" : days == 1 ? "Tomorrow" : days == -1 ? "Yesterday" : (Math.abs(days) <= 180 ? DAY : DAY_AND_YEAR).format(dueAt);
        return day + timeSuffix(dueAt);
    }

    private static String timeSuffix(LocalDateTime dueAt) {
        return dueAt.toLocalTime().equals(END_OF_DAY) ? "" : " " + time(dueAt.toLocalTime());
    }

    /** What to show in the time field: empty when only the day matters. */
    static String timeText(LocalDateTime dueAt) {
        if (dueAt == null || dueAt.toLocalTime().equals(END_OF_DAY)) {
            return "";
        }
        return (twelveHours ? FIELD_12 : TIME_24).format(dueAt);
    }

    /** "3 days left", "2 h left" or "late by 1 day". */
    static String timeLeft(LocalDateTime dueAt) {
        LocalDateTime now = LocalDateTime.now();
        boolean late = dueAt.isBefore(now);
        long days = Math.abs(ChronoUnit.DAYS.between(now.toLocalDate(), dueAt.toLocalDate()));
        // Rounded up, so a deadline in 59.5 minutes doesn't say "59 min left".
        long minutes = (Math.abs(ChronoUnit.SECONDS.between(now, dueAt)) + 59) / 60;
        String amount = days > 1 || days == 1 && minutes >= 24 * 60 ? days + (days == 1 ? " day" : " days")
                : minutes >= 60 ? minutes / 60 + " h" : minutes + " min";
        return late ? "late by " + amount : amount + " left";
    }

    /** A small label such as "Today 18:00 · 5 h left", coloured by how close it is. */
    static Label pill(TaskItem task) {
        Label pill = new Label(task.isDone() ? text(task.getDueAt())
                : text(task.getDueAt()) + " · " + timeLeft(task.getDueAt()));
        pill.getStyleClass().add("due-pill");
        if (isOverdue(task)) {
            pill.getStyleClass().add("overdue");
        } else if (!task.isDone() && task.getDueAt().isBefore(LocalDateTime.now().plusDays(1))) {
            pill.getStyleClass().add("soon");
        }
        return pill;
    }
}
