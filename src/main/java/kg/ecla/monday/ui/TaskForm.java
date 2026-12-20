package kg.ecla.monday.ui;

import kg.ecla.monday.model.Repeat;
import kg.ecla.monday.model.TaskItem;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * The form for a new task and for editing one:
 *   [ What needs doing?            ]
 *   [ mm/dd/yy ] [ hh:mm ] [calendar]
 *   [Important] [Urgent] [Once]  [Add]
 * Enter goes from the text to the deadline to the time, and then adds the task.
 */
class TaskForm extends VBox {

    private final TextField textField = new TextField();
    private final DeadlineField deadline = new DeadlineField();
    private final ToggleButton important = new ToggleButton("Important");
    private final ToggleButton urgent = new ToggleButton("Urgent");
    private final MenuButton repeatMenu = new MenuButton();
    /** What is wrong with the input; hidden while everything is fine. */
    private final Label problem = new Label();
    private Repeat repeat = Repeat.NONE;

    /** An empty form that stays open, so several tasks can be added one after another. */
    static TaskForm forNewTask(java.util.function.Consumer<TaskItem> onAdd) {
        TaskForm form = new TaskForm();
        form.setUpButtons("Add", null, () -> {
            TaskItem task = new TaskItem("");
            if (form.writeTo(task)) {
                form.clear();
                onAdd.accept(task);
                form.textField.requestFocus();
            }
        });
        return form;
    }

    static TaskForm forEditing(TaskItem task, Runnable onSaved, Runnable onCancel) {
        TaskForm form = new TaskForm();
        form.getStyleClass().add("edit-form");
        form.textField.setText(task.getText());
        form.deadline.set(task.getDueAt());
        form.important.setSelected(task.isImportant());
        form.urgent.setSelected(task.isUrgent());
        form.setRepeat(task.getRepeat());
        form.setUpButtons("Save", onCancel, () -> {
            if (form.writeTo(task)) {
                onSaved.run();
            }
        });
        return form;
    }

    private TaskForm() {
        super(8);
        getStyleClass().add("task-form");
        textField.setPromptText("What needs doing?");
        textField.setOnAction(event -> {
            if (!textField.getText().isBlank()) {
                deadline.start(); // always ask for the deadline; Enter there skips it
            }
        });
        for (ToggleButton flag : new ToggleButton[] {important, urgent}) {
            flag.getStyleClass().addAll("soft-button", "small-button");
            flag.setMinWidth(Region.USE_PREF_SIZE);
        }
        repeatMenu.getStyleClass().addAll("soft-button", "small-button", "repeat-menu");
        for (Repeat choice : Repeat.values()) {
            MenuItem item = new MenuItem(choice.getTitle());
            item.setOnAction(event -> setRepeat(choice));
            repeatMenu.getItems().add(item);
        }
        setRepeat(Repeat.NONE);
        problem.getStyleClass().add("form-problem");
        problem.setWrapText(true);
        showProblem("");
        textField.textProperty().addListener((obs, old, text) -> showProblem(""));
    }

    /** Puts the cursor into the first field. */
    void start() {
        textField.requestFocus();
        textField.end();
    }

    /** Runs when the message appears or goes away, so a window around the form can fit its size. */
    void onHeightChange(Runnable action) {
        problem.visibleProperty().addListener((obs, was, shown) -> action.run());
    }

    private void showProblem(String text) {
        problem.setText(text);
        problem.setManaged(!text.isEmpty());
        problem.setVisible(!text.isEmpty());
    }

    private void setUpButtons(String submitText, Runnable onCancel, Runnable submitAction) {
        Button submit = new Button(submitText);
        submit.getStyleClass().addAll("primary-button", "small-button");
        submit.setMinWidth(Region.USE_PREF_SIZE);
        submit.setOnAction(event -> submitAction.run());
        deadline.setOnFinished(submitAction);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox flags = new HBox(5, important, urgent, repeatMenu, spacer);
        flags.setAlignment(Pos.CENTER_LEFT);
        getChildren().addAll(textField, deadline, problem, flags);
        if (onCancel == null) {
            flags.getChildren().add(submit);
            return;
        }
        Button cancel = new Button("Cancel");
        cancel.getStyleClass().add("link-button");
        cancel.setOnAction(event -> onCancel.run());
        HBox buttons = new HBox(8, cancel, submit);
        buttons.setAlignment(Pos.CENTER_RIGHT);
        getChildren().add(buttons);
    }

    private void setRepeat(Repeat repeat) {
        this.repeat = repeat;
        repeatMenu.setText(repeat.getTitle());
    }

    /** Puts the input into the task, or says what is wrong with it and returns false. */
    private boolean writeTo(TaskItem task) {
        if (textField.getText().isBlank()) {
            showProblem("Write what needs doing first.");
            textField.requestFocus();
            return false;
        }
        if (!deadline.check()) {
            showProblem("This deadline doesn't exist. Check the date and the time.");
            return false;
        }
        showProblem("");
        LocalDateTime dueAt = deadline.get();
        if (dueAt == null && repeat != Repeat.NONE) {
            dueAt = LocalDate.now().atTime(Deadlines.END_OF_DAY); // repeating has to start somewhere
        }
        task.setText(textField.getText().strip());
        task.setDueAt(dueAt);
        task.setImportant(important.isSelected());
        task.setUrgent(urgent.isSelected());
        task.setRepeat(repeat);
        return true;
    }

    private void clear() {
        textField.clear();
        deadline.set(null);
        important.setSelected(false);
        urgent.setSelected(false);
        setRepeat(Repeat.NONE);
    }
}
