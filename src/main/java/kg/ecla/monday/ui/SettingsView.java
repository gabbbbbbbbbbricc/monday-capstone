package kg.ecla.monday.ui;

import kg.ecla.monday.model.AppData;
import kg.ecla.monday.storage.Shortcuts;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.io.IOException;

/** The Settings page: light or dark, reminders, starting with Windows, the college calendar and backups. */
class SettingsView extends VBox {

    SettingsView(AppData data, WindowManager windows) {
        super(30);
        getStyleClass().addAll("page", "settings");
        getChildren().addAll(
                section("Appearance", appearance(data, windows)),
                section("Clock", clock(data, windows)),
                section("Reminders and starting", reminders(data, windows)),
                section("College calendar", college(data, windows.college())),
                section("Backup", backup(windows)));
        setMaxWidth(640);
    }

    private static VBox section(String title, Node... body) {
        Label heading = new Label(title);
        heading.getStyleClass().add("section-title");
        VBox section = new VBox(10, heading);
        section.getChildren().addAll(body);
        return section;
    }

    private static Label text(String text) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.getStyleClass().add("card-muted");
        return label;
    }

    private static Node appearance(AppData data, WindowManager windows) {
        ToggleGroup group = new ToggleGroup();
        ToggleButton dark = new ToggleButton("Night sea");
        ToggleButton light = new ToggleButton("Morning sea");
        for (ToggleButton button : new ToggleButton[] {dark, light}) {
            button.getStyleClass().add("soft-button");
            button.setToggleGroup(group);
            button.setSelected(data.isLightMode() == (button == light));
            button.setOnAction(event -> {
                button.setSelected(true);
                windows.setLightMode(button == light);
            });
        }
        light.setId("lightButton");
        return new HBox(8, dark, light);
    }

    private static Node clock(AppData data, WindowManager windows) {
        ToggleGroup group = new ToggleGroup();
        ToggleButton full = new ToggleButton("18:00");
        ToggleButton twelve = new ToggleButton("6:00 PM");
        for (ToggleButton button : new ToggleButton[] {full, twelve}) {
            button.getStyleClass().add("soft-button");
            button.setToggleGroup(group);
            button.setSelected(data.isTwelveHours() == (button == twelve));
            button.setOnAction(event -> {
                button.setSelected(true);
                windows.setTwelveHours(button == twelve);
            });
        }
        twelve.setId("twelveHoursButton");
        return new HBox(8, full, twelve);
    }

    private static Node reminders(AppData data, WindowManager windows) {
        Label explanation = text("Monday looks at your deadlines every 30 seconds. At the times you choose here, "
                + "a small window appears in the corner of the screen, above all other programs, with a soft sound. "
                + "\"Later\" in it reminds you again in 15 minutes or an hour. Closing Monday's window is fine: "
                + "it keeps running next to the clock. After Quit there are no reminders.");
        HBox times = new HBox(8);
        String[][] choices = {{"3d", "3 days before"}, {"1d", "1 day before"}, {"1h", "1 hour before"}};
        for (String[] choice : choices) {
            ToggleButton button = new ToggleButton(choice[1]);
            button.getStyleClass().add("soft-button");
            button.setId("remind" + choice[0]);
            button.setSelected(data.remindsAt(choice[0]));
            button.setOnAction(event -> data.setRemindsAt(choice[0], button.isSelected()));
            times.getChildren().add(button);
        }
        CheckBox sound = new CheckBox("Soft water-drop sound");
        sound.setId("reminderSound");
        sound.setSelected(data.isReminderSound());
        sound.setOnAction(event -> data.setReminderSound(sound.isSelected()));
        Button test = new Button("Show a test reminder");
        test.getStyleClass().add("soft-button");
        test.setId("testReminderButton");
        test.setOnAction(event -> windows.notify("This is a reminder",
                "It looks like this when a deadline is close. Try it for real: add a task due in 5 minutes."));
        CheckBox startup = new CheckBox("Start quietly with Windows");
        startup.setSelected(Shortcuts.startsWithWindows());
        startup.setDisable(!Shortcuts.areAvailable());
        Label problem = text(Shortcuts.areAvailable() ? ""
                : "To use this, start Monday once with: mvn javafx:run");
        startup.setOnAction(event -> {
            try {
                Shortcuts.setStartWithWindows(startup.isSelected());
                problem.setText("");
            } catch (IOException e) {
                startup.setSelected(Shortcuts.startsWithWindows());
                problem.setText("That didn't work: " + e.getMessage());
            }
        });
        Button desktop = new Button("Put Monday on the desktop");
        desktop.getStyleClass().add("soft-button");
        desktop.setDisable(!Shortcuts.areAvailable());
        desktop.setOnAction(event -> {
            try {
                Shortcuts.putOnDesktop();
                problem.setText("Done. Look for the whale's tail on your desktop.");
            } catch (IOException e) {
                problem.setText("That didn't work: " + e.getMessage());
            }
        });
        return new VBox(10, explanation, times, sound, test, startup, desktop, problem);
    }

    private static Node backup(WindowManager windows) {
        Label explanation = text("A backup is one file with everything in Monday. Titles, notes and pictures stay "
                + "encrypted in it, so it can only be opened with the password you have now. Keep it on a USB "
                + "stick or in the cloud. Restoring replaces everything with the backup and takes you to the login.");
        Label result = new Label();
        result.setId("backupResult");
        result.setWrapText(true);
        result.getStyleClass().add("card-text");
        Button save = new Button("Make a backup");
        save.setId("backupButton");
        save.getStyleClass().add("soft-button");
        save.setOnAction(event -> result.setText(windows.chooseAndBackUp()));
        Button restore = new Button("Restore from a backup");
        restore.setId("restoreButton");
        restore.getStyleClass().add("soft-button");
        restore.setOnAction(event -> result.setText(windows.chooseAndRestore()));
        Button bringIn = new Button("Bring in the everyday Monday");
        bringIn.setId("importButton");
        bringIn.getStyleClass().add("soft-button");
        bringIn.setOnAction(event -> result.setText(windows.importOldMonday()));
        return new VBox(10, explanation, new HBox(8, save, restore), bringIn, result);
    }

    private static Node college(AppData data, CollegeCalendar college) {
        Label explanation = text("In Moodle open Calendar, then Export calendar (or Import or export calendars). "
                + "Choose all events and the longest period, press Get calendar URL and paste the link here. "
                + "Every course becomes a task list. Monday only reads the calendar and needs no password.");
        PasswordField link = new PasswordField(); // the link is as secret as a password
        link.setPromptText("https://...");
        link.setText(data.getCalendarUrl());
        HBox.setHgrow(link, Priority.ALWAYS);
        Button connect = new Button("Connect");
        connect.getStyleClass().add("primary-button");
        connect.setOnAction(event -> college.connect(link.getText()));
        link.setOnAction(event -> college.connect(link.getText()));
        HBox linkRow = new HBox(8, link, connect);
        linkRow.setAlignment(Pos.CENTER_LEFT);

        Label status = new Label();
        status.setWrapText(true);
        status.getStyleClass().add("card-text");
        status.textProperty().bind(college.statusProperty());
        Button sync = new Button("Check now");
        sync.getStyleClass().add("soft-button");
        sync.setOnAction(event -> college.sync());
        Button disconnect = new Button("Disconnect");
        disconnect.getStyleClass().add("soft-button");
        disconnect.setOnAction(event -> {
            college.disconnect();
            link.clear();
        });
        return new VBox(10, explanation, linkRow, status, new HBox(8, sync, disconnect),
                text("Don't show the link to anyone: it opens your calendar without a password."));
    }
}
