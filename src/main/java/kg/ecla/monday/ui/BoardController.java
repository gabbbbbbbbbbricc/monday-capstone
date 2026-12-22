package kg.ecla.monday.ui;

import kg.ecla.monday.model.Space;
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
    @FXML private HBox spaceTabs;
    @FXML private Button widgetsButton;
    @FXML private Button quitButton;
    @FXML private Button accountButton;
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
    /** The ids of the spaces that are folded shut in the sidebar. */
    private final Set<String> closedSpaces = new HashSet<>();
    /** The space tab chosen at the top; null for All. Every page then shows only that space. */
    private Space scope;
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
        // Small screens (a small laptop with large Windows scaling): a tighter sidebar, so Quit stays visible.
        root.heightProperty().addListener((obs, was, height) -> {
            boolean small = height.doubleValue() < 640;
            if (small != root.getStyleClass().contains("compact")) {
                if (small) {
                    root.getStyleClass().add("compact");
                } else {
                    root.getStyleClass().remove("compact");
                }
            }
        });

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
        showAccount();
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

    @FXML
    private void onNewTask() {
        createIn(StickerType.TASK, newAreaButton);
    }

    /** In the open space; on the "All" tab a small menu asks which space. */
    private void createIn(StickerType type, Button button) {
        if (scope != null) {
            windows.createSticker(type, null, scope);
            return;
        }
        ContextMenu menu = new ContextMenu();
        for (Space space : data.getSpaces()) {
            MenuItem item = new MenuItem("In " + space.getName());
            item.setOnAction(event -> windows.createSticker(type, null, space));
            menu.getItems().add(item);
        }
        menu.show(button, javafx.geometry.Side.BOTTOM, 0, 4);
    }

    /** The space tab that is open, or null for All. New stickers from widgets go there too. */
    Space currentSpace() {
        return scope;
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
        createIn(StickerType.NOTE, newNoteButton);
    }

    @FXML
    private void onNewDrawing() {
        createIn(StickerType.DRAWING, newSketchButton);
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

    private void showAccount() {
        String name = windows.store().username();
        accountButton.setText(name);
        accountButton.setGraphic(Avatar.of(data.getAvatar(), name, 26));
        accountButton.setTooltip(new javafx.scene.control.Tooltip("Your account: change the picture or log out"));
    }

    /** Change or remove the picture, or log out to open another account. */
    @FXML
    private void onAccount() {
        MenuItem picture = new MenuItem("Change picture...");
        picture.setOnAction(event -> {
            javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
            chooser.setTitle("Choose your picture");
            chooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("Pictures",
                    "*.png", "*.jpg", "*.jpeg", "*.gif", "*.bmp"));
            java.io.File file = chooser.showOpenDialog(root.getScene().getWindow());
            if (file != null) {
                setAvatar(file.toPath());
            }
        });
        MenuItem remove = new MenuItem("Remove picture");
        remove.setDisable(data.getAvatar().isEmpty());
        remove.setOnAction(event -> {
            data.setAvatar("");
            data.changed();
            showAccount();
        });
        MenuItem logout = new MenuItem("Log out");
        logout.setId("logoutItem");
        javafx.scene.layout.Region door = new javafx.scene.layout.Region();
        door.getStyleClass().addAll("icon", "icon-logout");
        logout.setGraphic(door);
        logout.setOnAction(event -> windows.logout()); // saves, closes everything; the login can open another account
        MenuItem about = new MenuItem("About Monday");
        about.setId("aboutItem");
        about.setOnAction(event -> Dialogs.about(root.getScene().getWindow()));
        ContextMenu menu = new ContextMenu(picture, remove, new javafx.scene.control.SeparatorMenuItem(), about,
                new javafx.scene.control.SeparatorMenuItem(), logout);
        menu.show(accountButton, javafx.geometry.Side.TOP, 0, -4);
    }

    /** Also used by tests. Returns false (and says so) if the file is not a picture. */
    boolean setAvatar(java.nio.file.Path file) {
        try {
            data.setAvatar(Avatar.fromFile(file));
            data.changed();
            showAccount();
            return true;
        } catch (java.io.IOException | RuntimeException e) {
            Dialogs.choose(root.getScene().getWindow(), "This picture could not be used",
                    "Choose a PNG, JPG, GIF or BMP picture.", "OK", "Choose another");
            return false;
        }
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
        if (scope != null && !data.getSpaces().contains(scope)) {
            scope = null; // it was deleted
        }
        refreshTabs();
        refreshAreas();
        updateWidgetsButton();
        for (var toggle : pages.getToggles()) {
            toggle.setSelected(area == null && searchField.getText().isBlank()
                    && page.name().equals(toggle.getUserData()));
        }

        if (!searchField.getText().isBlank()) {
            showCards("Search", searchField.getText().strip(),
                    data.getStickers().stream().filter(s -> s.matches(searchField.getText().strip())).toList(),
                    null);
        } else if (area != null) {
            List<Sticker> stickers = ofType(StickerType.TASK).stream()
                    .filter(s -> s.findList(area) != null).toList();
            showCards(area, openText(countOpen(stickers)), stickers, null);
        } else {
            switch (page) {
                case TODAY -> showToday();
                case MATRIX -> show("Priorities", "Drag a task to change how important or urgent it is",
                        new MatrixView(data, this, windows, this::inScope));
                case SETTINGS -> show("Settings", "Make Monday yours", settingsView);
                case TASKS -> {
                    List<Sticker> lists = ofType(StickerType.TASK).stream().filter(this::inScope).toList();
                    showCards("All tasks", openText(countOpen(lists)), lists, StickerType.TASK);
                }
                case FOCUS -> show("Focus", focusView.summary(), focusView);
                case TABLE -> {
                    tableView.showSpace(scope);
                    show("Task table", tableView.refresh(), tableView);
                }
                case NOTES -> showCards("Notes", "Thoughts worth keeping", inScope(StickerType.NOTE), StickerType.NOTE);
                case SKETCHES -> showCards("Sketches", "Doodles and diagrams", inScope(StickerType.DRAWING),
                        StickerType.DRAWING);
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

    /** A page of cards, newest first. When it is empty, a hint says what to do (kind: what can be made here). */
    private void showCards(String title, String subtitle, List<Sticker> stickers, StickerType kind) {
        FlowPane cards = new FlowPane(16, 16);
        cards.setRowValignment(VPos.TOP);
        cards.getStyleClass().add("page");
        for (int i = stickers.size() - 1; i >= 0; i--) {
            cards.getChildren().add(new StickerCard(stickers.get(i), this, windows));
        }
        if (stickers.isEmpty()) {
            cards.getChildren().add(emptyHint(kind));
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
            content.getChildren().add(emptyState("Calm waters: no deadlines",
                    "Tasks with a deadline show up here, from the most urgent. Monday asks for a deadline "
                            + "when you add a task, and deadlines from your calendars arrive by themselves.",
                    "Task list", event -> createIn(StickerType.TASK, (Button) event.getSource())));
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
    }

    private boolean inScope(Sticker sticker) {
        return scope == null || scope.getId().equals(sticker.getSpaceId());
    }

    private List<Sticker> inScope(StickerType type) {
        return ofType(type).stream().filter(this::inScope).toList();
    }

    private Node dueGroup(String name, List<DueTask> tasks) {
        Label heading = new Label(name);
        heading.getStyleClass().add("section-title");
        VBox rows = new VBox(6, heading);
        for (DueTask due : tasks) {
            Label areaName = ListTag.of(due.sticker(), due.list(), 160, data, windows);
            TaskRow row = new TaskRow(due.task(),
                    done -> tickTask(due.sticker(), due.list(), due.task(), done), areaName);
            row.getStyleClass().addAll("due-row", due.sticker().getTheme());
            rows.getChildren().add(row);
        }
        rows.setMaxWidth(760);
        return rows;
    }

    // ---------------------------------------------------------------------
    // Spaces: tabs at the top, folders in the sidebar
    // ---------------------------------------------------------------------

    /** "All", one tab per space, and "+" for a new space. Right-click a tab to rename or delete it. */
    private void refreshTabs() {
        spaceTabs.getChildren().clear();
        ToggleGroup group = new ToggleGroup();
        spaceTabs.getChildren().add(tab("All", null, group));
        for (Space space : data.getSpaces()) {
            ToggleButton tab = tab(space.getName(), space, group);
            tab.setContextMenu(spaceMenu(space));
            dragToReorder(tab, space);
            spaceTabs.getChildren().add(tab);
        }
        Button add = new Button();
        add.setId("newSpaceButton");
        add.getStyleClass().addAll("soft-button", "space-tab");
        Icons.apply(add, "icon-plus", "New space, for example Work or Courses");
        add.setOnAction(event -> newSpace());
        spaceTabs.getChildren().add(add);
    }

    /** A tab can be dragged left or right; where it is dropped, it stays (saved with the spaces). */
    private void dragToReorder(ToggleButton tab, Space space) {
        javafx.scene.input.DataFormat format = javafx.scene.input.DataFormat.PLAIN_TEXT;
        tab.setOnDragDetected(event -> {
            javafx.scene.input.Dragboard board = tab.startDragAndDrop(javafx.scene.input.TransferMode.MOVE);
            board.setContent(java.util.Map.of(format, "space:" + space.getId()));
            board.setDragView(tab.snapshot(null, null), event.getX(), event.getY());
            tab.getStyleClass().add("dragging");
            event.consume();
        });
        tab.setOnDragOver(event -> {
            Object text = event.getDragboard().getContent(format);
            if (text instanceof String s && s.startsWith("space:") && !s.equals("space:" + space.getId())) {
                event.acceptTransferModes(javafx.scene.input.TransferMode.MOVE);
                boolean before = event.getX() < tab.getWidth() / 2;
                tab.pseudoClassStateChanged(DROP_BEFORE, before);
                tab.pseudoClassStateChanged(DROP_AFTER, !before);
            }
            event.consume();
        });
        tab.setOnDragExited(event -> {
            tab.pseudoClassStateChanged(DROP_BEFORE, false);
            tab.pseudoClassStateChanged(DROP_AFTER, false);
        });
        tab.setOnDragDropped(event -> {
            Object text = event.getDragboard().getContent(format);
            boolean done = false;
            if (text instanceof String s && s.startsWith("space:")) {
                Space moved = data.getSpaces().stream().filter(x -> ("space:" + x.getId()).equals(s)).findFirst().orElse(null);
                if (moved != null && moved != space) {
                    dropSpace(moved, space, event.getX() < tab.getWidth() / 2);
                    done = true;
                }
            }
            event.setDropCompleted(done);
            event.consume();
        });
        tab.setOnDragDone(event -> tab.getStyleClass().remove("dragging"));
    }

    /** Puts "moved" just before or after "target". Also used by tests. */
    void dropSpace(Space moved, Space target, boolean before) {
        List<Space> others = new ArrayList<>(data.getSpaces());
        others.remove(moved);
        int index = others.indexOf(target) + (before ? 0 : 1);
        data.moveSpace(moved, index);
    }

    private static final javafx.css.PseudoClass DROP_BEFORE = javafx.css.PseudoClass.getPseudoClass("drop-before");
    private static final javafx.css.PseudoClass DROP_AFTER = javafx.css.PseudoClass.getPseudoClass("drop-after");

    private ToggleButton tab(String name, Space space, ToggleGroup group) {
        ToggleButton tab = new ToggleButton(name);
        tab.setId(space == null ? "spaceAll" : "space-" + space.getId());
        tab.getStyleClass().addAll("soft-button", "space-tab");
        if (space != null) {
            Region dot = new Region();
            dot.getStyleClass().addAll("area-dot", space.getColor());
            tab.setGraphic(dot);
        }
        tab.setToggleGroup(group);
        tab.setSelected(scope == space);
        tab.setOnAction(event -> openSpace(space));
        return tab;
    }

    /** Shows only this space everywhere (null: everything), and unfolds it in the sidebar. */
    void openSpace(Space space) {
        scope = space;
        if (space != null) {
            closedSpaces.remove(space.getId());
        }
        area = null;
        searchField.clear();
        refresh();
    }

    private void newSpace() {
        String name = Dialogs.ask(root.getScene().getWindow(), "New space",
                "A space keeps its own task lists, notes, sketches and calendars, for example Work or Courses.",
                "", "Create", this::spaceNameProblem);
        if (name != null) {
            openSpace(data.addSpace(name));
        }
    }

    private String spaceNameProblem(String name) {
        return name.isEmpty() ? "Give the space a name."
                : data.spaceNamed(name) != null ? "There is a space called \"" + name + "\" already." : null;
    }

    private ContextMenu spaceMenu(Space space) {
        MenuItem rename = new MenuItem("Rename...");
        rename.setOnAction(event -> {
            String name = Dialogs.ask(root.getScene().getWindow(), "Rename \"" + space.getName() + "\"", "",
                    space.getName(), "Rename", text -> text.equalsIgnoreCase(space.getName()) ? null : spaceNameProblem(text));
            if (name != null) {
                data.renameSpace(space, name);
            }
        });
        ContextMenu colors = new ContextMenu();
        javafx.scene.control.Menu color = new javafx.scene.control.Menu("Colour");
        for (String theme : Sticker.THEMES.subList(0, 9)) {
            Region dot = new Region();
            dot.getStyleClass().addAll("area-dot", theme);
            MenuItem item = new MenuItem("", dot);
            item.setOnAction(event -> {
                space.setColor(theme);
                data.changed();
            });
            color.getItems().add(item);
        }
        MenuItem delete = new MenuItem("Delete...");
        delete.setDisable(data.getSpaces().size() < 2);
        delete.setOnAction(event -> deleteSpace(space));
        return new ContextMenu(rename, color, new javafx.scene.control.SeparatorMenuItem(), delete);
    }

    /** Nothing is lost: what is in the space moves to the space that is chosen. */
    private void deleteSpace(Space space) {
        List<Space> others = data.getSpaces().stream().filter(other -> other != space).toList();
        long items = data.getStickers().stream().filter(s -> space.getId().equals(s.getSpaceId())).count();
        Space moveTo = Dialogs.pick(root.getScene().getWindow(), "Delete \"" + space.getName() + "\"?",
                items == 0 ? "The space is empty. Its calendars, if any, move to the space you choose."
                        : "Its " + items + (items == 1 ? " list, note or sketch moves" : " lists, notes and sketches move")
                        + " to the space you choose. Nothing is deleted.", others, "Delete space");
        if (moveTo != null) {
            data.deleteSpace(space, moveTo);
        }
    }

    /** The sidebar: one folder per space with its task lists, notes and sketches. */
    private void refreshAreas() {
        if (area != null && !data.allListNames().contains(area)) {
            area = null; // it was renamed or deleted
        }
        areaBox.getChildren().clear();
        for (Space space : data.getSpaces()) {
            if (scope != null && scope != space) {
                continue; // the tab at the top shows one space only
            }
            List<Node> items = new ArrayList<>();
            List<Sticker> here = data.getStickers().stream().filter(s -> space.getId().equals(s.getSpaceId())).toList();
            for (String name : data.allListNames()) {
                List<Sticker> stickers = here.stream()
                        .filter(s -> s.getType() == StickerType.TASK && s.findList(name) != null).toList();
                if (stickers.isEmpty()) {
                    continue;
                }
                ToggleButton button = sidebarItem(name, stickers.get(0), String.valueOf(countOpen(stickers)), "icon-check");
                button.setSelected(name.equals(area));
                button.setOnAction(event -> {
                    area = name;
                    searchField.clear();
                    refresh();
                });
                TaskList list = stickers.get(0).findList(name);
                button.setTooltip(new javafx.scene.control.Tooltip(list.getFullName()));
                button.setContextMenu(itemMenu(stickers, list));
                items.add(button);
            }
            for (StickerType type : List.of(StickerType.NOTE, StickerType.DRAWING)) {
                for (Sticker sticker : here.stream().filter(s -> s.getType() == type).toList()) {
                    ToggleButton button = sidebarItem(sticker.getTitle(), sticker, "",
                            type == StickerType.NOTE ? "icon-note" : "icon-brush");
                    button.setOnAction(event -> {
                        button.setSelected(false);
                        windows.showSticker(sticker);
                    });
                    button.setContextMenu(itemMenu(List.of(sticker), null));
                    items.add(button);
                }
            }
            addFolder(space, items);
        }
        Button add = new Button("New space");
        add.getStyleClass().addAll("nav-button", "sidebar-add");
        Icons.add(add, "icon-plus");
        add.setMaxWidth(Double.MAX_VALUE);
        add.setOnAction(event -> newSpace());
        areaBox.getChildren().add(add);
    }

    /** Right-click on a list, note or sketch: move it to another space (and rename a list). */
    private ContextMenu itemMenu(List<Sticker> stickers, TaskList list) {
        ContextMenu menu = new ContextMenu();
        if (list != null) {
            menu.getItems().addAll(ListTag.menu(stickers.get(0), list, areaBox, data, windows).getItems().subList(1, 4));
            menu.getItems().add(new javafx.scene.control.SeparatorMenuItem());
        }
        String now = stickers.get(0).getSpaceId();
        for (Space other : data.getSpaces()) {
            if (!other.getId().equals(now)) {
                MenuItem move = new MenuItem("Move to " + other.getName());
                move.setOnAction(event -> {
                    stickers.forEach(sticker -> sticker.setSpaceId(other.getId()));
                    data.changed();
                });
                menu.getItems().add(move);
            }
        }
        return menu;
    }

    /** A space's heading: a click opens that space's tab; a click on the open space folds it. */
    private void addFolder(Space space, List<Node> items) {
        boolean open = !closedSpaces.contains(space.getId());
        Button heading = new Button(space.getName() + " (" + items.size() + ")");
        heading.setId("folder-" + space.getId());
        Icons.add(heading, open ? "icon-open-group" : "icon-closed-group");
        heading.getStyleClass().addAll("sidebar-heading", "space-heading", space.getColor());
        heading.setMaxWidth(Double.MAX_VALUE);
        heading.setContextMenu(spaceMenu(space));
        heading.setOnAction(event -> {
            if (scope != space) {
                openSpace(space);
            } else if (!closedSpaces.remove(space.getId())) {
                closedSpaces.add(space.getId());
                refreshAreas();
            } else {
                refreshAreas();
            }
        });
        areaBox.getChildren().add(heading);
        if (open) {
            if (items.isEmpty()) {
                Label empty = new Label("Empty for now");
                empty.getStyleClass().add("sidebar-empty");
                areaBox.getChildren().add(empty);
            }
            areaBox.getChildren().addAll(items);
        }
    }

    private ToggleButton sidebarItem(String name, Sticker sticker, String countText, String iconClass) {
        Region dot = new Region();
        dot.getStyleClass().addAll("icon", "sidebar-kind", iconClass, sticker.getTheme());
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

    /** What an empty page says, and a button that does the first step. */
    private Node emptyHint(StickerType kind) {
        String where = scope == null ? "" : " in " + scope.getName();
        if (kind == null) {
            return searchField.getText().isBlank()
                    ? emptyState("Empty for now", "This list has no tasks.", null, null)
                    : emptyState("Nothing found", "Try another word. Search looks in list names, tasks and notes.",
                            "Clear search", event -> searchField.clear());
        }
        return switch (kind) {
            case TASK -> emptyState("No task lists here yet",
                    "A task list keeps tasks that belong together, for example Homework or Shopping" + where + ".",
                    "Task list", event -> createIn(StickerType.TASK, (Button) event.getSource()));
            case NOTE -> emptyState("No notes here yet",
                    "A note keeps text, lists and pictures. It can also stay on the desktop as a widget.",
                    "Note", event -> createIn(StickerType.NOTE, (Button) event.getSource()));
            case DRAWING -> emptyState("No sketches here yet",
                    "A sketch is a page to draw on with the mouse or a pen: ideas, diagrams, doodles.",
                    "Sketch", event -> createIn(StickerType.DRAWING, (Button) event.getSource()));
        };
    }

    private static Node emptyState(String title, String hint, String action,
                                   javafx.event.EventHandler<javafx.event.ActionEvent> onAction) {
        Label heading = new Label(title);
        heading.getStyleClass().add("empty-title");
        heading.setWrapText(true);
        Label text = new Label(hint);
        text.setWrapText(true);
        text.getStyleClass().add("empty-message");
        VBox box = new VBox(8, heading, text);
        box.getStyleClass().addAll("empty-state", "theme-lagoon");
        box.setPrefWidth(460);
        box.setMaxWidth(460);
        heading.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        text.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        if (action != null) {
            Button button = new Button(action);
            button.setId("emptyAction");
            button.getStyleClass().add("primary-button");
            if (!action.startsWith("Clear")) {
                Icons.add(button, "icon-plus"); // it makes something new
            }
            button.setOnAction(onAction);
            VBox.setMargin(button, new javafx.geometry.Insets(6, 0, 0, 0));
            box.getChildren().add(button);
        }
        return box;
    }
}
