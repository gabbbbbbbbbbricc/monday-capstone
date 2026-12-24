package kg.ecla.monday.ui;

import kg.ecla.monday.model.AppData;
import kg.ecla.monday.model.DisplayMode;
import kg.ecla.monday.model.Sticker;
import kg.ecla.monday.model.StickerType;
import kg.ecla.monday.model.TextSize;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Point2D;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.layout.GridPane;
import javafx.scene.control.Tooltip;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * The full editor of a sticker: one small borderless window with every editing control.
 * Its Widget button replaces it with the compact WidgetWindow; Pin keeps this window above all others.
 *
 * The frame (header with Aa, +, colour, opacity, Widget, Pin and X) comes from sticker.fxml, and this
 * class is its controller (see loader.setController(this)). The body is a TaskContent,
 * NoteContent or DrawingContent. Every setting is stored in the Sticker model, so the
 * window reopens exactly as it was left.
 */
public class StickerWindow {

    public static final double WIDTH = 360;
    public static final double HEIGHT = 560;

    @FXML private BorderPane root;
    @FXML private HBox header;
    @FXML private TextField titleField;
    @FXML private HBox opacityBox;
    @FXML private MenuButton textSizeMenu;
    @FXML private MenuButton themeMenu;
    @FXML private Button closeButton;
    @FXML private Button widgetButton;
    @FXML private Button pinButton;
    @FXML private StackPane contentArea;

    private final Sticker sticker;
    private final AppData data;
    private final WindowManager windows;
    private final StickerContent content;
    private final Stage stage;

    public StickerWindow(Sticker sticker, Point2D position, AppData data, WindowManager windows) {
        this.sticker = sticker;
        this.data = data;
        this.windows = windows;

        FXMLLoader loader = new FXMLLoader(StickerWindow.class.getResource("sticker.fxml"));
        loader.setController(this);
        try {
            loader.load();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not load sticker.fxml", e);
        }

        content = switch (sticker.getType()) {
            case TASK -> new TaskContent(sticker, data);
            case NOTE -> new NoteContent(sticker, data, windows.pictures());
            case DRAWING -> new DrawingContent(sticker, data);
        };
        contentArea.getChildren().add(content);
        setUpTitle();
        opacityBox.getChildren().add(new OpacityButton(sticker.getOpacity(), this::changeOpacity));
        Icons.apply(widgetButton, "icon-widget", "Turn into a compact desktop widget");
        Icons.apply(pinButton, "icon-pin", "Pin: keep this sticker above all other windows");
        Icons.apply(closeButton, "icon-close", "Close (it stays on the board)");
        setUpThemeMenu();
        setUpTextSizeMenu();
        applyTheme();
        Look.apply(root);

        // StageStyle.UNDECORATED removes the operating system's title bar and border,
        // so our own header bar is the only "title bar". WindowDragger makes it draggable.
        stage = new Stage(StageStyle.UNDECORATED);
        stage.setTitle(sticker.getTitle()); // shown in the taskbar
        stage.getIcons().add(AppIcon.image());
        stage.setScene(new Scene(root, sticker.getWindowWidth(), sticker.getWindowHeight()));
        Cursors.install(stage.getScene());
        // Any edge or corner can be dragged to make the window bigger or smaller.
        WindowResizer.enable(stage, Sticker.MIN_WINDOW_WIDTH, Sticker.MIN_WINDOW_HEIGHT, (width, height) -> {
            sticker.setWindowSize(width, height);
            rememberPosition();
        });
        stage.setX(position.getX());
        stage.setY(position.getY());
        stage.setOpacity(sticker.getOpacity());
        WindowDragger.enable(header, stage, this::rememberPosition);

        // However the window gets closed (X button, Alt+F4, taskbar), tell the manager.
        stage.setOnHidden(event -> {
            saveTitle(); // the name may still have the cursor in it
            windows.editorClosed(sticker);
        });
    }

    String spaceId() {
        return sticker.getSpaceId();
    }

    public void show() {
        applyPin();
        stage.show();
        contentArea.requestFocus(); // not the name, or typing would replace it
    }

    public void close() {
        stage.close();
    }

    public void bringToFront() {
        stage.show();
        stage.setIconified(false);
        stage.toFront();
        stage.requestFocus();
    }

    public double getX() {
        return stage.getX();
    }

    public double getY() {
        return stage.getY();
    }

    /** Remembers where the window was dragged to, so it reopens in the same place. */
    private void rememberPosition() {
        sticker.setWindowPosition(stage.getX(), stage.getY());
        data.markUnsaved();
    }

    // ---------------------------------------------------------------------
    // Switching to the compact widget
    // ---------------------------------------------------------------------

    @FXML
    private void onMakeWidget() {
        windows.setMode(sticker, DisplayMode.DESKTOP_WIDGET);
    }

    /** Pin keeps this same full window above all others, so it can still be edited. */
    @FXML
    private void onFocusPin() {
        boolean pinned = sticker.getDisplayMode() == DisplayMode.FOCUS_PINNED;
        windows.setMode(sticker, pinned ? DisplayMode.NORMAL : DisplayMode.FOCUS_PINNED);
    }

    /** Matches "always on top" and the pin button to the sticker's mode. */
    void applyPin() {
        boolean pinned = sticker.getDisplayMode() == DisplayMode.FOCUS_PINNED;
        stage.setAlwaysOnTop(pinned);
        pinButton.getStyleClass().remove("desktop-on");
        if (pinned) {
            pinButton.getStyleClass().add("desktop-on"); // the coloured icon shows the pin is on
        }
        Icons.setTooltip(pinButton, pinned ? "Unpin (other windows can cover it again)"
                : "Pin: keep this sticker above all other windows");
    }

