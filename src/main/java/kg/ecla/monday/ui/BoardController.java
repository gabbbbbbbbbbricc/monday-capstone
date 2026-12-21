package kg.ecla.monday.ui;

import kg.ecla.monday.model.ListArea;
import kg.ecla.monday.model.AppData;
import kg.ecla.monday.model.Sticker;
import kg.ecla.monday.model.StickerType;
import kg.ecla.monday.model.TaskItem;
import kg.ecla.monday.model.TaskList;
import kg.ecla.monday.model.TaskStats;
import javafx.animation.PauseTransition;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Controller of board.fxml, the main window: a sidebar with pages and everything by
 * name (task lists such as "Java" or "Home", notes, sketches), and the chosen page next to it.
 *
 * The board listens to AppData and redraws whenever anything changes. When a task is ticked
 * here, it asks WindowManager to update that sticker's own window as well.
 */
public class BoardController {

    private enum Page { TODAY, MATRIX, TASKS, TABLE, FOCUS, NOTES, SKETCHES, PROGRESS, SETTINGS }

    /** Which tasks Today and All tasks show: everything, only college or only the rest. */

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.ENGLISH);

    /** One open task with a deadline, and the sticker it is on. */
    private record DueTask(Sticker sticker, TaskList list, TaskItem task) {
    }

    @FXML private StackPane root;
    @FXML private ToggleGroup pages;
    @FXML private Label dateLabel;
    @FXML private ToggleButton todayButton;
    @FXML private ToggleButton matrixButton;
    @FXML private ToggleButton settingsButton;
    @FXML private ToggleButton tasksButton;
    @FXML private ToggleButton tableButton;
    @FXML private ToggleButton focusButton;
    @FXML private ToggleButton notesButton;
    @FXML private ToggleButton sketchesButton;
    @FXML private ToggleButton progressButton;
    @FXML private VBox areaBox;
    @FXML private Button widgetsButton;
    @FXML private Button quitButton;
    @FXML private Button logoutButton;
    @FXML private TextField searchField;
    @FXML private Button newNoteButton;
    @FXML private Button newSketchButton;
    @FXML private Button newAreaButton;
    @FXML private Label pageTitle;
    @FXML private Label pageSubtitle;
    @FXML private ScrollPane pageScroller;

    private final OceanBackground ocean = new OceanBackground();
    private final UndoBar undoBar = new UndoBar();
    private final StatsView statsView = new StatsView();
    private AppData data;
    private WindowManager windows;
    private Page page = Page.TODAY;
    /** The area chosen in the sidebar, or null. */
    private String area;
    /** The sidebar groups that are unfolded. */
    private final Set<String> openGroups = new HashSet<>(
            java.util.Arrays.stream(ListArea.values()).map(ListArea::label).toList());
    /** The area tab chosen above the task pages; null for All. */
    private ListArea scope;
    private SettingsView settingsView;
    private TaskTableView tableView;
    private FocusView focusView;

    /**
     * Typing in a sticker changes the data on every key press. Instead of redrawing the board
     * each time, we wait until nothing has changed for a quarter of a second, then redraw once.
     */
    private final PauseTransition refreshDelay = new PauseTransition(Duration.millis(250));

    /** Called by WindowManager right after the FXML is loaded. */
    public void init(AppData data, WindowManager windows) {
        this.data = data;
        this.windows = windows;

        settingsView = new SettingsView(data, windows);
        tableView = new TaskTableView(data, windows.store(), this, windows);
        focusView = new FocusView(data, windows);
        root.getChildren().add(0, ocean);
        root.getChildren().add(undoBar);
        StackPane.setAlignment(undoBar, Pos.BOTTOM_CENTER);
        StackPane.setMargin(undoBar, new Insets(0, 0, 24, 0));

        Icons.add(todayButton, "icon-calendar");
        Icons.add(matrixButton, "icon-matrix");
        Icons.add(settingsButton, "icon-settings");
        Icons.add(tasksButton, "icon-check");
        Icons.add(tableButton, "icon-table");
        Icons.add(focusButton, "icon-timer");
        Icons.add(notesButton, "icon-note");
        Icons.add(sketchesButton, "icon-brush");
        Icons.add(progressButton, "icon-chart");
        Icons.add(widgetsButton, "icon-widget");
        Icons.add(quitButton, "icon-power");
        Icons.add(logoutButton, "icon-logout");
        Icons.add(newNoteButton, "icon-plus");
        Icons.add(newSketchButton, "icon-plus");
        Icons.add(newAreaButton, "icon-plus");

        refreshDelay.setOnFinished(event -> refresh());
        data.addListener(refreshDelay::playFromStart);
        searchField.textProperty().addListener((obs, oldText, newText) -> refresh());
        refresh();
    }

    /** Called when the board gains or loses the focus. */
    void setActive(boolean active) {
        ocean.setMoving(active);
        if (active) {
            refresh(); // the date or what is overdue may have changed meanwhile
        }
    }

    /** Called after switching between light and dark. */
    void applyLook() {
        ocean.setLight(Look.isLight());
    }

    // ---------------------------------------------------------------------
    // Actions
    // ---------------------------------------------------------------------

    /** Asks which area the new list is for. Moodle lists come from the college calendar. */
    @FXML
    private void onNewTask() {
        ContextMenu menu = new ContextMenu();
        for (ListArea each : ListArea.values()) {
            MenuItem item = new MenuItem(each.label() + " list");
            item.setOnAction(event -> windows.createSticker(StickerType.TASK, null, each));
            menu.getItems().add(item);
        }
        menu.show(newAreaButton, javafx.geometry.Side.BOTTOM, 0, 4);
    }

    /** The order of tasks chosen in the list windows; the board's cards use it too. */
    kg.ecla.monday.model.TaskSort taskSort() {
        return data.getTaskSort();
    }

    /** At logout: the Focus page's timer must not keep counting. */
    void stopTimers() {
        focusView.stop();
    }

    @FXML
    private void onNewNote() {
        windows.createSticker(StickerType.NOTE, null);
    }

    @FXML
    private void onNewDrawing() {
        windows.createSticker(StickerType.DRAWING, null);
    }

    @FXML
    private void onPageChosen() {
        // Clicking the page that is already open would deselect it, so then the page just stays.
        if (pages.getSelectedToggle() != null) {
            page = Page.valueOf((String) pages.getSelectedToggle().getUserData());
        }
        area = null;
        searchField.clear();
        refresh();
        pageScroller.setVvalue(0);
    }

    @FXML
    private void onToggleWidgets() {
        windows.setWidgetsVisible(!windows.areWidgetsVisible());
        updateWidgetsButton();
    }

    @FXML
    private void onLogout() {
        windows.logout();
    }

    @FXML
    private void onQuit() {
        windows.quit();
    }

    /** Asks first; after that, the bar at the bottom can still bring the sticker back. */
    void deleteSticker(Sticker sticker) {
        int tasks = sticker.getTaskLists().stream().mapToInt(list -> list.getTasks().size()).sum();
        if (!Dialogs.confirm(root.getScene().getWindow(), "Delete \"" + sticker.getTitle() + "\"?",
                (tasks == 0 ? "" : "Its tasks will be deleted too: " + tasks + ". ")
                        + "You can still undo this for a few seconds.", "Delete")) {
            return;
        }
        int index = data.getStickers().indexOf(sticker);
        windows.deleteSticker(sticker);
        offerUndo("Deleted \"" + sticker.getTitle() + "\"", () -> data.restoreSticker(sticker, index));
    }

    void offerUndo(String text, Runnable undo) {
        undoBar.offer(text, undo);
    }

    void tickTask(Sticker sticker, TaskList list, TaskItem task, boolean done) {
        data.setTaskDone(list, task, done);
        windows.refreshTasks(sticker);
    }

    // ---------------------------------------------------------------------
    // Redrawing
    // ---------------------------------------------------------------------

    void refresh() {
        dateLabel.setText(DATE.format(LocalDate.now()));
        refreshAreas();
        updateWidgetsButton();
        for (var toggle : pages.getToggles()) {
            toggle.setSelected(area == null && searchField.getText().isBlank()
                    && page.name().equals(toggle.getUserData()));
        }

        if (!searchField.getText().isBlank()) {
            showCards("Search", searchField.getText().strip(),
                    data.getStickers().stream().filter(s -> s.matches(searchField.getText().strip())).toList(),
                    "Nothing found.");
        } else if (area != null) {
            List<Sticker> stickers = ofType(StickerType.TASK).stream()
                    .filter(s -> s.findList(area) != null).toList();
            showCards(area, openText(countOpen(stickers)), stickers, "");
        } else {
            switch (page) {
                case TODAY -> showToday();
                case MATRIX -> show("Priorities", "Drag a task to change how important or urgent it is",
                        new MatrixView(data, this, windows));
                case SETTINGS -> show("Settings", "Make Monday yours", settingsView);
                case TASKS -> {
                    List<Sticker> lists = ofType(StickerType.TASK).stream().filter(this::inScope).toList();
                    showCards("All tasks", openText(countOpen(lists)), lists,
                            "No task lists yet. Create one with the Task list button.");
                    addScopeSwitch();
                }
                case FOCUS -> show("Focus", focusView.summary(), focusView);
                case TABLE -> show("Task table", tableView.refresh(), tableView);
                case NOTES -> showCards("Notes", "Thoughts worth keeping", ofType(StickerType.NOTE),
                        "No notes yet. Create one with the Note button.");
                case SKETCHES -> showCards("Sketches", "Doodles and diagrams", ofType(StickerType.DRAWING),
                        "No sketches yet. Create one with the Sketch button.");
                case PROGRESS -> {
                    statsView.refresh(new TaskStats(data));
                    show("Progress", "How the week is flowing", statsView);
                }
            }
        }
    }

    private void show(String title, String subtitle, Node content) {
        pageTitle.setText(title);
        pageSubtitle.setText(subtitle);
        if (pageScroller.getContent() != content) {
            pageScroller.setContent(content);
        }
    }

    /** A page of cards, newest first. */
    private void showCards(String title, String subtitle, List<Sticker> stickers, String emptyMessage) {
        FlowPane cards = new FlowPane(16, 16);
        cards.setRowValignment(VPos.TOP);
        cards.getStyleClass().add("page");
        for (int i = stickers.size() - 1; i >= 0; i--) {
            cards.getChildren().add(new StickerCard(stickers.get(i), this, windows));
        }
        if (stickers.isEmpty()) {
            cards.getChildren().add(message(emptyMessage));
        }
        show(title, subtitle, cards);
    }

    /** Every task with a deadline, grouped by how soon it is due. */
    private void showToday() {
        LocalDateTime now = LocalDateTime.now();
        LocalDate today = now.toLocalDate();
        Map<String, List<DueTask>> groups = new LinkedHashMap<>();
        for (String name : List.of("Overdue", "Today", "Next 7 days", "Later")) {
            groups.put(name, new ArrayList<>());
        }
        for (Sticker sticker : data.getStickers()) {
            if (!inScope(sticker)) {
                continue;
            }
            for (TaskList list : sticker.getTaskLists()) {
                for (TaskItem task : list.getTasks()) {
                    if (task.isDone() || task.getDueAt() == null) {
                        continue;
                    }
                    LocalDate day = task.getDueAt().toLocalDate();
                    String group = task.getDueAt().isBefore(now) ? "Overdue"
                            : day.equals(today) ? "Today"
                            : day.isBefore(today.plusDays(8)) ? "Next 7 days" : "Later";
                    groups.get(group).add(new DueTask(sticker, list, task));
                }
            }
        }

        VBox content = new VBox(22);
        content.getStyleClass().add("page");
        groups.forEach((name, tasks) -> {
            if (!tasks.isEmpty()) {
                tasks.sort(Comparator.comparing(due -> due.task().getDueAt()));
                content.getChildren().add(dueGroup(name, tasks));
            }
        });
        if (content.getChildren().isEmpty()) {
            content.getChildren().add(message(
                    "Calm waters: no deadlines. Monday asks for one when you add a task."));
        }
        // What was finished in the last 7 days stays visible, crossed out; the tick can be taken back.
        List<DueTask> done = new ArrayList<>();
        for (Sticker sticker : data.getStickers()) {
            if (!inScope(sticker)) {
                continue;
            }
            for (TaskList list : sticker.getTaskLists()) {
                for (TaskItem task : list.getTasks()) {
                    if (task.isDone() && task.getCompletedAt() != null && task.getCompletedAt().isAfter(now.minusDays(7))) {
                        done.add(new DueTask(sticker, list, task));
                    }
                }
            }
        }
        if (!done.isEmpty()) {
            done.sort(Comparator.comparing((DueTask due) -> due.task().getCompletedAt()).reversed());
            content.getChildren().add(dueGroup("Done", done));
        }

        int urgent = groups.get("Overdue").size() + groups.get("Today").size();
        show("Today", urgent == 0 ? "Nothing is due today" : urgent + " due now", content);
        addScopeSwitch();
    }

    private boolean inScope(Sticker sticker) {
        return scope == null || sticker.getType() != StickerType.TASK || sticker.getArea() == scope;
    }

    /** Tabs above the page: All / My / Home / Study / Moodle. */
    private void addScopeSwitch() {
        ToggleGroup group = new ToggleGroup();
        HBox buttons = new HBox(6);
        buttons.getStyleClass().add("scope-switch");
        List<ListArea> tabs = new ArrayList<>();
        tabs.add(null); // All
        tabs.addAll(List.of(ListArea.values()));
        for (ListArea each : tabs) {
            String name = each == null ? "All" : each.label();
            ToggleButton button = new ToggleButton(name);
            button.setId("scope" + name);
            button.getStyleClass().add("soft-button");
            button.setToggleGroup(group);
            button.setSelected(each == scope);
            button.setOnAction(event -> {
                scope = each;
                refresh();
            });
            buttons.getChildren().add(button);
        }
        Node content = pageScroller.getContent();
        if (content instanceof FlowPane cards) {
            buttons.prefWidthProperty().bind(cards.widthProperty()); // a row of its own above the cards
        }
        if (content instanceof Pane pane) {
            pane.getChildren().add(0, buttons);
        }
    }

    private Node dueGroup(String name, List<DueTask> tasks) {
        Label heading = new Label(name);
        heading.getStyleClass().add("section-title");
        VBox rows = new VBox(6, heading);
        for (DueTask due : tasks) {
            Label areaName = new Label(due.list().getName());
            areaName.getStyleClass().add("area-tag");
            areaName.setMinWidth(Region.USE_PREF_SIZE);
            TaskRow row = new TaskRow(due.task(),
                    done -> tickTask(due.sticker(), due.list(), due.task(), done), areaName);
            row.getStyleClass().addAll("due-row", due.sticker().getTheme());
            rows.getChildren().add(row);
        }
        rows.setMaxWidth(760);
        return rows;
    }

    /** The sidebar's three groups: task lists, notes and sketches. */
    private void refreshAreas() {
        if (area != null && !data.allListNames().contains(area)) {
            area = null; // it was renamed or deleted
        }
        areaBox.getChildren().clear();

        // Task lists in four groups: My, Home, Study and Moodle.
        java.util.Map<ListArea, List<Node>> groups = new java.util.EnumMap<>(ListArea.class);
        for (ListArea each : ListArea.values()) {
            groups.put(each, new ArrayList<>());
        }
        for (String name : data.allListNames()) {
            List<Sticker> stickers = ofType(StickerType.TASK).stream()
                    .filter(s -> s.findList(name) != null).toList();
            ToggleButton button = sidebarItem(name, stickers.get(0), String.valueOf(countOpen(stickers)));
            button.setSelected(name.equals(area));
            button.setOnAction(event -> {
                area = name;
                searchField.clear();
                refresh();
            });
            ListArea now = stickers.get(0).getArea();
            ContextMenu moveMenu = new ContextMenu();
            for (ListArea other : ListArea.values()) {
                if (other != now) {
                    MenuItem move = new MenuItem("Move to " + other.label());
                    move.setOnAction(event -> {
                        stickers.forEach(sticker -> sticker.setArea(other));
                        data.changed();
                    });
                    moveMenu.getItems().add(move);
                }
            }
            button.setContextMenu(moveMenu);
            groups.get(now).add(button);
        }
        groups.forEach((each, items) -> addGroup(each.label(), items));
        addGroup("Notes", stickerItems(StickerType.NOTE));
        addGroup("Sketches", stickerItems(StickerType.DRAWING));
    }

    /** Notes and sketches open right from the sidebar. */
    private List<Node> stickerItems(StickerType type) {
        List<Node> items = new ArrayList<>();
        for (Sticker sticker : ofType(type)) {
            ToggleButton button = sidebarItem(sticker.getTitle(), sticker, "");
            button.setOnAction(event -> {
                button.setSelected(false);
                windows.showSticker(sticker);
            });
            items.add(button);
        }
        return items;
    }

    private void addGroup(String name, List<Node> items) {
        if (items.isEmpty()) {
            return;
        }
        String key = name;
        boolean open = openGroups.contains(key);
        Button heading = new Button(name + " (" + items.size() + ")");
        Icons.add(heading, open ? "icon-open-group" : "icon-closed-group");
        heading.getStyleClass().add("sidebar-heading");
        heading.setMaxWidth(Double.MAX_VALUE);
        heading.setOnAction(event -> {
            if (!openGroups.remove(key)) {
                openGroups.add(key);
            }
            refreshAreas();
        });
        areaBox.getChildren().add(heading);
        if (open) {
            areaBox.getChildren().addAll(items);
        }
    }

    private ToggleButton sidebarItem(String name, Sticker sticker, String countText) {
        Region dot = new Region();
        dot.getStyleClass().addAll("area-dot", sticker.getTheme());
        Label label = new Label(name);
        label.setMinWidth(0);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Label count = new Label(countText);
        count.getStyleClass().add("area-count");
        count.setMinWidth(Region.USE_PREF_SIZE);
        HBox row = new HBox(10, dot, label, spacer, count);
        row.setAlignment(Pos.CENTER_LEFT);

        ToggleButton button = new ToggleButton();
        button.setGraphic(row);
        button.setAccessibleText(name);
        button.getStyleClass().add("nav-button");
        button.setMaxWidth(Double.MAX_VALUE);
        row.prefWidthProperty().bind(areaBox.widthProperty().subtract(24)); // 24 = the button's padding
        return button;
    }

    private void updateWidgetsButton() {
        int count = windows.widgetCount();
        String action = windows.areWidgetsVisible() ? "Hide widgets" : "Show widgets";
        widgetsButton.setText(count == 0 ? action : action + " (" + count + ")");
        widgetsButton.setDisable(count == 0);
    }

    private List<Sticker> ofType(StickerType type) {
        return data.getStickers().stream().filter(s -> s.getType() == type).toList();
    }

    private static int countOpen(List<Sticker> stickers) {
        int open = 0;
        for (Sticker sticker : stickers) {
            for (TaskList list : sticker.getTaskLists()) {
                open += list.getTasks().size() - list.countDone();
            }
        }
        return open;
    }

    private static String openText(int open) {
        return open == 0 ? "All done" : open == 1 ? "1 task to do" : open + " tasks to do";
    }

    private static Label message(String text) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.getStyleClass().add("empty-message");
        return label;
    }
}
