package com.example.app.ui;

import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.time.temporal.TemporalAdjusters;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * A calendar made for getting to a date quickly: shortcuts for the usual days on top. A click
 * on the month's name shows the whole year at once, another click twelve years to pick from. The mouse wheel does nothing on purpose: it
 * used to fly through the months far too easily. It doesn't go back before this month either.
 */
class CalendarPopup {

    private final Consumer<LocalDate> onDay;
    private final VBox box = new VBox(8);
    private final ContextMenu popup;
    private final Consumer<LocalTime> onTime;
    /** The time in the deadline field, or null if there is none yet. */
    private final Supplier<LocalTime> currentTime;
    private final VBox times = new VBox(6);
    private LocalDate selected;
    private YearMonth month = YearMonth.now();
    /** Days of a month, the months of a year, or twelve years to choose from. */
    private enum View { DAYS, MONTHS, YEARS }
    private View view = View.DAYS;
    /** The first of the twelve years shown in the years view. */
    private int firstYear;
    /** This month, or the month of an old deadline that is being changed. */
    private YearMonth earliest = YearMonth.now();

    CalendarPopup(Consumer<LocalDate> onDay, Consumer<LocalTime> onTime, Supplier<LocalTime> currentTime) {
        this.onDay = onDay;
        this.onTime = onTime;
        this.currentTime = currentTime;
        box.getStyleClass().add("calendar");
        box.setOnScroll(event -> event.consume());
        times.getStyleClass().add("calendar-times");

        CustomMenuItem item = new CustomMenuItem(new VBox(8, box, times), false);
        item.getStyleClass().add("volume-item");
        popup = new ContextMenu(item);
    }

    void show(Node owner, LocalDate current) {
        selected = current;
        month = YearMonth.from(current == null ? LocalDate.now() : current);
        earliest = month.isBefore(YearMonth.now()) ? month : YearMonth.now();
        view = View.DAYS;
        render();
        renderTimes();
        popup.show(owner, Side.BOTTOM, 0, 4);
    }

    private void turn(int steps) {
        switch (view) {
            case DAYS -> month = month.plusMonths(steps);
            case MONTHS -> month = month.plusYears(steps);
            case YEARS -> firstYear = Math.max(earliest.getYear(), firstYear + 12 * steps);
        }
        if (month.isBefore(earliest)) {
            month = view == View.MONTHS ? YearMonth.of(earliest.getYear(), month.getMonthValue()) : earliest;
        }
        render();
    }

