package com.example.app.ui;

import javafx.scene.control.ButtonBase;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Region;

/** Gives buttons a small icon. The shapes (icon-pin, icon-widget, ...) are defined in style.css. */
final class Icons {

    private Icons() {
    }

    /** Turns the button into an icon button; the tooltip doubles as its screen reader text. */
    static void apply(ButtonBase button, String iconClass, String tooltip) {
        add(button, iconClass);
        setTooltip(button, tooltip);
    }

    /** Puts an icon in front of the button's text. */
    static void add(ButtonBase button, String iconClass) {
        Region icon = new Region();
        icon.getStyleClass().addAll("icon", iconClass);
        button.setGraphic(icon);
    }

    static void setTooltip(ButtonBase button, String tooltip) {
        button.setTooltip(new Tooltip(tooltip));
        button.setAccessibleText(tooltip);
    }
}
