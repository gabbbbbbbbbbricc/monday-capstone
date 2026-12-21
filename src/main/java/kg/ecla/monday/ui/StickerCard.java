package kg.ecla.monday.ui;

import kg.ecla.monday.model.DisplayMode;
import kg.ecla.monday.model.PictureStore;
import kg.ecla.monday.model.Sticker;
import kg.ecla.monday.model.TaskItem;
import kg.ecla.monday.model.TaskList;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.List;

/**
 * One card on the board: a sticker's name and content, with buttons to make it a widget,
 * focus-pin it, open it and delete it. Tasks can be ticked right on the card.
 * Clicking anywhere else opens the sticker, or brings its widget to the front.
 */
class StickerCard extends VBox {

    private static final int MAX_PREVIEW_TASKS = 6;
    private static final int MAX_PREVIEW_CHARS = 220;
    private static final double CONTENT_WIDTH = 244;

    StickerCard(Sticker sticker, BoardController board, WindowManager windows) {
        setSpacing(12);
        setMaxHeight(Region.USE_PREF_SIZE); // as tall as its content, not as its neighbours
        // The theme class gives the card the same colours as the sticker window.
        getStyleClass().addAll("card", sticker.getTheme());

        Region accent = new Region();
        accent.getStyleClass().add("card-accent");

        Label title = new Label(sticker.getTitle());
        title.getStyleClass().add("card-title");
        title.setMinWidth(0);
        Region titleSpacer = new Region();
        HBox.setHgrow(titleSpacer, Priority.ALWAYS);
        HBox top = new HBox(8, title, titleSpacer);
        top.setAlignment(Pos.CENTER_LEFT);
        String status = statusText(sticker);
        if (status != null) {
            Label badge = new Label(status);
            badge.getStyleClass().add("card-badge");
            badge.setMinWidth(Region.USE_PREF_SIZE);
            top.getChildren().add(badge);
        }

        Node preview = switch (sticker.getType()) {
            case TASK -> taskPreview(sticker, board);
            case NOTE -> notePreview(sticker, windows.pictures());
            case DRAWING -> drawingPreview(sticker);
        };
        setOnMouseClicked(event -> windows.showSticker(sticker));

        ToggleButton widgetButton = modeButton(sticker, DisplayMode.DESKTOP_WIDGET, windows);
        Icons.apply(widgetButton, "icon-widget",
                widgetButton.isSelected() ? "Take the widget off the desktop" : "Show as a desktop widget");
        ToggleButton pinButton = modeButton(sticker, DisplayMode.FOCUS_PINNED, windows);
        Icons.apply(pinButton, "icon-pin",
                pinButton.isSelected() ? "Unpin (stays on the desktop)" : "Focus pin: keep above all other windows");
        Button openButton = new Button();
        openButton.getStyleClass().add("header-button");
        Icons.apply(openButton, "icon-edit", "Open and edit");
        openButton.setOnAction(event -> windows.returnToApp(sticker));
        Button deleteButton = new Button();
        deleteButton.getStyleClass().addAll("header-button", "close-button");
        Icons.apply(deleteButton, "icon-trash", "Delete");
        deleteButton.setOnAction(event -> board.deleteSticker(sticker));
        Region footerSpacer = new Region();
        HBox.setHgrow(footerSpacer, Priority.ALWAYS);
        HBox footer = new HBox(4, widgetButton, pinButton, footerSpacer, openButton, deleteButton);

        getChildren().addAll(accent, top, preview, footer);
    }

    /** The badge text saying where the sticker is now, or null if it's only on the board. */
    private static String statusText(Sticker sticker) {
        return switch (sticker.getDisplayMode()) {
            case DESKTOP_WIDGET -> "Widget";
            case FOCUS_PINNED -> "Pinned";
            case NORMAL -> sticker.isOpen() ? "Open" : null;
        };
    }

    /**
     * A toggle that is on while the sticker is in the given mode. Switching the widget off
     * returns the sticker to the board; switching the pin off leaves an ordinary widget.
     */
    private static ToggleButton modeButton(Sticker sticker, DisplayMode mode, WindowManager windows) {
        DisplayMode modeWhenOff =
                mode == DisplayMode.FOCUS_PINNED ? DisplayMode.DESKTOP_WIDGET : DisplayMode.NORMAL;
        ToggleButton button = new ToggleButton();
        button.getStyleClass().addAll("header-button", "mode-button");
        button.setSelected(sticker.getDisplayMode() == mode);
        button.setOnAction(event -> windows.setMode(sticker, button.isSelected() ? mode : modeWhenOff));
        return button;
    }

    // ---------------------------------------------------------------------
    // Previews
    // ---------------------------------------------------------------------

    private static Node taskPreview(Sticker sticker, BoardController board) {
        TaskList list = sticker.getSelectedList();
        int total = list.getTasks().size();
        int done = list.countDone();

        ProgressBar bar = new ProgressBar(total == 0 ? 0 : (double) done / total);
        bar.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(bar, Priority.ALWAYS);
        Label count = new Label(done + "/" + total);
        count.getStyleClass().add("card-muted");
        HBox progress = new HBox(10, bar, count);
        progress.setAlignment(Pos.CENTER_LEFT);

        VBox box = new VBox(8, progress);
        box.setStyle("-fx-font-family: \"" + sticker.getFontFamily() + "\";");
        List<TaskItem> open = board.taskSort().openTasks(list.getTasks());
        for (TaskItem task : open.subList(0, Math.min(MAX_PREVIEW_TASKS, open.size()))) {
            box.getChildren().add(new TaskRow(task, ticked -> board.tickTask(sticker, list, task, ticked)));
        }
        if (open.size() > MAX_PREVIEW_TASKS) {
            box.getChildren().add(muted("+" + (open.size() - MAX_PREVIEW_TASKS) + " more"));
        } else if (open.isEmpty()) {
            box.getChildren().add(muted(total == 0 ? "No tasks yet" : "All done"));
        }
        return box;
    }

    private static Node notePreview(Sticker sticker, PictureStore pictures) {
        Node text = sticker.getNoteText().isBlank() ? muted("Empty note") : NoteText.view(sticker, MAX_PREVIEW_CHARS);
        if (sticker.getPictures().isEmpty()) {
            return text;
        }
        // The first picture as a small preview.
        ImageView picture = new ImageView(pictures.load(sticker.getPictures().get(0), CONTENT_WIDTH * 2, 0));
        picture.setFitWidth(CONTENT_WIDTH);
        picture.setPreserveRatio(true);
        return new VBox(8, text, picture);
    }

    private static Node drawingPreview(Sticker sticker) {
        if (sticker.getDrawing() == null) {
            return muted("Empty sketch");
        }
        ImageView image = new ImageView(sticker.getDrawing());
        image.setFitWidth(CONTENT_WIDTH);
        image.setPreserveRatio(true);
        StackPane paper = new StackPane(image);
        paper.getStyleClass().add("card-drawing");
        return paper;
    }

    private static Label muted(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("card-muted");
        return label;
    }

    /*
     * The board's FlowPane asks for the height without telling the width. Long task names wrap
     * onto a second line only at the card's real width, so without this the card was taller than
     * its row and lay over the card below. The card's width is fixed, so it is used here.
     */
    @Override
    protected double computePrefHeight(double width) {
        return super.computePrefHeight(width < 0 ? prefWidth(-1) : width);
    }

    @Override
    protected double computeMinHeight(double width) {
        return super.computeMinHeight(width < 0 ? prefWidth(-1) : width);
    }
}
