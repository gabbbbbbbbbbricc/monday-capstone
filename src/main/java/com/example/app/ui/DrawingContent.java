package com.example.app.ui;

import com.example.app.model.AppData;
import com.example.app.model.Sticker;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Cursor;
import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.stage.FileChooser;

import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Drawing sticker body:
 *   [Pen] [Marker] [Eraser] [Picker]                  [Clear]
 *   (colour)  the last colours used
 *   Size ---o-------   [Whales] [Picture]
 *   the paper
 *
 * The colour button opens a colour wheel. Whales and pictures first float above the paper, where
 * they can be moved, resized and turned around; "Place" puts them on the sketch.
 */
public class DrawingContent extends StickerContent {

    private enum Tool { PEN, MARKER, ERASER, PICKER }

    private static final int MAX_RECENT = 7;
    /** How many steps back are kept. */
    private static final int MAX_UNDO = 40;
    /** How see-through the marker is compared with the pen. */
    private static final double MARKER_ALPHA = 0.35;

    private final Canvas canvas = new Canvas();
    /** Shows the stroke being drawn; it goes onto the canvas when the mouse is released. */
    private final Canvas strokeLayer = new Canvas();
    /** Above everything: the round brush pointer and pictures that are being placed. */
    private final Pane overlay = new Pane();
    private final Circle brushOutline = new Circle();
    private final Circle brushInline = new Circle();
    private final Slider brushSize = new Slider(1, 40, 4);
    private final ToggleGroup toolGroup = new ToggleGroup();
    private final List<ToggleButton> toolButtons = new ArrayList<>();
    private final HBox recentRow = new HBox(4);
    private final Circle colorDot = new Circle(11);
    private final ColorPanel colorPanel;

    private Tool tool = Tool.PEN;
    private Tool toolBeforePicker = Tool.PEN;
    private Color color = Color.BLACK;
    private final List<Point2D> points = new ArrayList<>();
    private double lastX;
    private double lastY;
    private Image savedPicture;
    private WritableImage pickerSnapshot;
    private Placer placer;
    private final Deque<Image> undoSteps = new ArrayDeque<>();
    private final Deque<Image> redoSteps = new ArrayDeque<>();
    private final Button undoButton = new Button();
    private final Button redoButton = new Button();

