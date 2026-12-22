package kg.ecla.monday.ui;

import kg.ecla.monday.model.AppData;
import kg.ecla.monday.model.Sticker;
import kg.ecla.monday.model.TaskItem;
import kg.ecla.monday.model.TaskList;
import javafx.css.PseudoClass;
import javafx.scene.control.Label;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * The Eisenhower matrix: all open tasks sorted into important/urgent quarters.
 * Dragging a task to another quarter changes its "Important" and "Urgent" marks.
 */
class MatrixView extends GridPane {

    private static final PseudoClass DROP_TARGET = PseudoClass.getPseudoClass("drop-target");

    private final AppData data;
    private final WindowManager windows;
    private final BoardController board;
    private Sticker draggedFrom;
    private TaskItem dragged;
    private final java.util.function.Predicate<Sticker> shown;

    MatrixView(AppData data, BoardController board, WindowManager windows, java.util.function.Predicate<Sticker> shown) {
        super(14, 14);
        this.shown = shown;
        this.data = data;
        this.board = board;
        this.windows = windows;
        getStyleClass().add("page");
        for (int i = 0; i < 2; i++) {
            ColumnConstraints half = new ColumnConstraints();
            half.setPercentWidth(50);
            getColumnConstraints().add(half);
        }
        add(quarter("Important and urgent", "Do it now", true, true, "theme-coral"), 0, 0);
        add(quarter("Important, not urgent", "Plan a time for it", true, false, "theme-lagoon"), 1, 0);
        add(quarter("Not important, but urgent", "Quickly get it done", false, true, "theme-starfish"), 0, 1);
        add(quarter("Not important, not urgent", "When there is time", false, false, "theme-storm"), 1, 1);
    }

    private VBox quarter(String name, String advice, boolean important, boolean urgent, String theme) {
        Label title = new Label(name);
        title.getStyleClass().add("card-title");
        title.setWrapText(true);
        Label subtitle = new Label(advice);
        subtitle.getStyleClass().add("card-muted");
        VBox box = new VBox(10, new VBox(title, subtitle));
        box.getStyleClass().addAll("quarter", theme);
        box.setMinHeight(230);
        box.setMaxHeight(Double.MAX_VALUE);
        GridPane.setVgrow(box, Priority.ALWAYS);

        for (Sticker sticker : data.getStickers().stream().filter(shown).toList()) {
            for (TaskList list : sticker.getTaskLists()) {
                for (TaskItem task : TaskRow.openTasks(list.getTasks())) {
                    if (task.isImportant() == important && task.isUrgent() == urgent) {
                        box.getChildren().add(row(sticker, list, task));
                    }
                }
            }
        }

        if (box.getChildren().size() == 1) {
            Label empty = new Label("Nothing here. Drag a task here, or mark it in the task's window.");
            empty.setWrapText(true);
            empty.getStyleClass().add("card-muted");
            empty.setOpacity(0.75);
            box.getChildren().add(empty);
        }

        box.setOnDragOver(event -> {
            if (dragged != null) {
                event.acceptTransferModes(TransferMode.MOVE);
            }
            event.consume();
        });
        box.setOnDragEntered(event -> box.pseudoClassStateChanged(DROP_TARGET, dragged != null));
        box.setOnDragExited(event -> box.pseudoClassStateChanged(DROP_TARGET, false));
        box.setOnDragDropped(event -> {
            if (dragged != null) {
                move(draggedFrom, dragged, important, urgent);
            }
            event.setDropCompleted(true);
            event.consume();
        });
        return box;
    }

    private TaskRow row(Sticker sticker, TaskList list, TaskItem task) {
        Label area = ListTag.of(sticker, list, 110, data, windows); // "..." when long: a click shows the full name
        TaskRow row = new TaskRow(task, done -> board.tickTask(sticker, list, task, done), area);
        row.hideFlags(); // the quarter already says it
        row.getStyleClass().addAll("draggable", "clickable");
        row.setMinHeight(Region.USE_PREF_SIZE);
        row.setOnDragDetected(event -> {
            dragged = task;
            draggedFrom = sticker;
            ClipboardContent content = new ClipboardContent();
            content.putString(task.getText());
            var dragboard = row.startDragAndDrop(TransferMode.MOVE);
            dragboard.setContent(content);
            dragboard.setDragView(row.snapshot(null, null), event.getX(), event.getY());
            event.consume();
        });
        row.setOnDragDone(event -> dragged = null);
        return row;
    }

    void move(Sticker sticker, TaskItem task, boolean important, boolean urgent) {
        task.setImportant(important);
        task.setUrgent(urgent);
        data.changed();
        windows.refreshTasks(sticker);
    }
}
