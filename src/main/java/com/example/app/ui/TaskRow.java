package com.example.app.ui;

import com.example.app.model.Repeat;
import com.example.app.model.TaskItem;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/**
 * One task: a round checkbox with the text, and its deadline underneath.
 * The board, the editor and the widgets all use this, so tasks look the same everywhere.
 */
class TaskRow extends HBox {

    /** @param extras nodes for the right end of the row, such as edit and delete buttons */
    TaskRow(TaskItem task, Consumer<Boolean> onTicked, Node... extras) {
        super(4);
        setAlignment(Pos.TOP_LEFT);
        getStyleClass().add("task-row");
        setMinHeight(USE_PREF_SIZE);

        CheckBox checkBox = new CheckBox(task.getText());
        checkBox.setSelected(task.isDone());
        checkBox.setWrapText(true);
        checkBox.setMaxWidth(Double.MAX_VALUE);
        checkBox.setOnAction(event -> onTicked.accept(checkBox.isSelected()));
        VBox box = new VBox(2, checkBox);
        box.setMinWidth(0);
        HBox.setHgrow(box, Priority.ALWAYS);
        if (task.isDone()) {
            checkBox.getStyleClass().add("done");
        }

        FlowPane details = new FlowPane(8, 0);
        // Without this the row reserves space for wrapped tags even when they fit on one line.
        box.widthProperty().addListener((obs, old, width) -> details.setPrefWrapLength(width.doubleValue()));
        details.getStyleClass().add("task-details");
        if (!task.isDone()) {
            if (task.getDueAt() != null) {
                details.getChildren().add(Deadlines.pill(task));
            }
            if (task.isImportant()) {
                details.getChildren().add(tag("Important", "important"));
            }
            if (task.isUrgent()) {
                details.getChildren().add(tag("Urgent", "urgent"));
            }
            if (task.getRepeat() != Repeat.NONE) {
                details.getChildren().add(tag(task.getRepeat().getTitle(), "repeat"));
            }
        }
        if (!details.getChildren().isEmpty()) {
            box.getChildren().add(details);
        }
        getChildren().add(box);
        getChildren().addAll(extras);
    }

    /** Hides "Important" and "Urgent" where the place of the row already shows them. */
    void hideFlags() {
        for (String flag : List.of(".important", ".urgent")) {
            for (Node tag : lookupAll(flag)) {
                tag.setVisible(false);
                tag.setManaged(false);
            }
        }
    }

    private static Label tag(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().addAll("due-pill", styleClass);
        return label;
    }

    /** Open tasks in the order to do them: nearest deadline first, then important ones, then the rest. */
    static List<TaskItem> openTasks(List<TaskItem> tasks) {
        return tasks.stream().filter(task -> !task.isDone())
                .sorted(Comparator.comparing(TaskItem::getDueAt, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(task -> !task.isImportant()))
                .toList();
    }
}