    // ---------------------------------------------------------------------
    // Name and opacity
    // ---------------------------------------------------------------------

    /** The name is a text field that looks like a title. Task stickers rename their list (area). */
    private void setUpTitle() {
        boolean isTask = sticker.getType() == StickerType.TASK;
        titleField.setText(isTask ? sticker.getTitle() : sticker.getCustomTitle());
        titleField.setPromptText(isTask ? AppData.DEFAULT_LIST : "Name this " + sticker.getType().getTitle().toLowerCase());
        markUnnamed();
        titleField.textProperty().addListener((obs, old, text) -> markUnnamed());
        titleField.setOnAction(event -> contentArea.requestFocus()); // Enter finishes, see below
        titleField.focusedProperty().addListener((obs, was, focused) -> {
            if (!focused) {
                saveTitle();
            }
        });
    }

    /** An empty name gets a visible frame, so it's clear that you can type there. */
    private void markUnnamed() {
        titleField.getStyleClass().remove("unnamed");
        if (titleField.getText().isEmpty()) {
            titleField.getStyleClass().add("unnamed");
        }
    }

    private void saveTitle() {
        String name = titleField.getText().strip();
        if (sticker.getType() != StickerType.TASK) {
            if (!name.equals(sticker.getCustomTitle())) {
                sticker.setCustomTitle(name);
                data.changed();
            }
        } else if (name.isEmpty()) {
            titleField.setText(sticker.getTitle());
        } else if (!name.equals(sticker.getTitle())) {
            data.renameTaskSticker(sticker, name);
        }
        stage.setTitle(sticker.getTitle());
    }

    /** Puts the cursor in the name, with everything selected: for a brand-new sticker. */
    void startNaming() {
        titleField.requestFocus();
        titleField.selectAll();
    }

    void refreshTasks() {
        content.refresh();
    }

    /**
     * stage.setOpacity(value) makes the WHOLE window see-through: 1.0 is solid, 0.0 invisible.
     * Text and buttons fade by the same amount, so Sticker never allows less than 0.2.
     */
    private void changeOpacity(double opacity) {
        sticker.setOpacity(opacity);
        stage.setOpacity(opacity);
        data.markUnsaved();
    }

    // ---------------------------------------------------------------------
    // Colour theme and text size
    // ---------------------------------------------------------------------

    /** All colours as a grid of dots; the name shows when the mouse rests on one. */
    private void setUpThemeMenu() {
        GridPane grid = new GridPane(6, 6);
        int i = 0;
        for (String theme : Sticker.THEMES) {
            String name = theme.substring("theme-".length());
            Button dot = new Button();
            dot.getStyleClass().addAll("theme-choice", theme);
            dot.setTooltip(new Tooltip(Character.toUpperCase(name.charAt(0)) + name.substring(1)));
            dot.setOnAction(event -> {
                themeMenu.hide();
                sticker.setTheme(theme);
                applyTheme();
                data.changed();
            });
            grid.add(dot, i % 6, i / 6);
            i++;
        }
        CustomMenuItem item = new CustomMenuItem(grid, false);
        item.getStyleClass().add("volume-item");
        themeMenu.getItems().add(item);
    }

    /**
     * How theme switching works:
     * The root always carries exactly one "theme-..." CSS class. In style.css each theme class
     * sets the same colour variables (-note-bg, -note-text, ...), and the other rules use those
     * variables. Swapping the class recolours the whole sticker. Board cards do the same.
     */
    private void applyTheme() {
        root.getStyleClass().removeAll(Sticker.THEMES);
        root.getStyleClass().add(sticker.getTheme());
    }

    /** Ticks the current size in the Aa menu; drawings have no text, so they hide the menu. */
    private void setUpTextSizeMenu() {
        if (sticker.getType() == StickerType.DRAWING) {
            textSizeMenu.setVisible(false);
            textSizeMenu.setManaged(false);
            return;
        }
        for (MenuItem item : textSizeMenu.getItems()) {
            if (sticker.getTextSize().name().equals(item.getUserData())) {
                ((RadioMenuItem) item).setSelected(true);
            }
        }
        textSizeMenu.getItems().add(new SeparatorMenuItem());
        ToggleGroup fonts = new ToggleGroup();
        for (String family : Fonts.available()) {
            RadioMenuItem item = new RadioMenuItem(family);
            item.setStyle("-fx-font-family: \"" + family + "\";");
            item.setToggleGroup(fonts);
            item.setSelected(family.equals(sticker.getFontFamily()));
            item.setOnAction(event -> {
                sticker.setFontFamily(family);
                content.applyFont();
                data.changed();
            });
            textSizeMenu.getItems().add(item);
        }
    }

    @FXML
    private void onTextSizeChosen(ActionEvent event) {
        TextSize size = TextSize.fromName((String) ((MenuItem) event.getSource()).getUserData());
        sticker.setTextSize(size);
        content.applyFont();
        data.changed();
    }

    // ---------------------------------------------------------------------
    // + menu and close button
    // ---------------------------------------------------------------------

    @FXML
    private void onNewTaskSticker() {
        windows.createSticker(StickerType.TASK, this);
    }

    @FXML
    private void onNewNoteSticker() {
        windows.createSticker(StickerType.NOTE, this);
    }

    @FXML
    private void onNewDrawingSticker() {
        windows.createSticker(StickerType.DRAWING, this);
    }

    @FXML
    private void onShowBoard() {
        windows.showBoard();
    }

    @FXML
    private void onQuit() {
        windows.quit();
    }

    /** Closes the window. The sticker stays on the board and can be opened again. */
    @FXML
    private void onClose() {
        stage.close();
    }
}
