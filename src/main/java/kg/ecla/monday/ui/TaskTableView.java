package kg.ecla.monday.ui;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import kg.ecla.monday.db.AppStore;
import kg.ecla.monday.model.AppData;
import kg.ecla.monday.model.ListReport;
import kg.ecla.monday.model.Sticker;
import kg.ecla.monday.model.TaskItem;
import kg.ecla.monday.model.TaskList;
import kg.ecla.monday.model.TaskRecord;
import kg.ecla.monday.ui.TaskDialog.Place;

import java.security.GeneralSecurityException;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * The "Task table" page: all tasks in one table with filters, and a report by list below it.
 *
 * The rows come straight from the database. Adding, editing and deleting change AppData like
 * everywhere else in Monday; that makes the board call refresh(), which saves and reads again.
 */
class TaskTableView extends VBox {

    private static final String ALL_LISTS = "All lists";
    private static final double ROW_HEIGHT = 36;

    private enum Status { ALL("All tasks"), OPEN("Not done yet"), OVERDUE("Overdue"), DONE("Done");
        private final String title;

        Status(String title) {
            this.title = title;
        }

        @Override
        public String toString() {
            return title; // what the choice box shows
        }
    }

    private final AppData data;
    private final AppStore store;
    private final BoardController board;
    private final WindowManager windows;

    private final ObservableList<TaskRecord> records = FXCollections.observableArrayList();
    private final FilteredList<TaskRecord> shown = new FilteredList<>(records);
    private final TableView<TaskRecord> table = new TableView<>();
    private final TableView<ListReport> report = new TableView<>();

    private final TextField titleFilter = new TextField();
    private final ComboBox<String> listFilter = new ComboBox<>();
    private static final String ALL_AREAS = "All spaces";
    /** One space (Study, Home, ...), so different parts of life don't get mixed up. Follows the tab on top. */
    private final ComboBox<String> areaFilter = new ComboBox<>();
    private final ComboBox<Status> statusFilter = new ComboBox<>(FXCollections.observableArrayList(Status.values()));
    private final Label count = new Label();

    TaskTableView(AppData data, AppStore store, BoardController board, WindowManager windows) {
        super(14);
        this.data = data;
        this.store = store;
        this.board = board;
        this.windows = windows;
        getStyleClass().addAll("page", "table-page");
        buildTable();
        buildReport();
        Label reportTitle = new Label("Report by list");
        reportTitle.getStyleClass().add("section-title");
        Button export = softButton("Export to CSV", this::exportReport);
        export.setId("exportReport");
        export.setTooltip(new javafx.scene.control.Tooltip("Save the report as a file that Excel opens as a table"));
        HBox reportRow = new HBox(8, reportTitle, spacer(), export);
        reportRow.setAlignment(Pos.CENTER_LEFT);
        getChildren().addAll(filters(), table, buttons(), reportRow, report);
    }

    /** Saves what has changed and shows what is in the database now. Returns a short summary. */
    String refresh() {
        TaskRecord selected = table.getSelectionModel().getSelectedItem();
        if (data.isUnsaved() && !store.save(data)) {
            return "Your last changes could not be saved, so the table may be out of date";
        }
        try {
            records.setAll(store.findTasks());
            report.getItems().setAll(store.countByList());
        } catch (SQLException | GeneralSecurityException e) {
            System.err.println("Could not read the tasks: " + e.getMessage());
            return "The tasks could not be read from the database";
        }
        refreshListFilter();
        refreshSpaceFilter();
        applyFilter();
        for (TaskRecord record : table.getItems()) {
            if (selected != null && record.id().equals(selected.id())) {
                table.getSelectionModel().select(record);
            }
        }
        report.setPrefHeight(ROW_HEIGHT * (report.getItems().size() + 1) + 4);
        return "Every task in one place";
    }

    // ---------------------------------------------------------------------
    // Filters
    // ---------------------------------------------------------------------

