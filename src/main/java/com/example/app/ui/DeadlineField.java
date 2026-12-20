package com.example.app.ui;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Asks for a deadline:  [ mm/dd/yy ] [ hh:mm ] [AM/PM] [calendar]. Leaving it empty means no
 * deadline. The AM/PM button is only there when the settings say so.
 */
class DeadlineField extends HBox {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("MM/dd/yy", Locale.ENGLISH);

    private final MaskField dateField = MaskField.date();
    private final MaskField timeField = MaskField.time(Deadlines.isTwelveHours());
    private final ToggleButton pmButton = new ToggleButton("PM");
    /** True after the user chose AM or PM, so Monday stops guessing. */
    private boolean pmChosen = false;
    private Runnable onFinished = () -> { };

    DeadlineField() {
        super(6);
        setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(dateField, Priority.ALWAYS);
        HBox.setHgrow(timeField, Priority.ALWAYS);

        CalendarPopup calendar = new CalendarPopup(day -> {
            dateField.setText(DATE.format(day));
            timeField.field().requestFocus();
        }, this::setTime, () -> timeField.isEmpty() ? null : readTime());
        Button calendarButton = new Button();
        calendarButton.getStyleClass().add("soft-button");
        Icons.apply(calendarButton, "icon-calendar", "Choose in the calendar");
        calendarButton.setOnAction(event -> calendar.show(this, readDate()));
        pmButton.getStyleClass().addAll("soft-button", "ampm-button");
        pmButton.setFocusTraversable(false);
        pmButton.setOnAction(event -> {
            pmChosen = true;
            showAmPm();
        });
        showAmPm();
        // Typing "a" or "p" in the time field works too.
        timeField.setOnLetter(letter -> {
            if (letter == 'a' || letter == 'p') {
                pmChosen = true;
                pmButton.setSelected(letter == 'p');
                showAmPm();
            }
        });
        getChildren().addAll(dateField, timeField);
        if (Deadlines.isTwelveHours()) {
            getChildren().add(pmButton);
        }
        getChildren().add(calendarButton);

        // Enter leads through the fields: date, time, done. An empty date skips the time.
        dateField.field().setOnAction(event -> {
            if (dateField.isEmpty()) {
                onFinished.run();
            } else {
                timeField.field().requestFocus();
            }
        });
        timeField.field().setOnAction(event -> onFinished.run());
        dateField.field().textProperty().addListener((obs, old, text) -> {
            dateField.setWrong(false);
            if (dateField.isComplete() && old.length() < text.length() && dateField.field().isFocused()) {
                timeField.field().requestFocus(); // the date is finished, go on by itself
            }
        });
        timeField.field().textProperty().addListener((obs, old, text) -> {
            timeField.setWrong(false);
            if (!pmChosen && text.length() >= 2 && old.length() < 2) {
                // A guess: 1 to 6 o'clock is more likely afternoon for a deadline.
                int hour = Integer.parseInt(text.substring(0, 2));
                pmButton.setSelected(hour == 12 || hour <= 6);
                showAmPm();
            }
        });
    }

    private void showAmPm() {
        pmButton.setText(pmButton.isSelected() ? "PM" : "AM");
    }

    private void setTime(LocalTime time) {
        if (time.equals(Deadlines.END_OF_DAY)) {
            timeField.setText(""); // an empty time means the end of the day
            return;
        }
        timeField.setText(Deadlines.timeText(LocalDate.now().atTime(time)));
        pmButton.setSelected(time.getHour() >= 12);
        pmChosen = true;
        showAmPm();
    }

    void setOnFinished(Runnable onFinished) {
        this.onFinished = onFinished;
    }

    void start() {
        dateField.field().requestFocus();
    }

    void set(LocalDateTime dueAt) {
        dateField.setText(dueAt == null ? "" : DATE.format(dueAt));
        timeField.setText(Deadlines.timeText(dueAt));
        pmButton.setSelected(dueAt != null && dueAt.getHour() >= 12);
        pmChosen = dueAt != null;
        showAmPm();
    }

    /** Marks whatever can't be understood in red and returns false. */
    boolean check() {
        boolean dateOk = dateField.isEmpty() || readDate() != null;
        boolean timeOk = readTime() != null;
        dateField.setWrong(!dateOk);
        timeField.setWrong(!timeOk);
        return dateOk && timeOk;
    }

    /** The deadline, or null for none. Only a time means today, or tomorrow if that time has passed. */
    LocalDateTime get() {
        LocalDate day = readDate();
        LocalTime time = readTime();
        if (day == null) {
            if (timeField.isEmpty()) {
                return null;
            }
            LocalDateTime today = LocalDate.now().atTime(time);
            return today.isBefore(LocalDateTime.now()) ? today.plusDays(1) : today;
        }
        return day.atTime(time);
    }

    /** Null if empty or wrong. Without a year ("12/19") it is the next such day. */
    private LocalDate readDate() {
        String digits = dateField.getText().replaceAll("\\D", "");
        if (digits.length() != 6 && digits.length() != 4) {
            return null;
        }
        try {
            int month = Integer.parseInt(digits.substring(0, 2));
            int day = Integer.parseInt(digits.substring(2, 4));
            if (digits.length() == 6) {
                return LocalDate.of(2000 + Integer.parseInt(digits.substring(4)), month, day);
            }
            LocalDate date = LocalDate.of(LocalDate.now().getYear(), month, day);
            return date.isBefore(LocalDate.now()) ? date.plusYears(1) : date;
        } catch (DateTimeException e) {
            return null; // such as 02/31
        }
    }

    /** Empty means "by the end of the day"; null means it can't be a time. */
    private LocalTime readTime() {
        String digits = timeField.getText().replaceAll("\\D", "");
        if (digits.isEmpty()) {
            return Deadlines.END_OF_DAY;
        }
        if (digits.length() != 2 && digits.length() != 4) {
            return null;
        }
        try {
            int hour = Integer.parseInt(digits.substring(0, 2));
            int minute = digits.length() == 4 ? Integer.parseInt(digits.substring(2)) : 0;
            if (Deadlines.isTwelveHours()) {
                if (hour < 1 || hour > 12) {
                    return null;
                }
                hour = hour % 12 + (pmButton.isSelected() ? 12 : 0); // 12 AM is midnight, 12 PM noon
            }
            return LocalTime.of(hour, minute);
        } catch (DateTimeException e) {
            return null; // such as 25:00
        }
    }
}
