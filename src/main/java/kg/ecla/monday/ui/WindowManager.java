package kg.ecla.monday.ui;

import kg.ecla.monday.model.AppData;
import kg.ecla.monday.model.DisplayMode;
import kg.ecla.monday.model.Space;
import kg.ecla.monday.model.Sticker;
import kg.ecla.monday.model.StickerType;
import kg.ecla.monday.db.AppStore;
import kg.ecla.monday.db.Backup;
import kg.ecla.monday.storage.OldMondayFolder;
import kg.ecla.monday.model.PictureStore;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Point2D;
import javafx.geometry.Rectangle2D;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.FileChooser;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Opens and closes all windows: the main board, full sticker editors and desktop widgets.
 *
 * How multiple windows work:
 * In JavaFX a window is a Stage. A sticker has at most one: a StickerWindow (full editor) in
 * NORMAL mode, or a WidgetWindow (compact) in DESKTOP_WIDGET and FOCUS_PINNED mode. All mode
 * changes go through setMode() and openEditor(), which swap one kind of window for the other.
 *
 * Closing windows never ends the app while its tray icon is there; Quit does. Without a tray it
 * exits after the last window closes, so when swapping windows, the new one must be shown
 * BEFORE the old one is closed.
 *
 * How save/load on close works:
 * - Changes mark the data "unsaved"; a timer saves every few seconds if needed. This also
 *   protects you when the app is killed (e.g. Ctrl+C in the terminal), where stop() never runs.
 * - MainApp.stop() saves once more when the app exits normally.
 * - Each sticker remembers its mode, position and size, and start() shows those windows again.
 * - Logging out saves as well, then closes everything. The next login gets a new WindowManager.
 */
public class WindowManager {

    private static final double SCREEN_MARGIN = 20;
    private static final double SPAWN_OFFSET = 30;
    private static final Duration AUTO_SAVE_INTERVAL = Duration.seconds(5);

    private final AppData data;
    private final Map<Sticker, StickerWindow> editors = new HashMap<>();
    private final Map<Sticker, WidgetWindow> widgets = new HashMap<>();
    private boolean widgetsVisible = true;
    private final Tray tray = new Tray();
    private CollegeCalendar college;
    private Reminders reminders;
    private BoardController controller;
    private final AppStore store;
    private Stage boardStage;
    private Timeline autoSave;
    private Runnable onLogout = () -> { };
    /** True while quit() is shutting down, so closing windows doesn't mark stickers as closed. */
    private boolean quitting = false;

    public WindowManager(AppData data, AppStore store) {
        this.data = data;
        this.store = store;
    }

    AppStore store() {
        return store;
    }

    int focusMinutes() {
        return data.getFocusMinutes();
    }

    int restMinutes() {
        return data.getRestMinutes();
    }

    PictureStore pictures() {
        return store.pictures();
    }

    /** Saves before closing. If that fails, asks whether to close anyway and lose the last changes. */
    private boolean saveBeforeClosing(String action) {
        return store.save(data) || Dialogs.confirm(boardStage, action + " without saving?",
                "Monday could not save your last changes. Is the disk full?", action);
    }

    /** @param hidden true to start in the tray, without the main window */
    public void start(Stage stage, boolean hidden) throws IOException {
        boardStage = stage;
        Look.setLight(data.isLightMode());
        Deadlines.setTwelveHours(data.isTwelveHours());
        college = new CollegeCalendar(data, this);
        reminders = new Reminders(data, this);
        FXMLLoader loader = new FXMLLoader(BoardController.class.getResource("board.fxml"));
        Parent board = loader.load();
        Look.apply(board);
        controller = loader.getController();
        controller.init(data, this);

        boardStage.setTitle("Monday");
        boardStage.getIcons().add(AppIcon.image());
        boardStage.focusedProperty().addListener((obs, was, focused) -> controller.setActive(focused));
        // 1120 x 740, but never bigger than the screen: small laptops with large Windows scaling have less room.
        Rectangle2D screen = Screen.getPrimary().getVisualBounds();
        boardStage.setScene(new Scene(board, Math.min(1120, screen.getWidth() - 40), Math.min(740, screen.getHeight() - 50)));
        Cursors.install(boardStage.getScene());
        boardStage.setMinWidth(760);
        boardStage.setMinHeight(Math.min(520, screen.getHeight() - 50));
        boardStage.setMinWidth(Math.min(760, screen.getWidth() - 40));

        // With a tray icon, closing the last window hides Monday instead of ending it.
        boolean hasTray = tray.install(this);
        Platform.setImplicitExit(!hasTray);
        if (!hidden || !hasTray) {
            boardStage.show();
        }

        restoreWindows();
        startAutoSave();
        reminders.start();
        college.start();
    }