    private HBox filters() {
        titleFilter.setId("titleFilter");
        titleFilter.setPromptText("Type a word");
        titleFilter.setTooltip(new javafx.scene.control.Tooltip("Shows only tasks whose title contains this"));
        areaFilter.setTooltip(new javafx.scene.control.Tooltip("Shows only the tasks of one space"));
        listFilter.setTooltip(new javafx.scene.control.Tooltip("Shows only the tasks of one list"));
        statusFilter.setTooltip(new javafx.scene.control.Tooltip("All tasks, only the ones not done yet, overdue or done"));
        titleFilter.textProperty().addListener((obs, old, text) -> applyFilter());
        listFilter.setId("listFilter");
        listFilter.setValue(ALL_LISTS);
        listFilter.valueProperty().addListener((obs, old, value) -> applyFilter());
        areaFilter.setId("areaFilter");
        areaFilter.setValue(ALL_AREAS);
        areaFilter.valueProperty().addListener((obs, old, value) -> applyFilter());
        statusFilter.setId("statusFilter");
        statusFilter.setValue(Status.ALL);
        statusFilter.valueProperty().addListener((obs, old, value) -> applyFilter());
        Button clear = softButton("Clear", () -> {
            titleFilter.clear();
            listFilter.setValue(ALL_LISTS);
            statusFilter.setValue(Status.ALL);
            areaFilter.setValue(ALL_AREAS);
        });
        count.getStyleClass().add("page-subtitle");
        for (Region fixed : List.of(areaFilter, listFilter, statusFilter, count)) {
            fixed.setMinWidth(Region.USE_PREF_SIZE);
        }
        titleFilter.setMinWidth(90);
        // Each filter has its name above it, so it is clear what it does; they all work together.
        HBox row = new HBox(8, labelled("Title contains", titleFilter), labelled("Space", areaFilter),
                labelled("List", listFilter), labelled("Show", statusFilter), labelled(" ", clear), spacer(), count);
        row.setAlignment(Pos.BOTTOM_LEFT);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    /** Titles are encrypted in the database, so the filter works on the rows already decrypted. */
    private void applyFilter() {
        String text = titleFilter.getText().strip().toLowerCase(Locale.ROOT);
        String list = listFilter.getValue();
        Status status = statusFilter.getValue();
        String area = areaFilter.getValue();
        LocalDateTime now = LocalDateTime.now();
        shown.setPredicate(record -> record.title().toLowerCase(Locale.ROOT).contains(text)
                && (list == null || list.equals(ALL_LISTS) || list.equals(record.listName()))
                && switch (status) {
                    case ALL -> true;
                    case OPEN -> !record.done();
                    case OVERDUE -> record.isOverdue(now);
                    case DONE -> record.done();
                }
                && (area == null || area.equals(ALL_AREAS) || area.equals(record.spaceName())));
        count.setText(shown.size() + " of " + records.size());
        table.setPlaceholder(placeholder(records.isEmpty() ? "No tasks yet. Add the first one below."
                : "No task fits these filters."));
    }

    /** The tab at the top chose a space (or All): the table shows the same. */
    void showSpace(kg.ecla.monday.model.Space space) {
        refreshSpaceFilter();
        areaFilter.setValue(space == null ? ALL_AREAS : space.getName());
    }

    private static VBox labelled(String caption, Region control) {
        Label label = new Label(caption);
        label.getStyleClass().add("filter-caption");
        VBox box = new VBox(3, label, control);
        HBox.setHgrow(box, control instanceof TextField ? Priority.SOMETIMES : Priority.NEVER);
        return box;
    }

    private void refreshSpaceFilter() {
        List<String> names = new ArrayList<>(List.of(ALL_AREAS));
        data.getSpaces().forEach(space -> names.add(space.getName()));
        if (!names.equals(areaFilter.getItems())) {
            String chosen = areaFilter.getValue();
            areaFilter.getItems().setAll(names);
            areaFilter.setValue(names.contains(chosen) ? chosen : ALL_AREAS);
        }
    }

    private void refreshListFilter() {
        List<String> names = new ArrayList<>(List.of(ALL_LISTS));
        names.addAll(data.allListNames());
        if (!names.equals(listFilter.getItems())) {
            String chosen = listFilter.getValue();
            listFilter.getItems().setAll(names);
            listFilter.setValue(names.contains(chosen) ? chosen : ALL_LISTS);
        }
    }

    // ---------------------------------------------------------------------
    // The two tables
    // ---------------------------------------------------------------------

    private void buildTable() {
        TableColumn<TaskRecord, Boolean> done = column("Done", 60, TaskRecord::done);
        done.setCellFactory(col -> new DoneCell());
        TableColumn<TaskRecord, LocalDateTime> due = column("Deadline", 150, TaskRecord::dueAt);
        due.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(LocalDateTime dueAt, boolean empty) {
                super.updateItem(dueAt, empty);
                setText(empty || dueAt == null ? null : Deadlines.text(dueAt));
            }
        });
        table.setId("taskTable");
        table.getColumns().setAll(List.of(done, column("Task", 260, TaskRecord::title),
                column("List", 120, TaskRecord::listName),
                column("Space", 80, TaskRecord::spaceName), due,
                column("Priority", 130, TaskTableView::priority), column("Status", 90, TaskTableView::status)));
        List<Integer> narrowest = List.of(64, 120, 80, 70, 130, 90, 86);
        for (int i = 0; i < narrowest.size(); i++) {
            table.getColumns().get(i).setMinWidth(narrowest.get(i));
        }
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setFixedCellSize(ROW_HEIGHT);
        table.setPrefHeight(ROW_HEIGHT * 9);

