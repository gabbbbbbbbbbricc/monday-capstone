package com.example.app.ui;

import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.MenuButton;
import javafx.scene.control.Slider;
import javafx.scene.input.MouseEvent;

/**
 * The usual Windows mouse pointers: the arrow, and the pointing hand over buttons and other
 * things to click. Text fields and window edges keep their own pointers (the I-beam, the
 * resize arrows).
 */
final class Cursors {

    private Cursors() {
    }

    static void install(Scene scene) {
        scene.setCursor(Cursor.DEFAULT);
        scene.addEventFilter(MouseEvent.MOUSE_MOVED, event -> {
            Cursor wanted = isClickable(event.getPickResult().getIntersectedNode()) ? Cursor.HAND : Cursor.DEFAULT;
            if (scene.getCursor() != wanted) {
                scene.setCursor(wanted);
            }
        });
    }

    private static boolean isClickable(Node node) {
        for (; node != null; node = node.getParent()) {
            if (node instanceof ButtonBase || node instanceof ComboBoxBase || node instanceof MenuButton
                    || node instanceof Slider || node.getStyleClass().contains("clickable")) {
                return !node.isDisabled();
            }
        }
        return false;
    }
}