    /** What happens after logging out: MainApp shows the login again. */
    public void setOnLogout(Runnable onLogout) {
        this.onLogout = onLogout;
    }

    CollegeCalendar college() {
        return college;
    }

    void setTwelveHours(boolean twelveHours) {
        data.setTwelveHours(twelveHours);
        Deadlines.setTwelveHours(twelveHours);
        controller.refresh();
        refreshAllTasks();
    }

    void setLightMode(boolean light) {
        data.setLightMode(light);
        Look.setLight(light);
        controller.applyLook();
    }

    /** Shows a message in the corner of the screen. */
    void notify(String heading, String text) {
        reminders.show(heading, List.of(text));
    }

    /** Shows the widgets and editors that were on the screen when the app was closed. */
    private void restoreWindows() {
        for (Sticker sticker : new ArrayList<>(data.getStickers())) {
            if (sticker.getDisplayMode().isWidget()) {
                showWidget(sticker);
            } else if (sticker.isOpen() || sticker.getDisplayMode() == DisplayMode.FOCUS_PINNED) {
                openEditor(sticker);
            }
        }
        data.changed();
    }

    // ---------------------------------------------------------------------
    // Display modes
    // ---------------------------------------------------------------------

    /**
     * Switches a sticker to another display mode. DESKTOP_WIDGET shows the compact widget;
     * FOCUS_PINNED opens the full editor and keeps it above all other windows; NORMAL takes the
     * widget off the desktop and lets an open editor go behind other windows again.
     */
    public void setMode(Sticker sticker, DisplayMode mode) {
        sticker.setDisplayMode(mode);
        if (mode.isWidget()) {
            setWidgetsVisible(true); // the widget just asked for must not stay hidden
            showWidget(sticker);
            closeEditor(sticker);
        } else {
            closeWidget(sticker);
            if (mode == DisplayMode.FOCUS_PINNED) {
                openEditor(sticker);
            }
            StickerWindow editor = editors.get(sticker);
            if (editor != null) {
                editor.applyPin();
            }
        }
        data.changed();
    }

    /** Turns a widget back into a normal sticker and opens it for editing, with the board behind it. */
    public void returnToApp(Sticker sticker) {
        showBoard();
        openEditor(sticker);
    }

    /** Brings the sticker's widget to the front if it has one, otherwise opens the editor. */
    public void showSticker(Sticker sticker) {
        WidgetWindow widget = widgets.get(sticker);
        if (widget == null) {
            openEditor(sticker);
            return;
        }
        setWidgetsVisible(true);
        widget.bringToFront();
        data.changed(); // updates the board's Hide/Show button
    }

    // ---------------------------------------------------------------------
    // Widgets
    // ---------------------------------------------------------------------

    private void showWidget(Sticker sticker) {
        WidgetWindow widget = widgets.get(sticker);
        if (widget != null) {
            widget.applyMode();
            return;
        }
        Point2D position = positionFor(sticker, null, sticker.getWidgetWidth(), sticker.getWidgetHeight());
        widget = new WidgetWindow(sticker, position, data, this);
        widgets.put(sticker, widget);
        widget.show();
    }

    private void closeWidget(Sticker sticker) {
        WidgetWindow widget = widgets.remove(sticker);
        if (widget != null) {
            widget.dispose();
        }
    }

    void refreshAllTasks() {
        data.getStickers().stream().filter(sticker -> sticker.getType() == StickerType.TASK)
                .forEach(this::refreshTasks);
    }

    /** Redraws the tasks in the sticker's own window after they were ticked on the board. */
    void refreshTasks(Sticker sticker) {
        WidgetWindow widget = widgets.get(sticker);
        if (widget != null) {
            widget.refreshTasks();
        }
        StickerWindow editor = editors.get(sticker);
        if (editor != null) {
            editor.refreshTasks();
        }
    }

    public int widgetCount() {
        return widgets.size();
    }

    public boolean areWidgetsVisible() {
        return widgetsVisible;
    }

