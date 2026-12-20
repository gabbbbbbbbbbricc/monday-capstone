package com.example.app.ui;

import javafx.scene.Cursor;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;

import java.util.function.BiConsumer;

/**
 * Lets a borderless window be made bigger or smaller by dragging any of its edges or corners,
 * like a normal window. Without the operating system's border we have to do this ourselves.
 */
final class WindowResizer {

    /** How close to the edge (in pixels) the mouse has to be. */
    private static final double EDGE = 6;
    private static final int LEFT = 1;
    private static final int RIGHT = 2;
    private static final int TOP = 4;
    private static final int BOTTOM = 8;

    private int sides;
    private double startMouseX;
    private double startMouseY;
    private double startX;
    private double startY;
    private double startWidth;
    private double startHeight;

    private WindowResizer() {
    }

    /**
     * Call after the scene is set and after {@link Cursors#install}, so the resize pointers win.
     *
     * @param onResized gets the new width and height when the mouse is let go
     */
    static void enable(Stage stage, double minWidth, double minHeight, BiConsumer<Double, Double> onResized) {
        WindowResizer resizer = new WindowResizer();
        Scene scene = stage.getScene();
        scene.addEventFilter(MouseEvent.MOUSE_MOVED, event -> {
            int sides = sidesAt(scene, event);
            if (sides != 0) {
                scene.setCursor(cursorFor(sides));
            }
        });
        scene.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            int sides = event.getButton() == MouseButton.PRIMARY ? sidesAt(scene, event) : 0;
            if (sides != 0) {
                resizer.sides = sides;
                resizer.startMouseX = event.getScreenX();
                resizer.startMouseY = event.getScreenY();
                resizer.startX = stage.getX();
                resizer.startY = stage.getY();
                resizer.startWidth = stage.getWidth();
                resizer.startHeight = stage.getHeight();
                event.consume();
            }
        });
        scene.addEventFilter(MouseEvent.MOUSE_DRAGGED, event -> {
            if (resizer.sides == 0) {
                return;
            }
            double dx = event.getScreenX() - resizer.startMouseX;
            double dy = event.getScreenY() - resizer.startMouseY;
            int sides = resizer.sides;
            if ((sides & RIGHT) != 0) {
                stage.setWidth(Math.max(minWidth, resizer.startWidth + dx));
            }
            if ((sides & BOTTOM) != 0) {
                stage.setHeight(Math.max(minHeight, resizer.startHeight + dy));
            }
            if ((sides & LEFT) != 0) {
                double width = Math.max(minWidth, resizer.startWidth - dx);
                stage.setX(resizer.startX + resizer.startWidth - width);
                stage.setWidth(width);
            }
            if ((sides & TOP) != 0) {
                double height = Math.max(minHeight, resizer.startHeight - dy);
                stage.setY(resizer.startY + resizer.startHeight - height);
                stage.setHeight(height);
            }
            event.consume();
        });
        scene.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> {
            if (resizer.sides != 0) {
                resizer.sides = 0;
                onResized.accept(stage.getWidth(), stage.getHeight());
                event.consume();
            }
        });
    }

    private static int sidesAt(Scene scene, MouseEvent event) {
        double x = event.getSceneX();
        double y = event.getSceneY();
        int sides = 0;
        if (x < EDGE) {
            sides |= LEFT;
        } else if (x > scene.getWidth() - EDGE) {
            sides |= RIGHT;
        }
        if (y < EDGE) {
            sides |= TOP;
        } else if (y > scene.getHeight() - EDGE) {
            sides |= BOTTOM;
        }
        return sides;
    }

    private static Cursor cursorFor(int sides) {
        return switch (sides) {
            case LEFT | TOP -> Cursor.NW_RESIZE;
            case RIGHT | TOP -> Cursor.NE_RESIZE;
            case LEFT | BOTTOM -> Cursor.SW_RESIZE;
            case RIGHT | BOTTOM -> Cursor.SE_RESIZE;
            case LEFT -> Cursor.W_RESIZE;
            case RIGHT -> Cursor.E_RESIZE;
            case TOP -> Cursor.N_RESIZE;
            default -> Cursor.S_RESIZE;
        };
    }
}
