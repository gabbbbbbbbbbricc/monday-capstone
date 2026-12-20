package com.example.app.ui;

import com.example.app.model.TaskStats;
import javafx.scene.Node;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * The "Progress & Stats" tab: overall progress, progress per list, recent activity
 * (with a bar chart of the last 7 days) and achievements. Rebuilt by refresh().
 */
public class StatsView extends ScrollPane {

    private static final DateTimeFormatter DAY_FORMAT = DateTimeFormatter.ofPattern("EEE d", Locale.ENGLISH);

    private final VBox content = new VBox(24);

    public StatsView() {
        setFitToWidth(true);
        content.getStyleClass().add("stats-view");
        setContent(content);
    }

    public void refresh(TaskStats stats) {
        content.getChildren().setAll(
                section("Overall progress", overall(stats)),
                section("Progress by list", byList(stats)),
                section("Recent activity", activity(stats)),
                section("Achievements", achievements(stats)));
    }

    private VBox section(String title, Node body) {
        Label heading = new Label(title);
        heading.getStyleClass().add("section-title");
        return new VBox(10, heading, body);
    }

    private Node overall(TaskStats stats) {
        ProgressBar bar = new ProgressBar(stats.completionRate());
        bar.setPrefWidth(440);
        Label text = new Label(stats.getDoneTasks() + " of " + stats.getTotalTasks()
                + " tasks done (" + percent(stats.completionRate()) + ")");
        return new VBox(6, bar, text);
    }

    private Node byList(TaskStats stats) {
        GridPane grid = new GridPane();
        grid.setHgap(14);
        grid.setVgap(8);
        int row = 0;
        for (TaskStats.ListProgress list : stats.listProgress()) {
            ProgressBar bar = new ProgressBar(list.fraction());
            bar.setPrefWidth(260);
            boolean finished = list.total() > 0 && list.done() == list.total();
            Label count = new Label(list.done() + "/" + list.total() + (finished ? "   All done!" : ""));
            grid.addRow(row++, new Label(list.name()), bar, count);
        }
        if (row == 0) {
            return new Label("No task lists yet.");
        }
        return grid;
    }

    private Node activity(TaskStats stats) {
        LocalDate today = LocalDate.now();
        int todayCount = stats.completedOn(today);
        double average = stats.averagePerDayLastWeek();
        int streak = stats.currentStreak();

        FlowPane tiles = new FlowPane(10, 10,
                tile("Completed today", String.valueOf(todayCount)),
                tile("Yesterday", String.valueOf(stats.completedOn(today.minusDays(1)))),
                tile("Daily average (last 7 days)", String.format(Locale.ENGLISH, "%.1f", average)),
                tile("Current streak", streak + (streak == 1 ? " day" : " days")),
                tile("Best day", stats.bestDay() + (stats.bestDay() == 1 ? " task" : " tasks")),
                tile("Most active list", stats.mostActiveList()),
                tile("Completion rate", percent(stats.completionRate())));

        Label comparison = new Label(compareWithUsual(todayCount, average));
        comparison.getStyleClass().add("stats-comparison");
        return new VBox(12, tiles, comparison, lastSevenDaysChart(stats));
    }

    private String compareWithUsual(int today, double average) {
        if (today == 0 && average == 0) {
            return "Complete a task to start building your activity history.";
        }
        if (today > average) {
            return "You're ahead of your usual pace today. Keep going!";
        }
        if (today == Math.round(average)) {
            return "Right on your usual pace today.";
        }
        return "A little below your usual pace today. One more task helps!";
    }

    /** A bar chart (javafx.scene.chart is part of javafx-controls) of completions per day. */
    private Node lastSevenDaysChart(TaskStats stats) {
        XYChart.Series<String, Number> series = new XYChart.Series<>();
        int highest = 0;
        for (int daysAgo = 6; daysAgo >= 0; daysAgo--) {
            LocalDate day = LocalDate.now().minusDays(daysAgo);
            int count = stats.completedOn(day);
            highest = Math.max(highest, count);
            series.getData().add(new XYChart.Data<>(DAY_FORMAT.format(day), count));
        }

        // Fixed whole-number axis, so it never shows ticks like 0.5 tasks.
        NumberAxis countAxis = new NumberAxis(0, Math.max(4, highest + 1), 1);
        countAxis.setLabel("Tasks completed");
        BarChart<String, Number> chart = new BarChart<>(new CategoryAxis(), countAxis);
        chart.getData().add(series);
        chart.setLegendVisible(false);
        chart.setAnimated(false);
        chart.setPrefHeight(230);
        chart.setMaxWidth(620);
        return chart;
    }

    private Node achievements(TaskStats stats) {
        long unlocked = stats.achievements().stream().filter(TaskStats.Achievement::unlocked).count();
        Label summary = new Label(unlocked + " of " + stats.achievements().size() + " unlocked");
        summary.getStyleClass().add("stats-comparison");
        FlowPane badges = new FlowPane(10, 10);
        for (TaskStats.Achievement achievement : stats.achievements()) {
            Label title = new Label(achievement.title());
            title.getStyleClass().add("badge-title");
            Label description = new Label(achievement.description());
            description.setWrapText(true);
            Label status = new Label(achievement.unlocked() ? "Unlocked"
                    : achievement.progress().isEmpty() ? "Locked" : achievement.progress());
            status.getStyleClass().add("badge-status");
            VBox badge = new VBox(4, title, description, status);
            badge.getStyleClass().addAll("badge", achievement.unlocked() ? "unlocked" : "locked");
            badges.getChildren().add(badge);
        }
        return new VBox(10, summary, badges);
    }

    private VBox tile(String label, String value) {
        Label valueLabel = new Label(value);
        valueLabel.getStyleClass().add("stat-value");
        Label nameLabel = new Label(label);
        nameLabel.getStyleClass().add("stat-label");
        VBox tile = new VBox(2, valueLabel, nameLabel);
        tile.getStyleClass().add("stat-tile");
        return tile;
    }

    private static String percent(double fraction) {
        return Math.round(fraction * 100) + "%";
    }
}