    /** Hides or shows all widgets at once. Their modes don't change, so a restart shows them again. */
    public void setWidgetsVisible(boolean visible) {
        if (widgetsVisible == visible) {
            return;
        }
        widgetsVisible = visible;
        for (WidgetWindow widget : widgets.values()) {
            if (visible) {
                widget.show();
            } else {
                widget.hide();
            }
        }
    }

    // ---------------------------------------------------------------------
    // Full editor windows
    // ---------------------------------------------------------------------

    /** Opens a sticker in its full window, or brings that window to the front if it's already open. */
    public void openEditor(Sticker sticker) {
        openEditor(sticker, null);
    }

    private void openEditor(Sticker sticker, StickerWindow near) {
        StickerWindow existing = editors.get(sticker);
        if (existing != null) {
            existing.bringToFront();
            return;
        }
        Point2D position = positionFor(sticker, near, StickerWindow.WIDTH, StickerWindow.HEIGHT);
        StickerWindow window = new StickerWindow(sticker, position, data, this);
        editors.put(sticker, window);
        if (sticker.getDisplayMode().isWidget()) {
            sticker.setDisplayMode(DisplayMode.NORMAL); // a pinned sticker stays pinned
        }
        sticker.setOpen(true);
        window.show();
        closeWidget(sticker);
        data.changed();
    }

    private void closeEditor(Sticker sticker) {
        StickerWindow window = editors.get(sticker);
        if (window != null) {
            window.close(); // ends up in editorClosed()
        }
    }

    /** Creates a new sticker and opens it (next to "near", or in the corner if near is null). */
    public void createSticker(StickerType type, StickerWindow near) {
        Space space = near != null ? data.space(near.spaceId())
                : controller.currentSpace() != null ? controller.currentSpace() : data.getSpaces().get(0);
        createSticker(type, near, space);
    }

    /** Creates a new sticker in this space and opens it. */
    public void createSticker(StickerType type, StickerWindow near, Space space) {
        Sticker sticker = data.createSticker(type, space);
        openEditor(sticker, near);
        editors.get(sticker).startNaming();
    }

    /** Called by a StickerWindow after it closes. The sticker stays on the board. */
    void editorClosed(Sticker sticker) {
        editors.remove(sticker);
        if (!quitting) {
            if (sticker.getDisplayMode() == DisplayMode.FOCUS_PINNED) {
                sticker.setDisplayMode(DisplayMode.NORMAL); // closing a pinned sticker unpins it
            }
            sticker.setOpen(false);
            data.changed();
        }
    }

    public void deleteSticker(Sticker sticker) {
        closeEditor(sticker);
        closeWidget(sticker);
        data.deleteSticker(sticker);
    }

    public void showBoard() {
        boardStage.show();
        boardStage.setIconified(false);
        boardStage.toFront();
    }

    /** Saves and exits. Widgets and open stickers come back next time. */
    public void quit() {
        if (!saveBeforeClosing("Quit")) {
            return;
        }
        quitting = true;
        tray.remove();
        Platform.exit();
    }

    /** Saves, then closes everything and shows the login. */
    public void logout() {
        if (saveBeforeClosing("Log out")) {
            closeEverything();
        }
    }

    // ---------------------------------------------------------------------
    // Backups
    // ---------------------------------------------------------------------

    /** Asks where to save a backup and makes it. Returns what happened, for the settings page. */
    String chooseAndBackUp() {
        FileChooser chooser = backupChooser("Save a backup of Monday");
        chooser.setInitialFileName("monday-backup-" + LocalDate.now() + ".db");
        File file = chooser.showSaveDialog(boardStage);
        return file == null ? "" : backUp(file.toPath());
    }

    String backUp(Path target) {
        try {
            store.backUp(data, target);
            return "Backup saved: " + target.getFileName();
        } catch (Backup.BackupException e) {
            System.err.println(e.getMessage() + " " + e.getCause());
            return e.getMessage();
        }
    }

    String chooseAndRestore() {
        File file = backupChooser("Restore Monday from a backup").showOpenDialog(boardStage);
        return file == null ? "" : restore(file.toPath());
    }

