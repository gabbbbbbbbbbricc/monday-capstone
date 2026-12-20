package kg.ecla.monday.ui;

import kg.ecla.monday.model.AppData;
import kg.ecla.monday.sync.CalendarSync;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.concurrent.Task;
import javafx.util.Duration;

import java.io.IOException;
import java.net.URI;
import java.time.LocalTime;
import java.util.List;

/** Keeps the tasks in step with the college calendar: at the start and then every hour. */
class CollegeCalendar {

    private final AppData data;
    private final WindowManager windows;
    private final ReadOnlyStringWrapper status = new ReadOnlyStringWrapper("Not connected");

    CollegeCalendar(AppData data, WindowManager windows) {
        this.data = data;
        this.windows = windows;
    }

    /** What happened last, for the settings page. */
    ReadOnlyStringProperty statusProperty() {
        return status.getReadOnlyProperty();
    }

    private Timeline hourly;

    void stop() {
        hourly.stop();
    }

    void start() {
        hourly = new Timeline(
                new KeyFrame(Duration.ZERO, event -> sync()),
                new KeyFrame(Duration.hours(1)));
        hourly.setCycleCount(Timeline.INDEFINITE);
        hourly.play();
    }

    void connect(String link) {
        try {
            data.setCalendarUrl(CalendarSync.checkAddress(link).toString());
            sync();
        } catch (IllegalArgumentException e) {
            status.set(e.getMessage());
        }
    }

    /** The tasks that were already brought in stay. */
    void disconnect() {
        data.setCalendarUrl("");
        status.set("Not connected");
    }

    void sync() {
        String link = data.getCalendarUrl();
        if (link.isEmpty()) {
            return;
        }
        status.set("Looking for deadlines...");
        Task<List<CalendarSync.Event>> download = new Task<>() {
            @Override
            protected List<CalendarSync.Event> call() throws Exception {
                return CalendarSync.download(URI.create(link));
            }
        };
        download.setOnSucceeded(event -> {
            if (!link.equals(data.getCalendarUrl())) {
                return; // disconnected or changed in the meantime
            }
            CalendarSync.Result result = CalendarSync.apply(download.getValue(), data);
            windows.refreshAllTasks();
            status.set("Connected. Last checked at " + Deadlines.time(LocalTime.now())
                    + ": " + result.added() + " new, " + result.updated() + " changed.");
        });
        download.setOnFailed(event -> {
            if (link.equals(data.getCalendarUrl())) {
                Throwable problem = download.getException();
                // Network errors often have no message of their own, or a very technical one.
                boolean ours = problem.getClass() == IOException.class && problem.getMessage() != null;
                status.set(ours ? problem.getMessage() : "Could not reach the site. Monday will try again in an hour.");
            }
        });
        Thread thread = new Thread(download, "college-calendar");
        thread.setDaemon(true);
        thread.start();
    }
}
