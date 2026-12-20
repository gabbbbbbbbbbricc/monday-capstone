package com.example.app.ui;

import javafx.scene.Node;
import javafx.stage.Stage;

/**
 * Makes a borderless window draggable by one of its nodes (its header bar).
 *
 * Without an OS title bar the window can't be moved, so we move it ourselves:
 * 1. On mouse press, remember how far the mouse is from the window's top-left corner.
 * 2. On every mouse drag, put the window's corner at (mouse position - that distance).
 * getScreenX/Y give the mouse position on the whole desktop, not inside the window.
 */
final class WindowDragger {

    private double offsetX;
    private double offsetY;

    private WindowDragger() {
    }

    /** @param onMoved runs after every move, so the caller can remember the new position */
    static void enable(Node handle, Stage stage, Runnable onMoved) {
        WindowDragger dragger = new WindowDragger();
        handle.setOnMousePressed(event -> {
            dragger.offsetX = event.getScreenX() - stage.getX();
            dragger.offsetY = event.getScreenY() - stage.getY();
        });
        handle.setOnMouseDragged(event -> {
            stage.setX(event.getScreenX() - dragger.offsetX);
            stage.setY(event.getScreenY() - dragger.offsetY);
            onMoved.run();
        });
    }
}