    /**
     * A new password. The heavy hashing runs beside the window; the re-encryption then runs on the
     * JavaFX thread, so the auto-save cannot write with the old key in between. Afterwards the
     * user logs in again, without saving (the data is saved before, with the old key).
     */
    void changePassword(char[] current, char[] fresh, char[] repeated, java.util.function.Consumer<String> done) {
        if (data.isUnsaved() && !store.save(data)) {
            done.accept("Your last changes could not be saved, so the password was not changed.");
            return;
        }
        javafx.concurrent.Task<kg.ecla.monday.security.AuthService.PasswordChange> work = new javafx.concurrent.Task<>() {
            @Override
            protected kg.ecla.monday.security.AuthService.PasswordChange call() throws Exception {
                try {
                    return store.preparePasswordChange(current, fresh, repeated);
                } finally {
                    java.util.Arrays.fill(current, ' ');
                    java.util.Arrays.fill(fresh, ' ');
                    java.util.Arrays.fill(repeated, ' ');
                }
            }
        };
        work.setOnSucceeded(event -> {
            if (data.isUnsaved() && !store.save(data)) {
                done.accept("Your last changes could not be saved, so the password was not changed.");
                return;
            }
            try {
                store.applyPasswordChange(work.getValue());
            } catch (java.sql.SQLException | java.security.GeneralSecurityException e) {
                System.err.println("Password change failed: " + e.getMessage());
                done.accept("The password could not be changed. Nothing was changed; the old password still works.");
                return;
            }
            done.accept("");
            Dialogs.inform(boardStage, "Your password is changed",
                    "Everything is now encrypted with the new password. Log in again with it. "
                            + "Backups made before still open with the old password.", "Log in again");
            closeEverything(); // without saving: the store still has the old key
        });
        work.setOnFailed(event -> {
            Throwable problem = work.getException();
            if (problem instanceof kg.ecla.monday.security.AuthService.AuthException) {
                done.accept(problem.getMessage());
            } else {
                System.err.println("Password change failed: " + problem);
                done.accept("The password could not be changed. Nothing was changed; the old password still works.");
            }
        });
        Thread thread = new Thread(work, "password");
        thread.setDaemon(true);
        thread.start();
    }

    /** Asks first. After a restore the data on the screen is outdated, so it goes to the login. */
    String restore(Path source) {
        if (!Dialogs.confirm(boardStage, "Restore this backup?",
                "Everything in Monday is replaced by \"" + source.getFileName() + "\". Then you log in "
                        + "with the password the account had when the backup was made.", "Restore")) {
            return "";
        }
        try {
            store.restore(source);
        } catch (Backup.BackupException e) {
            System.err.println(e.getMessage() + " " + e.getCause());
            return e.getMessage();
        }
        closeEverything(); // without saving: that would write the old data over the backup
        return "";
    }

    /**
     * Tasks that are not in their calendar any more (handed in, or removed by the teacher).
     * Remove: they are deleted and not brought back. Keep: they become ordinary tasks of your own.
     */
    void askAboutGone(kg.ecla.monday.model.CalendarLink calendar, List<kg.ecla.monday.sync.CalendarSync.Gone> gone) {
        StringBuilder names = new StringBuilder();
        gone.stream().limit(6).forEach(g -> names.append("\n• ").append(g.task().getText()));
        if (gone.size() > 6) {
            names.append("\n• and ").append(gone.size() - 6).append(" more");
        }
        boolean remove = Dialogs.choose(boardStage,
                gone.size() == 1 ? "A task is not in \"" + calendar.getName() + "\" any more"
                        : gone.size() + " tasks are not in \"" + calendar.getName() + "\" any more",
                (gone.size() == 1 ? "Maybe you handed it in, or it was taken out. Remove it from your lists?" : "Maybe you handed them in, or they were taken out. Remove them from your lists?") + names,
                "Keep", "Remove");
        for (kg.ecla.monday.sync.CalendarSync.Gone g : gone) {
            if (remove) {
                data.deleteTasks(g.list(), List.of(g.task())); // also remembers not to bring it back
            } else {
                g.task().setSourceId(""); // yours now: never asked about again
            }
            refreshTasks(g.sticker());
        }
        data.changed();
    }

