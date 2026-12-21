package kg.ecla.monday.ui;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import kg.ecla.monday.model.AppData;
import kg.ecla.monday.model.CalendarLink;
import kg.ecla.monday.model.Space;

/**
 * Settings, Calendars: every calendar Monday reads (college, courses, work, ...) with its name,
 * its space and how the last check went, and a form to add another one.
 */
class CalendarSettings extends VBox {

    private final AppData data;
    private final CollegeCalendar calendars;
    private final VBox rows = new VBox(8);

    CalendarSettings(AppData data, CollegeCalendar calendars) {
        super(12);
        this.data = data;
        this.calendars = calendars;
        Label explanation = text("Monday reads deadlines from calendar links and checks them every hour by itself. "
                + "In Moodle open Calendar, then Import or export calendars, Export calendar. Choose all events and "
                + "the longest period, press Get calendar URL and copy the link. Every course becomes a task list in "
                + "the space you choose. Course sites and work calendars that give an .ics link work the same way.");
        getChildren().addAll(explanation, rows, form(),
                text("Don't show the links to anyone: they open your calendars without a password."));
        showRows();
        data.addListener(this::showRows);
    }

    private void showRows() {
        rows.getChildren().clear();
        if (data.getCalendars().isEmpty()) {
            rows.getChildren().add(text("No calendars yet."));
        }
        for (CalendarLink calendar : data.getCalendars()) {
            Label name = new Label(calendar.getName());
            name.getStyleClass().add("card-title");
            Space space = data.space(calendar.getSpaceId());
            Label where = new Label(space == null ? "" : "in " + space.getName());
            where.getStyleClass().add("card-muted");
            Label status = new Label();
            status.setWrapText(true);
            status.getStyleClass().add("card-text");
            status.textProperty().bind(calendars.statusProperty(calendar));
            Button check = soft("Check now");
            check.setOnAction(event -> calendars.sync(calendar));
            Button remove = soft("Remove");
            remove.setOnAction(event -> {
                if (Dialogs.confirm(getScene().getWindow(), "Remove \"" + calendar.getName() + "\"?",
                        "Monday stops reading it. The task lists it brought in stay.", "Remove")) {
                    calendars.remove(calendar);
                }
            });
            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            HBox top = new HBox(8, name, where, spacer, check, remove);
            top.setAlignment(Pos.CENTER_LEFT);
            VBox row = new VBox(4, top, status);
            row.getStyleClass().add("calendar-row");
            rows.getChildren().add(row);
        }
    }

    private VBox form() {
        TextField name = new TextField();
        name.setId("calendarName");
        name.setPromptText("Name, e.g. College, Courses, Work");
        ComboBox<Space> space = new ComboBox<>();
        space.setId("calendarSpace");
        space.setPromptText("Space");
        space.setOnShowing(event -> space.getItems().setAll(data.getSpaces()));
        space.getItems().setAll(data.getSpaces());
        PasswordField link = new PasswordField(); // the link is as secret as a password
        link.setId("calendarLink");
        link.setPromptText("Paste the link here (Ctrl+V)");
        HBox.setHgrow(link, Priority.ALWAYS);
        Label problem = new Label();
        problem.setId("calendarProblem");
        problem.setWrapText(true);
        problem.getStyleClass().add("form-problem");
        Button add = new Button("Add calendar");
        add.setId("calendarAdd");
        add.getStyleClass().add("primary-button");
        add.setOnAction(event -> {
            if (space.getValue() == null) {
                problem.setText("Choose the space its courses go to.");
                return;
            }
            String trouble = calendars.add(name.getText(), link.getText(), space.getValue());
            problem.setText(trouble == null ? "" : trouble);
            if (trouble == null) {
                name.clear();
                link.clear();
            }
        });
        HBox first = new HBox(8, name, space);
        HBox.setHgrow(name, Priority.ALWAYS);
        HBox second = new HBox(8, link, add);
        second.setAlignment(Pos.CENTER_LEFT);
        Label heading = new Label("Add a calendar");
        heading.getStyleClass().add("card-title");
        return new VBox(8, heading, first, second, problem);
    }

    private static Button soft(String text) {
        Button button = new Button(text);
        button.getStyleClass().add("soft-button");
        return button;
    }

    private static Label text(String text) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.getStyleClass().add("card-muted");
        return label;
    }
}
