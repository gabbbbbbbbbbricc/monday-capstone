package kg.ecla.monday.ui;

import javafx.scene.control.ContextMenu;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Region;
import kg.ecla.monday.model.AppData;
import kg.ecla.monday.model.Sticker;
import kg.ecla.monday.model.TaskList;

/**
 * The small coloured name of a task's list, next to tasks on Today and Priorities. Long names
 * end in "..."; a click shows a mini menu with the full name (for calendar courses, the course's
 * full name), "Open list" and "Rename list".
 */
final class ListTag {

    private ListTag() {
    }

    static Label of(Sticker sticker, TaskList list, double maxWidth, AppData data, WindowManager windows) {
        Label tag = new Label(list.getName());
        tag.getStyleClass().addAll("area-tag", "clickable", sticker.getTheme());
        tag.setMaxWidth(maxWidth);
        tag.setMinWidth(Math.min(maxWidth, Region.USE_PREF_SIZE));
        tag.setTooltip(new Tooltip(list.getFullName()));
        tag.setOnMouseClicked(event -> {
            menu(sticker, list, tag, data, windows).show(tag, event.getScreenX(), event.getScreenY());
            event.consume();
        });
        tag.setOnMousePressed(javafx.event.Event::consume); // not the start of dragging the task
        return tag;
    }

    static ContextMenu menu(Sticker sticker, TaskList list, javafx.scene.Node anchor, AppData data, WindowManager windows) {
        Label full = new Label(list.getFullName());
        full.setWrapText(true);
        full.setMaxWidth(260);
        full.getStyleClass().add("menu-heading");
        CustomMenuItem name = new CustomMenuItem(full, false);
        MenuItem open = new MenuItem("Open list");
        open.setOnAction(event -> windows.showSticker(sticker));
        MenuItem rename = new MenuItem("Rename list...");
        rename.setOnAction(event -> {
            String newName = Dialogs.ask(anchor.getScene().getWindow(), "Rename \"" + list.getName() + "\"",
                    list.getCalendarName() == null ? "A short name is easier to read."
                            : "The full name stays: " + list.getCalendarName() + ".",
                    list.getName(), "Rename", text -> text.isEmpty() ? "Give the list a name." : null);
            if (newName != null) {
                data.renameTaskSticker(sticker, newName);
                windows.refreshTasks(sticker);
            }
        });
        ContextMenu menu = new ContextMenu(name, new SeparatorMenuItem(), open, rename);
        menu.getStyleClass().add("list-tag-menu");
        return menu;
    }
}