    public DrawingContent(Sticker sticker, AppData data) {
        super(sticker, data);
        colorPanel = new ColorPanel(this::setColor);

        Button clearButton = new Button("Clear");
        clearButton.getStyleClass().add("tool-button");
        clearButton.setOnAction(event -> {
            if (Dialogs.confirm(getScene().getWindow(), "Clear the whole sketch?",
                    "Everything on it will be gone.", "Clear")) {
                clear();
            }
        });
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox toolRow = new HBox(4, toolButton("Pen", Tool.PEN), toolButton("Marker", Tool.MARKER),
                toolButton("Eraser", Tool.ERASER), toolButton("Picker", Tool.PICKER), spacer, clearButton);
        toolRow.setAlignment(Pos.CENTER_LEFT);
        toolButtons.get(3).setTooltip(new Tooltip("Take a colour from the sketch"));

        Button colorButton = new Button(null, colorDot);
        colorButton.getStyleClass().add("color-button");
        colorButton.setTooltip(new Tooltip("All colours"));
        colorButton.setOnAction(event -> colorPanel.show(colorButton, color));
        colorDot.setStroke(Color.web("#808a90"));
        recentRow.setAlignment(Pos.CENTER_LEFT);
        for (Button button : List.of(undoButton, redoButton)) {
            button.getStyleClass().addAll("tool-button", "undo-button");
            button.setDisable(true);
        }
        Icons.apply(undoButton, "icon-undo", "Back (Ctrl+Z)");
        Icons.apply(redoButton, "icon-redo", "Forward (Ctrl+Y)");
        undoButton.setOnAction(event -> undo());
        redoButton.setOnAction(event -> redo());
        addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.isShortcutDown() && event.getCode() == KeyCode.Z) {
                if (event.isShiftDown()) {
                    redo();
                } else {
                    undo();
                }
                event.consume();
            } else if (event.isShortcutDown() && event.getCode() == KeyCode.Y) {
                redo();
                event.consume();
            }
        });
        Region colorSpacer = new Region();
        HBox.setHgrow(colorSpacer, Priority.ALWAYS);
        HBox colorRow = new HBox(8, colorButton, recentRow, colorSpacer, new HBox(4, undoButton, redoButton));
        colorRow.setAlignment(Pos.CENTER_LEFT);

        Label sizeLabel = new Label("Size");
        sizeLabel.getStyleClass().add("sticker-small-text");
        Button whalesButton = new Button("Animals");
        whalesButton.setTooltip(new Tooltip("Whales and sharks"));
        whalesButton.getStyleClass().add("tool-button");
        whalesButton.setOnAction(event -> showStamps(whalesButton));
        Button pictureButton = new Button("Picture");
        pictureButton.getStyleClass().add("tool-button");
        pictureButton.setOnAction(event -> choosePicture());
        HBox sizeRow = new HBox(6, sizeLabel, brushSize, whalesButton, pictureButton);
        sizeRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(brushSize, Priority.ALWAYS);

        // The layers sit on white "paper" and are kept exactly as big as it.
        Pane paper = new Pane(canvas, strokeLayer, overlay);
        paper.getStyleClass().add("sketch-paper");
        for (Canvas layer : List.of(canvas, strokeLayer)) {
            layer.widthProperty().bind(paper.widthProperty());
            layer.heightProperty().bind(paper.heightProperty());
        }
        overlay.prefWidthProperty().bind(paper.widthProperty());
        overlay.prefHeightProperty().bind(paper.heightProperty());
        overlay.setPickOnBounds(false); // only the things on it catch the mouse
        strokeLayer.setMouseTransparent(true);
        paper.setClip(new javafx.scene.shape.Rectangle() {{
            widthProperty().bind(paper.widthProperty());
            heightProperty().bind(paper.heightProperty());
        }});
        VBox.setVgrow(paper, Priority.ALWAYS);

        brushOutline.setFill(null);
        brushOutline.setStroke(Color.rgb(0, 0, 0, 0.6));
        brushInline.setFill(null);
        brushInline.setStroke(Color.rgb(255, 255, 255, 0.9));
        for (Circle circle : List.of(brushOutline, brushInline)) {
            circle.setMouseTransparent(true);
            circle.setVisible(false);
            circle.setStrokeWidth(1);
        }
        overlay.getChildren().addAll(brushOutline, brushInline);

        paper.setOnDragOver(event -> {
            if (event.getDragboard().hasFiles() || event.getDragboard().hasImage()) {
                event.acceptTransferModes(TransferMode.COPY);
            }
            event.consume();
        });
        paper.setOnDragDropped(event -> {
            Image image = event.getDragboard().hasImage() ? event.getDragboard().getImage() : null;
            if (image == null && event.getDragboard().hasFiles()) {
                image = loadPicture(event.getDragboard().getFiles().get(0));
            }
            if (image != null) {
                startPlacing(image);
            }
            event.setDropCompleted(image != null);
            event.consume();
        });

        getChildren().addAll(toolRow, colorRow, sizeRow, paper);
        loadRecentColors();
        enableDrawing();
        restoreSavedPicture();
    }

    // ---------------------------------------------------------------------
    // Tools and colours
    // ---------------------------------------------------------------------

    private ToggleButton toolButton(String text, Tool buttonTool) {
        ToggleButton button = new ToggleButton(text);
        button.getStyleClass().add("tool-button");
        button.setToggleGroup(toolGroup);
        button.setSelected(buttonTool == tool);
        button.setUserData(buttonTool);
        button.setOnAction(event -> selectTool(buttonTool));
        toolButtons.add(button);
        return button;
    }

    private void selectTool(Tool newTool) {
        if (newTool == Tool.PICKER && tool != Tool.PICKER) {
            toolBeforePicker = tool;
        }
        tool = newTool;
        for (ToggleButton button : toolButtons) {
            button.setSelected(button.getUserData() == newTool);
        }
        canvas.setCursor(newTool == Tool.PICKER ? Cursor.CROSSHAIR : Cursor.NONE);
    }

    private void setColor(Color newColor) {
        color = newColor;
        colorDot.setFill(newColor);
        if (tool == Tool.ERASER || tool == Tool.PICKER) {
            selectTool(Tool.PEN);
        }
    }

    private void loadRecentColors() {
        List<Color> colors = recentColors();
        if (colors.isEmpty()) {
            for (String basic : new String[] {"#000000", "#e53935", "#fb8c00", "#fdd835", "#43a047", "#1e63d6", "#8e44ad"}) {
                colors.add(Color.web(basic));
            }
        }
        setColor(colors.get(0));
        showRecent(colors);
    }

    private List<Color> recentColors() {
        List<Color> colors = new ArrayList<>();
        for (String text : data.getRecentColors().split(",")) {
            try {
                if (!text.isBlank()) {
                    colors.add(Color.web(text));
                }
            } catch (IllegalArgumentException e) {
                // ignore a broken entry
            }
        }
        return colors;
    }

    /** A colour that was really used moves to the front of the row. */
    private void remember(Color used) {
        List<Color> colors = recentColors();
        colors.remove(used);
        colors.add(0, used);
        while (colors.size() > MAX_RECENT) {
            colors.remove(colors.size() - 1);
        }
        data.setRecentColors(String.join(",", colors.stream().map(Color::toString).toList()));
        showRecent(colors);
    }

    private void showRecent(List<Color> colors) {
        recentRow.getChildren().clear();
        for (Color recent : colors) {
            Button swatch = new Button();
            swatch.getStyleClass().add("pen-swatch");
            swatch.setStyle("-fx-background-color: " + recent.toString().replace("0x", "#") + ";");
            swatch.setTooltip(new Tooltip(ColorPanel.hex(recent)));
            swatch.setOnAction(event -> setColor(recent));
            recentRow.getChildren().add(swatch);
        }
    }

    // ---------------------------------------------------------------------
    // Drawing
    // ---------------------------------------------------------------------

    private double strokeWidth() {
        return switch (tool) {
            case MARKER -> Math.max(8, brushSize.getValue() * 3);
            case ERASER -> Math.max(6, brushSize.getValue() * 2);
            default -> brushSize.getValue();
        };
    }

    /**
     * Pen and marker collect the mouse positions and draw the whole stroke as ONE path, first on
     * the stroke layer and, when the mouse is released, on the canvas. Drawn as one path, a
     * see-through colour stays even instead of getting dark where the pieces overlap.
     * The eraser makes pixels transparent again, so the white paper shows through.
     */
    private void enableDrawing() {
        canvas.setCursor(Cursor.NONE);
        canvas.setOnMouseMoved(event -> moveBrush(event.getX(), event.getY()));
        canvas.setOnMouseExited(event -> moveBrush(-1, -1));
        canvas.setOnMousePressed(event -> {
            canvas.requestFocus(); // so Ctrl+Z reaches the sketch
            lastX = event.getX();
            lastY = event.getY();
            switch (tool) {
                case PEN, MARKER -> {
                    points.clear();
                    points.add(new Point2D(lastX, lastY));
                    previewStroke();
                }
                case ERASER -> {
                    saveForUndo();
                    erase(lastX, lastY, lastX, lastY);
                }
                case PICKER -> {
                    SnapshotParameters options = new SnapshotParameters();
                    options.setFill(Color.WHITE); // empty places are the white paper
                    pickerSnapshot = canvas.snapshot(options, null);
                    pickColor(lastX, lastY);
                }
            }
        });
        canvas.setOnMouseDragged(event -> {
            double x = event.getX();
            double y = event.getY();
            moveBrush(x, y);
            switch (tool) {
                case PEN, MARKER -> {
                    points.add(new Point2D(x, y));
                    previewStroke();
                }
                case ERASER -> erase(lastX, lastY, x, y);
                case PICKER -> pickColor(x, y);
            }
            lastX = x;
            lastY = y;
        });
        canvas.setOnMouseReleased(event -> {
            switch (tool) {
                case PEN, MARKER -> {
                    saveForUndo();
                    stroke(canvas.getGraphicsContext2D());
                    clearLayer(strokeLayer);
                    points.clear();
                    remember(color);
                    storePicture();
                }
                case ERASER -> storePicture();
                case PICKER -> {
                    pickerSnapshot = null;
                    remember(color);
                    selectTool(toolBeforePicker == Tool.ERASER ? Tool.PEN : toolBeforePicker);
                }
            }
        });
    }

    /** The round pointer shows exactly how big the brush is. */
    private void moveBrush(double x, double y) {
        boolean show = x >= 0 && tool != Tool.PICKER && placer == null;
        double radius = strokeWidth() / 2;
        brushOutline.setRadius(radius + 1);
        brushInline.setRadius(Math.max(0.5, radius));
        for (Circle circle : List.of(brushOutline, brushInline)) {
            circle.setVisible(show);
            circle.setCenterX(x);
            circle.setCenterY(y);
        }
    }

    private void pickColor(double x, double y) {
        if (pickerSnapshot == null || x < 0 || y < 0 || x >= pickerSnapshot.getWidth() || y >= pickerSnapshot.getHeight()) {
            return;
        }
        Color picked = pickerSnapshot.getPixelReader().getColor((int) x, (int) y);
        color = new Color(picked.getRed(), picked.getGreen(), picked.getBlue(), 1);
        colorDot.setFill(color);
    }

    private void previewStroke() {
        clearLayer(strokeLayer);
        stroke(strokeLayer.getGraphicsContext2D());
    }

    private void stroke(GraphicsContext pen) {
        if (points.isEmpty()) {
            return;
        }
        double width = strokeWidth();
        Color solid = new Color(color.getRed(), color.getGreen(), color.getBlue(), 1);
        pen.save();
        pen.setGlobalAlpha(color.getOpacity() * (tool == Tool.MARKER ? MARKER_ALPHA : 1));
        pen.setStroke(solid);
        pen.setFill(solid);
        pen.setLineWidth(width);
        pen.setLineCap(StrokeLineCap.ROUND);
        pen.setLineJoin(StrokeLineJoin.ROUND);
        if (points.size() == 1) {
            Point2D point = points.get(0);
            pen.fillOval(point.getX() - width / 2, point.getY() - width / 2, width, width);
        } else {
            // Through the middles of the segments: smoother than straight lines between points.
            pen.beginPath();
            pen.moveTo(points.get(0).getX(), points.get(0).getY());
            for (int i = 1; i < points.size() - 1; i++) {
                Point2D here = points.get(i);
                Point2D next = points.get(i + 1);
                pen.quadraticCurveTo(here.getX(), here.getY(), (here.getX() + next.getX()) / 2, (here.getY() + next.getY()) / 2);
            }
            Point2D last = points.get(points.size() - 1);
            pen.lineTo(last.getX(), last.getY());
            pen.stroke();
        }
        pen.restore();
    }

    private void erase(double x1, double y1, double x2, double y2) {
        GraphicsContext pen = canvas.getGraphicsContext2D();
        double size = strokeWidth();
        int steps = Math.max(1, (int) (Math.hypot(x2 - x1, y2 - y1) / (size / 4)));
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            double x = x1 + (x2 - x1) * t;
            double y = y1 + (y2 - y1) * t;
            // A round eraser made of thin slices, since a canvas can only clear rectangles.
            for (double dy = -size / 2; dy < size / 2; dy += 1) {
                double half = Math.sqrt(Math.max(0, size * size / 4 - (dy + 0.5) * (dy + 0.5)));
                pen.clearRect(x - half, y + dy, half * 2, 1);
            }
        }
    }

    private void clear() {
        saveForUndo();
        clearLayer(canvas);
        storePicture();
    }

    // ---------------------------------------------------------------------
    // Back and forward
    // ---------------------------------------------------------------------

    private Image picture() {
        SnapshotParameters options = new SnapshotParameters();
        options.setFill(Color.TRANSPARENT);
        return canvas.snapshot(options, null);
    }

    /** Remembers the sketch as it is, just before it changes. */
    private void saveForUndo() {
        undoSteps.push(picture());
        while (undoSteps.size() > MAX_UNDO) {
            undoSteps.removeLast();
        }
        redoSteps.clear();
        showUndoState();
    }

    void undo() {
        if (!undoSteps.isEmpty()) {
            redoSteps.push(picture());
            showPicture(undoSteps.pop());
        }
    }

    void redo() {
        if (!redoSteps.isEmpty()) {
            undoSteps.push(picture());
            showPicture(redoSteps.pop());
        }
    }

    private void showPicture(Image image) {
        clearLayer(canvas);
        canvas.getGraphicsContext2D().drawImage(image, 0, 0);
        storePicture();
        showUndoState();
    }

    private void showUndoState() {
        undoButton.setDisable(undoSteps.isEmpty());
        redoButton.setDisable(redoSteps.isEmpty());
    }

    private static void clearLayer(Canvas layer) {
        layer.getGraphicsContext2D().clearRect(0, 0, layer.getWidth(), layer.getHeight());
    }

    // ---------------------------------------------------------------------
    // Whales and pictures
    // ---------------------------------------------------------------------

    private void showStamps(Button owner) {
        Color solid = new Color(color.getRed(), color.getGreen(), color.getBlue(), 1);
        GridPane grid = new GridPane(6, 6);
        ContextMenu menu = new ContextMenu();
        int i = 0;
        for (Stamps.Stamp stamp : Stamps.ALL) {
            ImageView preview = new ImageView(Stamps.image(stamp, solid, 160));
            preview.setFitWidth(76);
            preview.setFitHeight(48);
            preview.setPreserveRatio(true);
            Button button = new Button(null, preview);
            button.getStyleClass().add("stamp-button");
            button.setTooltip(new Tooltip(stamp.name()));
            button.setOnAction(event -> {
                menu.hide();
                startPlacing(Stamps.image(stamp, solid, 700));
            });
            grid.add(button, i % 4, i / 4);
            i++;
        }
        Label hint = new Label("Whales and sharks come in the colour you chose.");
        hint.getStyleClass().add("sticker-small-text");
        hint.setWrapText(true);
        hint.setMaxWidth(340);
        CustomMenuItem item = new CustomMenuItem(new VBox(8, grid, hint), false);
        item.getStyleClass().add("volume-item");
        menu.getItems().add(item);
        menu.show(owner, Side.BOTTOM, 0, 4);
    }

    private void choosePicture() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Put a picture on the sketch");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Pictures",
                "*.png", "*.jpg", "*.jpeg", "*.gif", "*.bmp"));
        File file = chooser.showOpenDialog(getScene().getWindow());
        Image image = file == null ? null : loadPicture(file);
        if (image != null) {
            startPlacing(image);
        }
    }

    private static Image loadPicture(File file) {
        if (!file.getName().toLowerCase().matches(".*\\.(png|jpe?g|gif|bmp)")) {
            return null;
        }
        Image image = new Image(file.toURI().toString());
        return image.isError() ? null : image;
    }

    void startPlacing(Image image) {
        if (placer != null) {
            placer.cancel();
        }
        placer = new Placer(image);
    }

    /** A picture floating above the paper until it is placed. */
    class Placer {

        private final Image image;
        private final ImageView view;
        private final Pane box;
        private final HBox bar;
        private boolean flipped;
        /** Degrees, clockwise; the whole box turns around its middle. */
        private double angle;
        private final Region knob = new Region();
        private final Line stem = new Line();
        private double grabX;
        private double grabY;

        Placer(Image image) {
            this.image = image;
            view = new ImageView(image);
            view.setPreserveRatio(false);
            double width = Math.min(canvas.getWidth() * 0.7, image.getWidth());
            double height = width * image.getHeight() / image.getWidth();
            if (height > canvas.getHeight() * 0.7) {
                height = canvas.getHeight() * 0.7;
                width = height * image.getWidth() / image.getHeight();
            }
            Region handle = new Region();
            handle.getStyleClass().addAll("placer-handle", "clickable");
            handle.setCursor(Cursor.SE_RESIZE);
            // The round knob above the picture turns it; Shift keeps to steps of 15 degrees.
            knob.getStyleClass().addAll("placer-knob", "clickable");
            knob.setCursor(Cursor.HAND);
            stem.getStyleClass().add("placer-stem");
            box = new Pane(view, handle, stem, knob);
            box.getStyleClass().addAll("placer", "clickable");
            box.setCursor(Cursor.MOVE);
            setSize(width, height);
            box.relocate((canvas.getWidth() - width) / 2, (canvas.getHeight() - height) / 2);

            box.setOnMousePressed(event -> {
                grabX = event.getSceneX() - box.getLayoutX();
                grabY = event.getSceneY() - box.getLayoutY();
                event.consume();
            });
            box.setOnMouseDragged(event -> {
                box.relocate(event.getSceneX() - grabX, event.getSceneY() - grabY);
                event.consume();
            });
            handle.setOnMousePressed(javafx.event.Event::consume);
            handle.setOnMouseDragged(event -> {
                Point2D inBox = box.sceneToLocal(event.getSceneX(), event.getSceneY());
                setSize(Math.max(20, inBox.getX()), 0);
                event.consume();
            });
            box.setOnScroll(event -> {
                double factor = event.getDeltaY() > 0 ? 1.08 : 1 / 1.08;
                setSize(Math.max(20, view.getFitWidth() * factor), 0);
                event.consume();
            });

            knob.setOnMousePressed(javafx.event.Event::consume);
            knob.setOnMouseDragged(event -> {
                Point2D middle = box.localToScene(box.getWidth() / 2, box.getHeight() / 2);
                double degrees = Math.toDegrees(Math.atan2(event.getSceneY() - middle.getY(), event.getSceneX() - middle.getX())) + 90;
                setAngle(event.isShiftDown() ? Math.round(degrees / 15) * 15 : degrees);
                event.consume();
            });
            Button left = new Button("\u21BA");
            left.setTooltip(new Tooltip("Turn left a little"));
            left.setOnAction(event -> setAngle(Math.round((angle - 15) / 15) * 15));
            Button right = new Button("\u21BB");
            right.setTooltip(new Tooltip("Turn right a little"));
            right.setOnAction(event -> setAngle(Math.round((angle + 15) / 15) * 15));
            Button flip = new Button("Turn around");
            flip.setOnAction(event -> {
                flipped = !flipped;
                view.setScaleX(flipped ? -1 : 1);
            });
            Button place = new Button("Place");
            place.getStyleClass().add("primary-button");
            place.setOnAction(event -> place());
            Button cancel = new Button("Cancel");
            cancel.setOnAction(event -> cancel());
            for (Button button : List.of(left, right)) {
                button.setStyle("-fx-font-size: 17px; -fx-padding: 0 8 0 8;");
            }
            for (Button button : List.of(left, right, flip, cancel)) {
                button.getStyleClass().add("tool-button");
            }
            bar = new HBox(6, left, right, flip, cancel, place);
            bar.getStyleClass().add("placer-bar");
            bar.relocate(8, 8);
            overlay.getChildren().addAll(box, bar);
            moveBrush(-1, -1);
        }

        /** Keeps the picture's proportions; the height is worked out from the width. */
        private void setSize(double width, double ignored) {
            double height = width * image.getHeight() / image.getWidth();
            view.setFitWidth(width);
            view.setFitHeight(height);
            box.setPrefSize(width, height);
            box.resize(width, height);
            Region handle = (Region) box.getChildren().get(1);
            handle.relocate(width - 8, height - 8);
            knob.relocate(width / 2 - 8, -34);
            stem.setStartX(width / 2);
            stem.setStartY(-18);
            stem.setEndX(width / 2);
            stem.setEndY(0);
        }

        void setAngle(double degrees) {
            angle = ((degrees % 360) + 360) % 360;
            box.setRotate(angle);
        }

        double angle() {
            return angle;
        }

        void place() {
            saveForUndo();
            GraphicsContext pen = canvas.getGraphicsContext2D();
            double x = box.getLayoutX();
            double y = box.getLayoutY();
            double width = view.getFitWidth();
            double height = view.getFitHeight();
            pen.save();
            pen.translate(x + width / 2, y + height / 2); // turn and mirror around the middle, like on screen
            pen.rotate(angle);
            if (flipped) {
                pen.scale(-1, 1);
            }
            pen.drawImage(image, -width / 2, -height / 2, width, height);
            pen.restore();
            cancel();
            storePicture();
        }

        void cancel() {
            overlay.getChildren().removeAll(box, bar);
            placer = null;
        }
    }

    // ---------------------------------------------------------------------
    // Keeping the picture in the model
    // ---------------------------------------------------------------------

    /** Copies the canvas into the sticker after each change; the board thumbnail and the PNG use it. */
    private void storePicture() {
        SnapshotParameters options = new SnapshotParameters();
        options.setFill(Color.TRANSPARENT);
        sticker.setDrawing(canvas.snapshot(options, null));
        data.changed();
    }

    /** The canvas has no size until the window is laid out, so we draw the saved picture then. */
    private void restoreSavedPicture() {
        savedPicture = sticker.getDrawing();
        if (savedPicture == null) {
            return;
        }
        canvas.widthProperty().addListener((obs, oldValue, newValue) -> drawSavedPicture());
        canvas.heightProperty().addListener((obs, oldValue, newValue) -> drawSavedPicture());
    }

    private void drawSavedPicture() {
        if (savedPicture != null && canvas.getWidth() > 0 && canvas.getHeight() > 0) {
            canvas.getGraphicsContext2D().drawImage(savedPicture, 0, 0);
            savedPicture = null; // only once
        }
    }

    /** For tests. */
    Placer placer() {
        return placer;
    }
}
