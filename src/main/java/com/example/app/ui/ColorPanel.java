package com.example.app.ui;

import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.util.Locale;
import java.util.function.Consumer;

/**
 * A colour picker like in painting apps such as ibisPaint: a ring for the hue with a square for
 * how strong and how light the colour is, a slider for how see-through it is, the colour as a
 * code (#1e63d6), and a set of ready colours.
 */
class ColorPanel {

    private static final double SIZE = 210;
    private static final double OUTER = SIZE / 2;
    private static final double INNER = OUTER - 20;
    /** The square fits inside the ring. */
    private static final double SIDE = Math.floor(INNER * Math.sqrt(2)) - 10;
    private static final double SQUARE = (SIZE - SIDE) / 2;

    static final String[] BASIC = {
            "#000000", "#5f6b73", "#b0bec5", "#ffffff", "#795548", "#e53935", "#ff7f7f", "#fb8c00",
            "#fdd835", "#9ccc65", "#43a047", "#00897b", "#4dd0e1", "#1e63d6", "#12324a", "#8e44ad",
    };

    private final Consumer<Color> onChange;
    private final Canvas wheel = new Canvas(SIZE, SIZE);
    private final WritableImage picture = new WritableImage((int) SIZE, (int) SIZE);
    private final Slider opacity = new Slider(0, 1, 1);
    private final TextField code = new TextField();
    private final Node preview = new javafx.scene.shape.Circle(13);
    private final ContextMenu popup;

    private double hue;
    private double saturation;
    private double brightness;
    private boolean draggingRing;
    private boolean updating;

    ColorPanel(Consumer<Color> onChange) {
        this.onChange = onChange;
        wheel.addEventHandler(MouseEvent.MOUSE_PRESSED, event -> {
            double distance = Math.hypot(event.getX() - OUTER, event.getY() - OUTER);
            draggingRing = distance > INNER - 4;
            pick(event.getX(), event.getY());
        });
        wheel.addEventHandler(MouseEvent.MOUSE_DRAGGED, event -> pick(event.getX(), event.getY()));
        wheel.getStyleClass().add("clickable");

        Label opacityLabel = new Label("See-through");
        opacityLabel.getStyleClass().add("sticker-small-text");
        HBox.setHgrow(opacity, Priority.ALWAYS);
        opacity.valueProperty().addListener((obs, old, value) -> {
            if (!updating) {
                changed();
            }
        });
        HBox opacityRow = new HBox(8, opacityLabel, opacity);
        opacityRow.setAlignment(Pos.CENTER_LEFT);

        code.setPrefColumnCount(8);
        code.setOnAction(event -> {
            try {
                set(Color.web(code.getText().strip()));
                changed();
            } catch (IllegalArgumentException e) {
                code.setText(hex(color()));
            }
        });
        HBox codeRow = new HBox(8, preview, code);
        codeRow.setAlignment(Pos.CENTER_LEFT);

        GridPane basics = new GridPane(4, 4);
        for (int i = 0; i < BASIC.length; i++) {
            Color basic = Color.web(BASIC[i]);
            Button swatch = new Button();
            swatch.getStyleClass().add("pen-swatch");
            swatch.setStyle("-fx-background-color: " + BASIC[i] + ";");
            swatch.setTooltip(new Tooltip(BASIC[i]));
            swatch.setOnAction(event -> {
                set(new Color(basic.getRed(), basic.getGreen(), basic.getBlue(), opacity.getValue()));
                changed();
            });
            basics.add(swatch, i % 8, i / 8);
        }

        VBox box = new VBox(10, wheel, opacityRow, codeRow, basics);
        box.getStyleClass().add("color-panel");
        CustomMenuItem item = new CustomMenuItem(box, false);
        item.getStyleClass().add("volume-item");
        popup = new ContextMenu(item);
    }

    void show(Node owner, Color current) {
        set(current);
        popup.show(owner, Side.BOTTOM, 0, 4);
    }

    private void set(Color color) {
        updating = true;
        hue = color.getHue();
        saturation = color.getSaturation();
        brightness = color.getBrightness();
        opacity.setValue(color.getOpacity());
        updating = false;
        redraw();
    }

    private Color color() {
        return Color.hsb(hue, saturation, brightness, opacity.getValue());
    }

    private void changed() {
        redraw();
        onChange.accept(color());
    }

    private void pick(double x, double y) {
        if (draggingRing) {
            hue = (Math.toDegrees(Math.atan2(y - OUTER, x - OUTER)) + 360) % 360;
        } else {
            saturation = clamp((x - SQUARE) / SIDE);
            brightness = 1 - clamp((y - SQUARE) / SIDE);
        }
        changed();
    }

    private static double clamp(double value) {
        return Math.max(0, Math.min(1, value));
    }

    /** Paints the ring and the square pixel by pixel, then the two little circles that mark the colour. */
    private void redraw() {
        PixelWriter pixels = picture.getPixelWriter();
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                double dx = x + 0.5 - OUTER;
                double dy = y + 0.5 - OUTER;
                double distance = Math.hypot(dx, dy);
                Color pixel = Color.TRANSPARENT;
                if (distance >= INNER - 1 && distance <= OUTER) {
                    // Smooth edges: the outermost and innermost pixel are half see-through.
                    double edge = Math.min(1, Math.min(OUTER - distance, distance - INNER + 1));
                    pixel = Color.hsb((Math.toDegrees(Math.atan2(dy, dx)) + 360) % 360, 1, 1, clamp(edge));
                } else if (x >= SQUARE && x < SQUARE + SIDE && y >= SQUARE && y < SQUARE + SIDE) {
                    pixel = Color.hsb(hue, (x - SQUARE) / SIDE, 1 - (y - SQUARE) / SIDE);
                }
                pixels.setColor(x, y, pixel);
            }
        }
        GraphicsContext pen = wheel.getGraphicsContext2D();
        pen.clearRect(0, 0, SIZE, SIZE);
        pen.drawImage(picture, 0, 0);
        double angle = Math.toRadians(hue);
        double middle = (INNER + OUTER) / 2;
        marker(pen, OUTER + Math.cos(angle) * middle, OUTER + Math.sin(angle) * middle, Color.hsb(hue, 1, 1));
        marker(pen, SQUARE + saturation * SIDE, SQUARE + (1 - brightness) * SIDE, Color.hsb(hue, saturation, brightness));

        ((javafx.scene.shape.Circle) preview).setFill(color());
        ((javafx.scene.shape.Circle) preview).setStroke(Color.web("#808a90"));
        code.setText(hex(color()));
    }

    private static void marker(GraphicsContext pen, double x, double y, Color inside) {
        pen.setFill(inside);
        pen.fillOval(x - 7, y - 7, 14, 14);
        pen.setLineWidth(2.5);
        pen.setStroke(Color.WHITE);
        pen.strokeOval(x - 7, y - 7, 14, 14);
        pen.setLineWidth(1);
        pen.setStroke(Color.rgb(0, 0, 0, 0.5));
        pen.strokeOval(x - 8.5, y - 8.5, 17, 17);
    }

    static String hex(Color color) {
        return String.format(Locale.ROOT, "#%02x%02x%02x", Math.round(color.getRed() * 255),
                Math.round(color.getGreen() * 255), Math.round(color.getBlue() * 255));
    }
}
