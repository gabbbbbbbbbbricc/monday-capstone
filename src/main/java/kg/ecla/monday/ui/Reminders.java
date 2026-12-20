package kg.ecla.monday.ui;

import kg.ecla.monday.model.AppData;
import kg.ecla.monday.model.Sticker;
import kg.ecla.monday.model.TaskItem;
import kg.ecla.monday.model.TaskList;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.animation.PauseTransition;
import javafx.scene.control.Button;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Reminds about deadlines with a small window in the bottom-right corner: 3 days, a day and an
 * hour before (each can be switched off in Settings), with a soft water-drop sound.
 * "Later" shows the same reminder again in 15 minutes or an hour. Only works while Monday runs.
 */
class Reminders {

    private static final double WIDTH = 330;
    private static final int MAX_LISTED = 5;

    /** The setting that belongs to each step; step 0 means "not yet". */
    private static final String[] STEPS = {"", "3d", "1d", "1h"};

    private final AppData data;
    private final WindowManager windows;
    private Stage popup;
    private Timeline timer;
    private boolean stopped;

    Reminders(AppData data, WindowManager windows) {
        this.data = data;
        this.windows = windows;
    }

    void start() {
        timer = new Timeline(
                new KeyFrame(Duration.ZERO, event -> check()),
                new KeyFrame(Duration.seconds(30)));
        timer.setCycleCount(Timeline.INDEFINITE);
        timer.play();
    }

    /** After logging out nothing may pop up any more, not even a "Later". */
    void stop() {
        stopped = true;
        timer.stop();
        if (popup != null) {
            popup.close();
        }
    }

    private void check() {
        LocalDateTime now = LocalDateTime.now();
        List<String> lines = new ArrayList<>();
        for (Sticker sticker : data.getStickers()) {
            for (TaskList list : sticker.getTaskLists()) {
                for (TaskItem task : list.getTasks()) {
                    int stage = stage(task, now);
                    if (stage > task.getRemindersShown()) {
                        task.setRemindersShown(stage);
                        data.markUnsaved();
                        if (!data.remindsAt(STEPS[stage])) {
                            continue; // switched off in Settings: passed quietly
                        }
                        lines.add(task.getText() + "\n" + list.getName() + " · "
                                + Deadlines.text(task.getDueAt()) + ", " + Deadlines.timeLeft(task.getDueAt()));
                    }
                }
            }
        }
        if (!lines.isEmpty()) {
            show(lines.size() == 1 ? "A deadline is close" : lines.size() + " deadlines are close", lines);
        }
    }

    private static int stage(TaskItem task, LocalDateTime now) {
        if (task.isDone() || task.getDueAt() == null) {
            return 0;
        }
        if (task.getDueAt().isBefore(now.plusHours(1))) {
            return 3;
        }
        if (task.getDueAt().isBefore(now.plusDays(1))) {
            return 2;
        }
        return task.getDueAt().isBefore(now.plusDays(3)) ? 1 : 0;
    }

    /** Shows a small window above everything else. It doesn't need the main window to be open. */
    void show(String heading, List<String> lines) {
        if (stopped) {
            return;
        }
        if (popup != null) {
            popup.close();
        }
        Label title = new Label(heading);
        title.getStyleClass().add("reminder-title");
        VBox box = new VBox(10, title);
        box.setPrefWidth(WIDTH);
        box.getStyleClass().addAll("reminder", "theme-lagoon");
        for (String line : lines.subList(0, Math.min(MAX_LISTED, lines.size()))) {
            Label label = new Label(line);
            label.setWrapText(true);
            label.getStyleClass().add("card-text");
            box.getChildren().add(label);
        }
        Button open = new Button("Open Monday");
        open.getStyleClass().add("primary-button");
        Button dismiss = new Button("Got it");
        MenuButton later = new MenuButton("Later");
        later.getStyleClass().add("later-button");
        for (int minutes : new int[] {15, 60}) {
            MenuItem item = new MenuItem(minutes == 60 ? "In 1 hour" : "In " + minutes + " minutes");
            item.setOnAction(event -> {
                popup.close();
                PauseTransition wait = new PauseTransition(Duration.minutes(minutes));
                wait.setOnFinished(done -> show(heading, lines));
                wait.play();
            });
            later.getItems().add(item);
        }
        HBox buttons = new HBox(8, later, dismiss, open);
        buttons.setAlignment(Pos.CENTER_RIGHT);
        box.getChildren().add(buttons);

        StackPane root = new StackPane(box);
        root.getStyleClass().add("widget-root");
        Look.apply(root);
        root.getStylesheets().add(Reminders.class.getResource("style.css").toExternalForm());
        Scene scene = new Scene(root);
        Cursors.install(scene);
        scene.setFill(Color.TRANSPARENT);

        Stage stage = new Stage(StageStyle.TRANSPARENT);
        stage.setTitle("Monday reminder");
        stage.setAlwaysOnTop(true);
        stage.setScene(scene);
        Rectangle2D screen = Screen.getPrimary().getVisualBounds();
        dismiss.setOnAction(event -> stage.close());
        open.setOnAction(event -> {
            windows.showBoard();
            stage.close();
        });
        popup = stage;
        stage.show(); // the window only knows its size now
        if (data.isReminderSound()) {
            Sounds.drop();
        }
        stage.setX(screen.getMaxX() - stage.getWidth() - 16);
        stage.setY(screen.getMaxY() - stage.getHeight() - 16);
    }
}
