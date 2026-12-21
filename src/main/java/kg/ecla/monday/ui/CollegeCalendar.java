package kg.ecla.monday.ui;

import kg.ecla.monday.model.AppData;
import kg.ecla.monday.model.CalendarLink;
import kg.ecla.monday.model.Space;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Keeps the tasks in step with every calendar (college, courses, work, ...): at the start and
 * then every hour. There is no need to paste a calendar again: Monday reads the link itself.
 */
class CollegeCalendar {

    private final AppData data;
    private final WindowManager windows;
    private Timeline hourly;
    /** What happened last, per calendar id, for the settings page. */
    private final Map<String, ReadOnlyStringWrapper> status = new HashMap<>();
    /** Tasks already asked about in this session, so "Keep" is not asked again every hour. */
    private final Set<String> asked = new HashSet<>();

    CollegeCalendar(AppData data, WindowManager windows) {
        this.data = data;
        this.windows = windows;
    }

    ReadOnlyStringProperty statusProperty(CalendarLink calendar) {
        return status.computeIfAbsent(calendar.getId(), id -> new ReadOnlyStringWrapper("Not checked yet"))
                .getReadOnlyProperty();
    }

    private void setStatus(CalendarLink calendar, String text) {
        status.computeIfAbsent(calendar.getId(), id -> new ReadOnlyStringWrapper()).set(text);
    }

    void stop() {
        hourly.stop();
    }

    void start() {
        hourly = new Timeline(
                new KeyFrame(Duration.ZERO, event -> syncAll()),
                new KeyFrame(Duration.hours(1)));
        hourly.setCycleCount(Timeline.INDEFINITE);
        hourly.play();
    }

    /** Adds a calendar and reads it at once. Returns a problem to show, or null. */
    String add(String name, String link, Space space) {
        try {
            String address = CalendarSync.checkAddress(link).toString();
            CalendarLink calendar = data.addCalendar(name, address, space);
            sync(calendar);
            return null;
        } catch (IllegalArgumentException e) {
            return e.getMessage();
        }
    }

    /** The tasks that were already brought in stay. */
    void remove(CalendarLink calendar) {
        data.removeCalendar(calendar);
        status.remove(calendar.getId());
    }

    void syncAll() {
        List.copyOf(data.getCalendars()).forEach(this::sync);
    }

    void sync(CalendarLink calendar) {
        String link = calendar.getUrl();
        setStatus(calendar, "Looking for deadlines...");
        Task<List<CalendarSync.Event>> download = new Task<>() {
            @Override
            protected List<CalendarSync.Event> call() throws Exception {
                return CalendarSync.download(URI.create(link));
            }
        };
        download.setOnSucceeded(event -> {
            if (!data.getCalendars().contains(calendar) || !link.equals(calendar.getUrl())) {
                return; // removed or changed in the meantime
            }
            CalendarSync.Result result = CalendarSync.apply(download.getValue(), data, calendar);
            windows.refreshAllTasks();
            setStatus(calendar, "Last checked at " + Deadlines.time(LocalTime.now())
                    + ": " + result.added() + " new, " + result.updated() + " changed.");
            List<CalendarSync.Gone> gone = result.gone().stream().filter(g -> asked.add(g.task().getId())).toList();
            if (!gone.isEmpty()) {
                windows.askAboutGone(calendar, gone);
            }
        });
        download.setOnFailed(event -> {
            if (data.getCalendars().contains(calendar)) {
                Throwable problem = download.getException();
                // Network errors often have no message of their own, or a very technical one.
                boolean ours = problem.getClass() == IOException.class && problem.getMessage() != null;
                setStatus(calendar, ours ? problem.getMessage() : "Could not reach the site. Monday will try again in an hour.");
            }
        });
        Thread thread = new Thread(download, "calendar-" + calendar.getName());
        thread.setDaemon(true);
        thread.start();
    }
}