    /** Brings in the notes and tasks of the everyday Monday on this computer, after asking. */
    String importOldMonday() {
        Path folder = OldMondayFolder.DEFAULT;
        if (!OldMondayFolder.exists(folder)) {
            return "There is no data of the everyday Monday on this computer.";
        }
        OldMondayFolder.Contents old;
        try {
            old = OldMondayFolder.read(folder);
        } catch (IOException | RuntimeException e) {
            System.err.println("Could not read the old data: " + e);
            return "The data of the everyday Monday could not be read.";
        }
        long tasks = old.stickers().stream().flatMap(s -> s.getTaskLists().stream()).mapToLong(l -> l.getTasks().size()).sum();
        if (!Dialogs.confirm(boardStage, "Bring in your everyday Monday?",
                old.stickers().size() + " notes, sketches and task lists with " + tasks + " tasks are added to "
                        + "what is here. The everyday Monday itself is not changed.", "Bring in")) {
            return "";
        }
        for (Sticker sticker : old.stickers()) {
            for (String picture : sticker.getPictures()) {
                try {
                    store.pictures().addAs(picture, old.pictureFile(picture));
                } catch (IOException e) {
                    System.err.println("Could not bring in a picture: " + e.getMessage());
                }
            }
        }
        int added = data.addFrom(old.stickers(), old.studyIds(), old.history(), old.dismissedIds(), old.calendarUrl());
        store.save(data);
        return added == 0 ? "Everything was already here." : "Brought in " + added + " notes, sketches and task lists.";
    }

    private static FileChooser backupChooser(String title) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        chooser.getExtensionFilters().addAll(new FileChooser.ExtensionFilter("Monday backup (*.db)", "*.db"),
                new FileChooser.ExtensionFilter("All files", "*.*"));
        Path documents = Path.of(System.getProperty("user.home"), "Documents");
        if (Files.isDirectory(documents)) {
            chooser.setInitialDirectory(documents.toFile());
        }
        return chooser;
    }

    /** Closes every window and stops every timer, so nothing of the user stays behind. */
    private void closeEverything() {
        quitting = true;
        controller.stopTimers();
        autoSave.stop();
        reminders.stop();
        college.stop();
        tray.remove();
        new ArrayList<>(widgets.keySet()).forEach(this::closeWidget);
        new ArrayList<>(editors.keySet()).forEach(this::closeEditor);
        List<Window> open = new ArrayList<>(Window.getWindows());
        onLogout.run(); // the login comes first: without a tray, closing the last window ends the app
        open.forEach(Window::hide);
    }

    private void startAutoSave() {
        // A Timeline runs its action on the JavaFX thread, so it may safely read the UI and data.
        autoSave = new Timeline(new KeyFrame(AUTO_SAVE_INTERVAL, event -> {
            if (data.isUnsaved()) {
                store.save(data);
            }
        }));
        autoSave.setCycleCount(Timeline.INDEFINITE);
        autoSave.play();
    }

    // ---------------------------------------------------------------------
    // Screen positions
    // ---------------------------------------------------------------------

    /**
     * Where a window of this size should appear:
     * the sticker's saved position if it has one; else just down-left of the sticker that created
     * it; else the top-right corner of the main screen (staggered if others are open).
     * Screen.getPrimary().getVisualBounds() is the main monitor without the taskbar.
     *
     * A saved position may be adjusted to fit the screen, but the saved value itself is kept.
     * That way a widget in the bottom corner, opened as a larger editor, still returns there.
     */
    private Point2D positionFor(Sticker sticker, StickerWindow near, double width, double height) {
        if (sticker.hasWindowPosition()) {
            return keepOnScreen(sticker.getWindowX(), sticker.getWindowY(), width, height);
        }
        Point2D position;
        if (near != null) {
            position = keepOnScreen(near.getX() - SPAWN_OFFSET, near.getY() + SPAWN_OFFSET, width, height);
        } else {
            Rectangle2D bounds = Screen.getPrimary().getVisualBounds();
            double shift = SPAWN_OFFSET * (editors.size() + widgets.size());
            position = keepOnScreen(bounds.getMaxX() - width - SCREEN_MARGIN - shift,
                    bounds.getMinY() + SCREEN_MARGIN + shift, width, height);
        }
        sticker.setWindowPosition(position.getX(), position.getY());
        return position;
    }

    /** Moves a position just enough that the whole window fits on a screen. */
    private Point2D keepOnScreen(double x, double y, double width, double height) {
        List<Screen> screens = Screen.getScreensForRectangle(x, y, 1, 1);
        Screen screen = screens.isEmpty() ? Screen.getPrimary() : screens.get(0);
        Rectangle2D bounds = screen.getVisualBounds();
        double safeX = Math.max(bounds.getMinX(), Math.min(x, bounds.getMaxX() - width));
        double safeY = Math.max(bounds.getMinY(), Math.min(y, bounds.getMaxY() - height));
        return new Point2D(safeX, safeY);
    }
}