    private void render() {
        LocalDate today = LocalDate.now();
        HBox shortcuts = new HBox(4,
                shortcut("Today", today),
                shortcut("Tomorrow", today.plusDays(1)),
                shortcut("Friday", today.with(TemporalAdjusters.nextOrSame(DayOfWeek.FRIDAY))),
                shortcut("Monday", today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))));

        String title = switch (view) {
            case DAYS -> month.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + month.getYear();
            case MONTHS -> String.valueOf(month.getYear());
            case YEARS -> firstYear + " \u2013 " + (firstYear + 11);
        };
        Button name = button(title, "calendar-month", () -> {
            switch (view) {
                case DAYS -> view = View.MONTHS;
                case MONTHS -> {
                    view = View.YEARS;
                    firstYear = Math.max(earliest.getYear(), month.getYear() - 4);
                }
                case YEARS -> view = View.DAYS;
            }
            render();
        });
        name.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(name, Priority.ALWAYS);
        Button previous = button("\u2039", "calendar-arrow", () -> turn(-1));
        previous.setDisable(switch (view) {
            case DAYS -> !month.isAfter(earliest);
            case MONTHS -> month.getYear() <= earliest.getYear();
            case YEARS -> firstYear <= earliest.getYear();
        });
        previous.setAccessibleText(view == View.DAYS ? "Previous month" : view == View.MONTHS ? "Previous year" : "Earlier years");
        Button next = button("\u203a", "calendar-arrow", () -> turn(1));
        next.setAccessibleText(view == View.DAYS ? "Next month" : view == View.MONTHS ? "Next year" : "Later years");
        HBox header = new HBox(4, previous, name, next);
        header.setAlignment(Pos.CENTER);

        box.getChildren().setAll(shortcuts, header, switch (view) {
            case DAYS -> days(today);
            case MONTHS -> months();
            case YEARS -> years();
        });
    }

    /**
     * Hours on one row, minutes on the next: first an hour, then, if wanted, the minutes.
     * Clicking a time keeps the calendar open, so both can be picked.
     */
    private void renderTimes() {
        LocalTime now = currentTime.get();
        boolean hasTime = now != null && !now.equals(Deadlines.END_OF_DAY);
        FlowPane hours = new FlowPane(4, 4);
        for (int hour : new int[] {9, 12, 15, 18, 21}) {
            LocalTime time = LocalTime.of(hour, hasTime ? now.getMinute() : 0);
            Button button = button(Deadlines.time(LocalTime.of(hour, 0)), "calendar-chip", () -> pickTime(time));
            if (hasTime && now.getHour() == hour) {
                button.getStyleClass().add("chosen");
            }
            hours.getChildren().add(button);
        }
        Button endOfDay = button("End of day", "calendar-chip", () -> pickTime(Deadlines.END_OF_DAY));
        if (now != null && now.equals(Deadlines.END_OF_DAY)) {
            endOfDay.getStyleClass().add("chosen");
        }
        hours.getChildren().add(endOfDay);
        FlowPane minutes = new FlowPane(4, 4);
        for (int minute : new int[] {0, 15, 30, 45}) {
            Button button = button(String.format(":%02d", minute), "calendar-chip", () -> {
                LocalTime base = currentTime.get();
                int hour = base == null || base.equals(Deadlines.END_OF_DAY) ? 12 : base.getHour();
                pickTime(LocalTime.of(hour, minute));
            });
            if (hasTime && now.getMinute() == minute) {
                button.getStyleClass().add("chosen");
            }
            minutes.getChildren().add(button);
        }
        times.getChildren().setAll(timeRow("Time", hours), timeRow("Minutes", minutes));
    }

    private static HBox timeRow(String name, FlowPane chips) {
        Label label = new Label(name);
        label.getStyleClass().add("calendar-weekday");
        label.setMinWidth(54);
        HBox row = new HBox(6, label, chips);
        row.setAlignment(Pos.CENTER_LEFT);
        chips.setPrefWrapLength(250);
        return row;
    }

    private void pickTime(LocalTime time) {
        onTime.accept(time);
        renderTimes();
    }

    private Button shortcut(String text, LocalDate day) {
        return button(text, "calendar-chip", () -> choose(day));
    }

    private GridPane months() {
        GridPane grid = new GridPane(4, 4);
        for (int i = 1; i <= 12; i++) {
            YearMonth choice = YearMonth.of(month.getYear(), i);
            Button button = button(choice.getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
                    "calendar-month-choice", () -> {
                        month = choice.isBefore(earliest) ? earliest : choice;
                        view = View.DAYS;
                        render();
                    });
            if (choice.equals(YearMonth.now())) {
                button.getStyleClass().add("today");
            }
            grid.add(button, (i - 1) % 3, (i - 1) / 3);
        }
        return grid;
    }

    private GridPane years() {
        GridPane grid = new GridPane(4, 4);
        for (int i = 0; i < 12; i++) {
            int year = firstYear + i;
            Button button = button(String.valueOf(year), "calendar-month-choice", () -> {
                month = YearMonth.of(year, month.getMonthValue());
                if (month.isBefore(earliest)) {
                    month = earliest;
                }
                view = View.MONTHS;
                render();
            });
            if (year == LocalDate.now().getYear()) {
                button.getStyleClass().add("today");
            }
            if (year == month.getYear()) {
                button.getStyleClass().add("chosen");
            }
            grid.add(button, i % 3, i / 3);
        }
        return grid;
    }

    /** Always six weeks, so the popup doesn't change its height from month to month. */
    private GridPane days(LocalDate today) {
        GridPane grid = new GridPane(2, 2);
        for (DayOfWeek day : DayOfWeek.values()) {
            Label label = new Label(day.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).substring(0, 2));
            label.getStyleClass().add("calendar-weekday");
            grid.add(label, day.getValue() - 1, 0);
        }
        LocalDate first = month.atDay(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        for (int i = 0; i < 42; i++) {
            LocalDate day = first.plusDays(i);
            Button button = button(String.valueOf(day.getDayOfMonth()), "calendar-day", () -> choose(day));
            if (!YearMonth.from(day).equals(month) || day.isBefore(today)) {
                button.getStyleClass().add("faded");
            }
            if (day.equals(today)) {
                button.getStyleClass().add("today");
            }
            if (day.equals(selected)) {
                button.getStyleClass().add("chosen");
            }
            grid.add(button, i % 7, 1 + i / 7);
        }
        return grid;
    }

    private void choose(LocalDate day) {
        popup.hide();
        onDay.accept(day);
    }

    private static Button button(String text, String styleClass, Runnable action) {
        Button button = new Button(text);
        button.getStyleClass().addAll("calendar-button", styleClass);
        button.setFocusTraversable(false);
        button.setOnAction(event -> action.run());
        return button;
    }
}
