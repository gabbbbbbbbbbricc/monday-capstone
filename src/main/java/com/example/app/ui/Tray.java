package com.example.app.ui;

import javafx.application.Platform;

import java.awt.AWTException;
import java.awt.MenuItem;
import java.awt.PopupMenu;
import java.awt.SystemTray;
import java.awt.TrayIcon;

/**
 * Monday's icon next to the Windows clock. It keeps the app running after the main window is
 * closed, so reminders still work. JavaFX has no tray support; this uses AWT, also part of the
 * JDK. AWT calls us on its own thread, hence Platform.runLater().
 */
class Tray {

    private TrayIcon icon;

    /** Returns false if this computer has no tray. */
    boolean install(WindowManager windows) {
        if (!SystemTray.isSupported()) {
            return false;
        }
        PopupMenu menu = new PopupMenu();
        menu.add(item("Open Monday", windows::showBoard));
        menu.add(item("Hide or show widgets", () -> windows.setWidgetsVisible(!windows.areWidgetsVisible())));
        menu.addSeparator();
        menu.add(item("Quit", windows::quit));
        int size = SystemTray.getSystemTray().getTrayIconSize().width;
        icon = new TrayIcon(AppIcon.draw(size), "Monday", menu);
        icon.addActionListener(event -> Platform.runLater(windows::showBoard)); // double click
        try {
            SystemTray.getSystemTray().add(icon);
            return true;
        } catch (AWTException e) {
            icon = null;
            return false;
        }
    }

    void remove() {
        if (icon != null) {
            SystemTray.getSystemTray().remove(icon);
            icon = null;
        }
    }

    private static MenuItem item(String text, Runnable action) {
        MenuItem item = new MenuItem(text);
        item.addActionListener(event -> Platform.runLater(action));
        return item;
    }
}
