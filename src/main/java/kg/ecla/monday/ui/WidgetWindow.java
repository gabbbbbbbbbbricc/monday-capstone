package kg.ecla.monday.ui;

import kg.ecla.monday.model.AppData;
import kg.ecla.monday.model.DisplayMode;
import kg.ecla.monday.model.Sticker;
import kg.ecla.monday.model.TaskItem;
import kg.ecla.monday.model.TaskList;
import javafx.css.PseudoClass;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

/**
 * The compact window of a sticker in DESKTOP_WIDGET or FOCUS_PINNED mode:
 *   title   2/5   [pin] [open] [x]
 *   checkable tasks, the note text, or a small picture
 *
 * Both modes use this same window and differ only in "always on top", so pinning and
 * unpinning never moves it. Editing text or drawing happens in the full StickerWindow.
 */
public class WidgetWindow {

    private static final PseudoClass PINNED = PseudoClass.getPseudoClass("pinned");

    private final Sticker sticker;
    private final AppData data;
    private final WindowManager windows;

    private final Stage stage = new Stage(StageStyle.TRANSPARENT); // allows rounded corners
    private final BorderPane frame = new BorderPane();
    private final Label progressLabel = new Label();
    private final ToggleButton pinButton = new ToggleButton();
    private final FocusTimer focusTimer;
    private VBox taskRows; // only in task widgets

    public WidgetWindow(Sticker sticker, Point2D position, AppData data, WindowManager windows) {
        this.sticker = sticker;
        this.data = data;
        this.windows = windows;

        focusTimer = new FocusTimer(windows);
        HBox header = createHeader();
        frame.getStyleClass().addAll("widget", sticker.getTheme());
        frame.setTop(new VBox(header, focusTimer));
        frame.setCenter(createBody());

        Region resizeGrip = createResizeGrip();
        StackPane root = new StackPane(frame, resizeGrip);
        StackPane.setAlignment(resizeGrip, Pos.BOTTOM_RIGHT);
        root.getStyleClass().add("widget-root");
        Look.apply(root);
        root.getStylesheets().add(WidgetWindow.class.getResource("style.css").toExternalForm());

        Scene scene = new Scene(root, sticker.getWidgetWidth(), sticker.getWidgetHeight());
        Cursors.install(scene);
        scene.setFill(Color.TRANSPARENT);
        stage.setScene(scene);
        WindowResizer.enable(stage, Sticker.MIN_WIDGET_WIDTH, Sticker.MIN_WIDGET_HEIGHT, (width, height) -> {
            sticker.setWidgetSize(width, height);
            sticker.setWindowPosition(stage.getX(), stage.getY());
            data.markUnsaved();
        });
        stage.setTitle(title() + " - widget"); // shown in the taskbar
        stage.setX(position.getX());
        stage.setY(position.getY());
        stage.setOpacity(sticker.getOpacity());
        WindowDragger.enable(header, stage, this::rememberPosition);

        // Alt+F4 or "Close window" in the taskbar: same as the x button.
        stage.setOnCloseRequest(event -> {
            event.consume();
            takeOffDesktop();
        });
        applyMode();
    }

    /** Matches the window to the sticker's current mode. Position and size stay as they are. */
    void applyMode() {
        boolean pinned = sticker.getDisplayMode() == DisplayMode.FOCUS_PINNED;
        stage.setAlwaysOnTop(pinned);
        pinButton.setSelected(pinned);
        Icons.setTooltip(pinButton, pinned ? "Unpin (stays on the desktop)" : "Keep above all other windows");
        frame.pseudoClassStateChanged(PINNED, pinned); // coloured border, see style.css
    }

    void show() {
        stage.show();
    }

    /** Takes the window off the screen without changing the sticker's mode. */
    void hide() {
        stage.hide();
    }

    /** The widget is gone for good, not just hidden. */
    void dispose() {
        focusTimer.stop();
        stage.hide();
    }

    void bringToFront() {
        stage.setIconified(false);
        stage.toFront();
    }

    // ---------------------------------------------------------------------
    // Header
    // ---------------------------------------------------------------------

