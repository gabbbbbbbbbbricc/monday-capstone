package kg.ecla.monday.ui;

import kg.ecla.monday.model.AppData;
import kg.ecla.monday.model.Sticker;
import kg.ecla.monday.model.TaskItem;
import kg.ecla.monday.model.TaskList;
import kg.ecla.monday.model.TaskSort;
import javafx.scene.control.MenuButton;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.List;

/**
 * Task sticker body:
 *   [ progress bar ] 2/5
 *   the form for a new task, see TaskForm
 *   open tasks, nearest deadline first; the pencil turns a row into a small form
 *   Hide 2 completed   Delete completed
 *   completed tasks (struck through)
 *
 * Every change (tick, add, edit, delete) changes the model and calls render(), which
 * rebuilds all rows from the model.
 */
public class TaskContent extends StickerContent {

    private final ProgressBar progressBar = new ProgressBar(0);
    private final Label progressLabel = new Label();
    private final VBox taskRows = new VBox(8);
    private final UndoBar undoBar = new UndoBar();
    private boolean showCompleted = true;
    /** The task whose row is a form right now, or null. */
    private TaskItem editing;

    public TaskContent(Sticker sticker, AppData data) {
        super(sticker, data);
        setSpacing(10);

        progressBar.setMaxWidth(Double.MAX_VALUE);
        progressLabel.getStyleClass().add("card-muted");
        HBox progressRow = new HBox(10, progressBar, progressLabel, sortMenu());
        progressRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(progressBar, Priority.ALWAYS);

        TaskForm newTaskForm = TaskForm.forNewTask(task -> {
            sticker.getSelectedList().getTasks().add(task);
            data.changed();
            render();
        });

        ScrollPane scroller = new ScrollPane(taskRows);
        scroller.setFitToWidth(true);
        scroller.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox.setVgrow(scroller, Priority.ALWAYS);
        undoBar.setMaxWidth(Double.MAX_VALUE);

        getChildren().addAll(progressRow, newTaskForm, scroller, undoBar);
        applyFont();
        render();
    }

    /** "Sort" with a tick at the chosen order: nearest deadline, newest first or urgent first. */
    private MenuButton sortMenu() {
        MenuButton menu = new MenuButton(data.getTaskSort().label());
        menu.setId("sortMenu");
        menu.getStyleClass().addAll("soft-button", "small-button", "sort-menu");
        menu.setFocusTraversable(false);
        menu.setMinWidth(Region.USE_PREF_SIZE);
        menu.setTooltip(new Tooltip("Order of the tasks"));
        ToggleGroup group = new ToggleGroup();
        for (TaskSort sort : TaskSort.values()) {
            RadioMenuItem item = new RadioMenuItem(sort.label());
            item.setToggleGroup(group);
            item.setSelected(sort == data.getTaskSort());
            item.setOnAction(event -> {
                data.setTaskSort(sort);
                menu.setText(sort.label());
                data.changed(); // the board's cards and the widgets follow
                render();
            });
            menu.getItems().add(item);
        }
        return menu;
    }

    /** A task was ticked on the board. */
    @Override
    void refresh() {
        render();
    }

    private void render() {
        TaskList list = sticker.getSelectedList();
        taskRows.getChildren().clear();
        for (TaskItem task : data.getTaskSort().openTasks(list.getTasks())) {
            taskRows.getChildren().add(task == editing
                    ? TaskForm.forEditing(task, () -> {
                        data.changed();
                        stopEditing();
                    }, this::stopEditing)
                    : createRow(list, task));
        }

        List<TaskItem> completed = list.getTasks().stream().filter(TaskItem::isDone).toList();
        if (!completed.isEmpty()) {
            taskRows.getChildren().add(createCompletedHeader(list, completed.size()));
            if (showCompleted) {
                for (TaskItem task : completed) {
                    taskRows.getChildren().add(createRow(list, task));
                }
            }
        }

        int total = list.getTasks().size();
        progressBar.setProgress(total == 0 ? 0 : (double) completed.size() / total);
        progressLabel.setText(completed.size() + "/" + total);
    }

    /** "Hide 2 completed    Delete completed" */
    private Node createCompletedHeader(TaskList list, int count) {
        Button toggle = new Button((showCompleted ? "Hide " : "Show ") + count + " completed");
        toggle.getStyleClass().add("link-button");
        toggle.setOnAction(event -> {
            showCompleted = !showCompleted;
            render();
        });

        // Removing completed tasks keeps their history, so statistics and achievements stay.
        Button clear = new Button("Delete completed");
        clear.getStyleClass().add("link-button");
        clear.setOnAction(event -> deleteTasks(list, list.getTasks().stream().filter(TaskItem::isDone).toList()));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox header = new HBox(toggle, spacer, clear);
        header.getStyleClass().add("completed-header");
        return header;
    }

    private Node createRow(TaskList list, TaskItem task) {
        Button deleteButton = rowButton("icon-close", "Delete");
        deleteButton.setOnAction(event -> deleteTasks(list, List.of(task)));
        Button editButton = rowButton("icon-edit", "Edit, set a deadline or mark as important");
        editButton.setOnAction(event -> {
            editing = task;
            render();
        });
        editButton.setVisible(!task.isDone());
        return new TaskRow(task, done -> {
            data.setTaskDone(list, task, done); // stores/clears the timestamp
            render(); // moves the task into or out of the completed group
        }, editButton, deleteButton);
    }

    private static Button rowButton(String iconClass, String tooltip) {
        Button button = new Button();
        button.getStyleClass().addAll("header-button", "row-button");
        button.setMinWidth(Region.USE_PREF_SIZE);
        Icons.apply(button, iconClass, tooltip);
        return button;
    }

    private void deleteTasks(TaskList list, List<TaskItem> tasks) {
        String what = tasks.size() == 1 ? "\"" + tasks.get(0).getText() + "\"" : tasks.size() + " completed tasks";
        if (!Dialogs.confirm(getScene().getWindow(), "Delete " + what + "?",
                "You can still undo this for a few seconds.", "Delete")) {
            return;
        }
        List<TaskItem> before = List.copyOf(list.getTasks());
        data.deleteTasks(list, tasks);
        render();
        undoBar.offer("Deleted " + what, () -> {
            data.restoreTasks(list, tasks, before);
            render();
        });
    }

    private void stopEditing() {
        editing = null;
        render();
    }

    /** Child controls inherit the font of the rows. */
    @Override
    void applyFont() {
        taskRows.setStyle(Fonts.style(sticker));
    }
}
