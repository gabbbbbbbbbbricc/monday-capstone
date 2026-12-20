package com.example.app.ui;

import javafx.scene.Parent;
import javafx.stage.Window;

/**
 * Light or dark: every window's root gets the CSS class "light" in light mode, and style.css
 * has a second set of colours for everything inside ".light".
 */
final class Look {

    private static final String LIGHT = "light";
    private static boolean light = false;

    private Look() {
    }

    static boolean isLight() {
        return light;
    }

    /** Switches all open windows at once. Windows opened later call apply() themselves. */
    static void setLight(boolean light) {
        Look.light = light;
        for (Window window : Window.getWindows()) {
            if (window.getScene() != null) {
                apply(window.getScene().getRoot());
            }
        }
    }

    static void apply(Parent root) {
        root.getStyleClass().remove(LIGHT);
        if (light) {
            root.getStyleClass().add(LIGHT);
        }
    }
}