    private HBox createHeader() {
        Label titleLabel = new Label(title());
        titleLabel.getStyleClass().add("sticker-title");
        titleLabel.setMinWidth(0); // a long list name is shortened; the buttons stay visible
        progressLabel.getStyleClass().add("sticker-small-text");
        progressLabel.setMinWidth(Region.USE_PREF_SIZE);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        pinButton.getStyleClass().addAll("header-button", "pin-button");
        Icons.apply(pinButton, "icon-pin", "");
        pinButton.setOnAction(event -> windows.setMode(sticker,
                pinButton.isSelected() ? DisplayMode.FOCUS_PINNED : DisplayMode.DESKTOP_WIDGET));

        Button openButton = headerButton("icon-edit", "Open and edit");
        openButton.setOnAction(event -> windows.returnToApp(sticker));
        Button closeButton = headerButton("icon-close", "Take off the desktop (it stays on the board)");
        closeButton.getStyleClass().add("close-button");
        closeButton.setOnAction(event -> takeOffDesktop());

        // The same desktop button as in the full window: pressing it again leaves the widget mode
        // and shows the sticker as a normal window again, right where it is.
        Button desktopButton = headerButton("icon-widget", "Back to a normal window");
        desktopButton.getStyleClass().add("desktop-on");
        desktopButton.setOnAction(event -> windows.openEditor(sticker));

        Button timerButton = headerButton("icon-timer", "Focus timer (the lengths are on the Focus page)");
        timerButton.setOnAction(event -> focusTimer.toggle());

        HBox header = new HBox(0, titleLabel, progressLabel, spacer, timerButton, new OpacityButton(sticker.getOpacity(), this::changeOpacity),
                pinButton, desktopButton, openButton, closeButton);
        header.setAlignment(Pos.CENTER_LEFT);
        header.getStyleClass().add("sticker-header");
        return header;
    }

    private static Button headerButton(String iconClass, String tooltip) {
        Button button = new Button();
        button.getStyleClass().add("header-button");
        button.setMinWidth(Region.USE_PREF_SIZE);
        Icons.apply(button, iconClass, tooltip);
        return button;
    }

    private String title() {
        return sticker.getTitle();
    }

    private void changeOpacity(double opacity) {
        sticker.setOpacity(opacity);
        stage.setOpacity(opacity);
        data.markUnsaved();
    }

    private void takeOffDesktop() {
        windows.setMode(sticker, DisplayMode.NORMAL);
    }

    // ---------------------------------------------------------------------
    // Body
    // ---------------------------------------------------------------------

    private Node createBody() {
        Node body = switch (sticker.getType()) {
            case TASK -> taskBody();
            case NOTE -> noteBody();
            case DRAWING -> drawingBody();
        };
        body.getStyleClass().add("widget-body");
        return body;
    }

    private Node taskBody() {
        taskRows = new VBox(8);
        taskRows.setStyle(Fonts.style(sticker));
        refreshTasks();
        return scrollable(taskRows);
    }

    /** Rebuilds the rows: open tasks first, completed ones underneath. */
    void refreshTasks() {
        TaskList list = sticker.getSelectedList();
        taskRows.getChildren().clear();
        for (TaskItem task : data.getTaskSort().openTasks(list.getTasks())) {
            taskRows.getChildren().add(taskRow(list, task));
        }
        for (TaskItem task : list.getTasks()) {
            if (task.isDone()) {
                taskRows.getChildren().add(taskRow(list, task));
            }
        }
        if (taskRows.getChildren().isEmpty()) {
            taskRows.getChildren().add(bodyText("No tasks yet"));
        }
        progressLabel.setText("  " + list.countDone() + "/" + list.getTasks().size());
    }

    private TaskRow taskRow(TaskList list, TaskItem task) {
        return new TaskRow(task, done -> {
            data.setTaskDone(list, task, done); // also updates history and statistics
            refreshTasks();
        });
    }

    /** Notes can be written in right here, on the desktop or pinned, not only in the full window. */
    private Node noteBody() {
        return new NoteContent(sticker, data, windows.pictures(), true);
    }

    private Node drawingBody() {
        if (sticker.getDrawing() == null) {
            return new StackPane(bodyText("Empty drawing"));
        }
        ImageView image = new ImageView(sticker.getDrawing());
        image.setPreserveRatio(true);
        StackPane paper = new StackPane(image);
        paper.getStyleClass().add("card-drawing");
        paper.setMinSize(0, 0);
        paper.setPrefSize(0, 0); // the window decides the size, not the picture
        image.fitWidthProperty().bind(paper.widthProperty().subtract(2)); // 2 = the paper's border
        image.fitHeightProperty().bind(paper.heightProperty().subtract(2));
        return new StackPane(paper);
    }

    private static ScrollPane scrollable(Node content) {
        ScrollPane scroller = new ScrollPane(content);
        scroller.setFitToWidth(true);
        scroller.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        return scroller;
    }

    private static Label bodyText(String text) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.getStyleClass().add("card-text");
        return label;
    }

    // ---------------------------------------------------------------------
    // Position and size
    // ---------------------------------------------------------------------

    private void rememberPosition() {
        sticker.setWindowPosition(stage.getX(), stage.getY());
        data.markUnsaved();
    }

    /** A small area in the bottom-right corner; dragging it resizes the widget. */
    private Region createResizeGrip() {
        Region grip = new Region();
        grip.getStyleClass().add("resize-grip");
        grip.setOnMouseDragged(event -> {
            // The model enforces the minimum size, so read the values back from it.
            sticker.setWidgetSize(event.getScreenX() - stage.getX(), event.getScreenY() - stage.getY());
            stage.setWidth(sticker.getWidgetWidth());
            stage.setHeight(sticker.getWidgetHeight());
            data.markUnsaved();
        });
        return grip;
    }
}