        SortedList<TaskRecord> sorted = new SortedList<>(shown);
        sorted.comparatorProperty().bind(table.comparatorProperty()); // clicking a column head sorts
        table.setItems(sorted);
        table.setRowFactory(view -> {
            TableRow<TaskRecord> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    edit();
                }
            });
            return row;
        });
        table.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.DELETE) {
                delete();
            } else if (event.getCode() == KeyCode.ENTER) {
                edit();
            }
        });
    }

    private void buildReport() {
        report.setId("reportTable");
        report.getColumns().setAll(List.of(column("List", 220, ListReport::listName),
                column("Tasks", 90, ListReport::total), column("Open", 90, ListReport::open),
                column("Overdue", 90, ListReport::overdue), column("Done", 90, ListReport::done),
                column("Finished", 110, row -> row.percentDone() + "%")));
        report.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        report.setFixedCellSize(ROW_HEIGHT);
        report.setPlaceholder(placeholder("No task lists yet."));
        report.setMinHeight(Region.USE_PREF_SIZE);
    }

    private static <R, V> TableColumn<R, V> column(String title, double width, Function<R, V> value) {
        TableColumn<R, V> column = new TableColumn<>(title);
        column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(value.apply(cell.getValue())));
        column.setPrefWidth(width);
        return column;
    }

    private static String priority(TaskRecord record) {
        return record.important() && record.urgent() ? "Important, urgent"
                : record.important() ? "Important" : record.urgent() ? "Urgent" : "";
    }

    private static String status(TaskRecord record) {
        return record.done() ? "Done" : record.isOverdue(LocalDateTime.now()) ? "Overdue" : "Open";
    }

    /** A tick box that finishes the task right in the table. */
    private class DoneCell extends TableCell<TaskRecord, Boolean> {

        private final CheckBox box = new CheckBox();

        DoneCell() {
            setAlignment(Pos.CENTER);
            box.setOnAction(event -> {
                Entry entry = find(getTableRow().getItem());
                if (entry != null) {
                    board.tickTask(entry.place().sticker(), entry.place().list(), entry.task(), box.isSelected());
                }
            });
        }

        @Override
        protected void updateItem(Boolean done, boolean empty) {
            super.updateItem(done, empty);
            setGraphic(empty ? null : box);
            box.setSelected(!empty && done);
        }
    }

    // ---------------------------------------------------------------------
    // Adding, editing and deleting
    // ---------------------------------------------------------------------

    /** A task of the app's own data and where it is. */
    private record Entry(Place place, TaskItem task) {
    }

    /** Saves the report by list where the user chooses. */
    private void exportReport() {
        javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
        chooser.setTitle("Export the report");
        chooser.setInitialFileName("monday-report-" + java.time.LocalDate.now() + ".csv");
        chooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("CSV table", "*.csv"));
        java.io.File file = chooser.showSaveDialog(getScene().getWindow());
        if (file != null) {
            exportReport(file.toPath());
        }
    }

    /** Also used by tests. Returns false (and says so) if the file could not be written. */
    boolean exportReport(java.nio.file.Path file) {
        try {
            kg.ecla.monday.storage.ReportCsv.save(report.getItems(), file);
            windows.notify("Report saved", file.getFileName() + " can be opened in Excel.");
            return true;
        } catch (java.io.IOException e) {
            windows.notify("The report could not be saved", "Try another folder.");
            return false;
        }
    }

    private HBox buttons() {
        Button add = softButton("Add task", this::add);
        add.setId("addTask");
        add.getStyleClass().setAll("button", "primary-button");
        Button edit = softButton("Edit", this::edit);
        edit.setId("editTask");
        Button delete = softButton("Delete", this::delete);
        delete.setId("deleteTask");
        var nothingSelected = table.getSelectionModel().selectedItemProperty().isNull();
        edit.disableProperty().bind(nothingSelected);
        delete.disableProperty().bind(nothingSelected);
        return new HBox(8, add, edit, delete);
    }

    private void add() {
        List<Place> places = places();
        if (places.isEmpty()) {
            windows.notify("No task list yet", "Create one with the Task list button first.");
            return;
        }
        // The list that is being looked at is most likely the one that is meant.
        Place likely = places.stream().filter(place -> place.list().getName().equals(listFilter.getValue()))
                .findFirst().orElse(places.get(0));
        TaskItem task = new TaskItem("");
        Place chosen = TaskDialog.show(getScene().getWindow(), "New task", task, places, likely);
        if (chosen != null) {
            chosen.list().getTasks().add(task);
            changed(chosen);
        }
    }

    private void edit() {
        Entry entry = find(table.getSelectionModel().getSelectedItem());
        if (entry == null) {
            return;
        }
        Place chosen = TaskDialog.show(getScene().getWindow(), "Edit task", entry.task(), places(), entry.place());
        if (chosen == null) {
            return;
        }
        if (chosen.list() != entry.place().list()) {
            entry.place().list().getTasks().remove(entry.task());
            chosen.list().getTasks().add(entry.task());
            windows.refreshTasks(entry.place().sticker());
        }
        changed(chosen);
    }

    private void delete() {
        Entry entry = find(table.getSelectionModel().getSelectedItem());
        if (entry == null || !Dialogs.confirm(getScene().getWindow(), "Delete this task?",
                "\"" + entry.task().getText() + "\" will be deleted. You can still undo this for a few seconds.",
                "Delete")) {
            return;
        }
        TaskList list = entry.place().list();
        List<TaskItem> before = List.copyOf(list.getTasks());
        List<TaskItem> deleted = List.of(entry.task());
        data.deleteTasks(list, deleted);
        windows.refreshTasks(entry.place().sticker());
        board.offerUndo("Deleted \"" + entry.task().getText() + "\"", () -> {
            data.restoreTasks(list, deleted, before);
            windows.refreshTasks(entry.place().sticker());
        });
    }

    private void changed(Place place) {
        data.changed();
        windows.refreshTasks(place.sticker());
    }

    private List<Place> places() {
        List<Place> places = new ArrayList<>();
        for (Sticker sticker : data.getStickers()) {
            sticker.getTaskLists().forEach(list -> places.add(new Place(sticker, list)));
        }
        return places;
    }

    /** The task behind a table row, or null if it is gone by now. */
    private Entry find(TaskRecord record) {
        for (Place place : places()) {
            for (TaskItem task : place.list().getTasks()) {
                if (record != null && task.getId().equals(record.id())) {
                    return new Entry(place, task);
                }
            }
        }
        return null;
    }

    // ---------------------------------------------------------------------
    // Small helpers
    // ---------------------------------------------------------------------

    private static Button softButton(String text, Runnable action) {
        Button button = new Button(text);
        button.getStyleClass().add("soft-button");
        button.setMinWidth(Region.USE_PREF_SIZE);
        button.setOnAction(event -> action.run());
        return button;
    }

    private static Label placeholder(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("empty-message");
        return label;
    }

    private static Region spacer() {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        return spacer;
    }
}
