package kg.ecla.monday.ui;

import java.util.List;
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
                section("Calendars", new CalendarSettings(data, windows.college())),
                section("Password", password(windows)),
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

    /** A new password: everything is encrypted again with it, then the login comes. */
    private static Node password(WindowManager windows) {
        Label explanation = text("Your data is encrypted with a key made from your password. A new password "
                + "encrypts everything again; then you log in with it. Nobody can recover a forgotten password.");
        javafx.scene.control.PasswordField current = new javafx.scene.control.PasswordField();
        current.setId("currentPassword");
        current.setPromptText("Current password");
        javafx.scene.control.PasswordField fresh = new javafx.scene.control.PasswordField();
        fresh.setId("newPassword");
        fresh.setPromptText("New password (at least 8 characters)");
        javafx.scene.control.PasswordField repeat = new javafx.scene.control.PasswordField();
        repeat.setId("repeatPassword");
        repeat.setPromptText("New password again");
        Label result = new Label();
        result.setId("passwordResult");
        result.setWrapText(true);
        result.getStyleClass().add("form-problem");
        result.managedProperty().bind(result.textProperty().isNotEmpty());
        Button change = new Button("Change password");
        change.setId("changePassword");
        change.getStyleClass().add("soft-button");
        change.setOnAction(event -> {
            change.setDisable(true);
            result.setText("Checking...");
            windows.changePassword(current.getText().toCharArray(), fresh.getText().toCharArray(),
                    repeat.getText().toCharArray(), problem -> {
                        change.setDisable(false);
                        result.setText(problem);
                        current.clear();
                        if (problem.isEmpty()) {
                            fresh.clear();
                            repeat.clear();
                        }
                    });
        });
        for (javafx.scene.control.PasswordField field : List.of(current, fresh, repeat)) {
            field.setMaxWidth(360);
        }
        return new VBox(10, explanation, current, fresh, repeat, change, result);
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
}
