package kg.ecla.monday.sync;

import kg.ecla.monday.model.AppData;
import kg.ecla.monday.model.Sticker;
import kg.ecla.monday.model.StickerType;
import kg.ecla.monday.model.TaskItem;
import kg.ecla.monday.model.TaskList;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Brings deadlines in from a college system such as Moodle.
 *
 * Moodle can export its calendar as an "iCalendar" link: a web address that returns all deadlines
 * as text. Reading that link needs no password. Each course becomes a task list in the "Study"
 * group, and everything in the calendar a task: assignments and quizzes (marked important), lectures
 * and other events too. Nothing is ever sent back.
 */
public final class CalendarSync {

    /** One deadline from the calendar. */
    public record Event(String id, String title, String course, LocalDateTime dueAt, boolean deadline) {
    }

    public record Result(int added, int updated) {
    }

    private static final String NO_COURSE = "College";

    private CalendarSync() {
    }

    // ---------------------------------------------------------------------
    // Downloading (slow: never call this on the JavaFX thread)
    // ---------------------------------------------------------------------

    /** Turns what was pasted into an address we can use, or throws with a message for the user. */
    public static URI checkAddress(String text) {
        URI uri;
        try {
            uri = URI.create(text.strip().replaceFirst("^webcal://", "https://"));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("This doesn't look like a link.");
        }
        boolean local = "localhost".equals(uri.getHost()) || "127.0.0.1".equals(uri.getHost());
        if (uri.getHost() == null || !("https".equals(uri.getScheme()) || local && "http".equals(uri.getScheme()))) {
            throw new IllegalArgumentException("The link has to start with https://");
        }
        return uri;
    }

    /** Error messages never contain the link, because it is secret. */
    public static List<Event> download(URI address) throws IOException, InterruptedException {
        HttpResponse<String> response;
        try (HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15))
                .followRedirects(HttpClient.Redirect.NORMAL).build()) {
            response = client.send(HttpRequest.newBuilder(address).timeout(Duration.ofSeconds(30)).build(),
                    HttpResponse.BodyHandlers.ofString());
        }
        if (response.statusCode() != 200) {
            throw new IOException("The site answered with error " + response.statusCode() + ".");
        }
        if (!response.body().stripLeading().startsWith("BEGIN:VCALENDAR")) {
            throw new IOException("The link works, but it isn't a calendar. Copy the calendar export link again.");
        }
        return parse(response.body());
    }

    // ---------------------------------------------------------------------
    // Reading the iCalendar text
    // ---------------------------------------------------------------------

    /** Reads all events. Long lines are "folded": a line starting with a space continues the previous one. */
    public static List<Event> parse(String calendar) {
        List<Event> events = new ArrayList<>();
        Map<String, String> fields = null;
        for (String line : calendar.replaceAll("\\r?\\n[ \\t]", "").split("\\R")) {
            if (line.equals("BEGIN:VEVENT")) {
                fields = new LinkedHashMap<>();
            } else if (line.equals("END:VEVENT") && fields != null) {
                addEvent(events, fields);
                fields = null;
            } else if (fields != null && line.indexOf(':') > 0) {
                // "DTSTART;TZID=Asia/Almaty:20261218T180000" -> name, parameters and value
                int colon = line.indexOf(':');
                String[] name = line.substring(0, colon).split(";", 2);
                fields.putIfAbsent(name[0], line.substring(colon + 1));
                fields.putIfAbsent(name[0] + ";", name.length > 1 ? name[1] : "");
            }
        }
        return events;
    }

    private static void addEvent(List<Event> events, Map<String, String> fields) {
        String title = unescape(fields.getOrDefault("SUMMARY", "")).strip();
        String start = fields.get("DTSTART");
        if (title.isEmpty() || start == null) {
            return;
        }
        LocalDateTime dueAt;
        try {
            dueAt = readTime(start, fields.get("DTSTART;"));
        } catch (RuntimeException e) {
            return; // one damaged event must not stop the others
        }
        // "Lab 3 is due" and "Quiz 2 closes" are deadlines; lectures, "Quiz 3 opens" and the rest are events.
        boolean deadline = title.matches(".* (is due|closes)$");
        title = title.replaceFirst(" (is due|closes)$", "");
        String course = unescape(fields.getOrDefault("CATEGORIES", "")).strip();
        events.add(new Event(fields.getOrDefault("UID", title + start), title,
                course.isEmpty() ? NO_COURSE : course, dueAt, deadline));
    }

    private static LocalDateTime readTime(String value, String parameters) {
        if (value.length() == 8) {
            return LocalDate.parse(value, DateTimeFormatter.BASIC_ISO_DATE).atTime(23, 59);
        }
        LocalDateTime time = LocalDateTime.parse(value.replace("Z", ""),
                DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss"));
        ZoneId zone = ZoneId.systemDefault();
        if (value.endsWith("Z")) {
            zone = ZoneOffset.UTC;
        } else if (parameters.startsWith("TZID=")) {
            zone = ZoneId.of(parameters.substring(5).split(";")[0].replace("\"", ""));
        }
        return time.atZone(zone).withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
    }

    private static String unescape(String text) {
        return text.replace("\\n", " ").replace("\\,", ",").replace("\\;", ";").replace("\\\\", "\\");
    }

    // ---------------------------------------------------------------------
    // Putting the events into the task lists (on the JavaFX thread)
    // ---------------------------------------------------------------------

    /** Adds new deadlines and moves changed ones. Tasks you finished or deleted are left alone. */
    public static Result apply(List<Event> events, AppData data) {
        Map<String, TaskItem> known = new LinkedHashMap<>();
        for (Sticker sticker : data.getStickers()) {
            for (TaskList list : sticker.getTaskLists()) {
                for (TaskItem task : list.getTasks()) {
                    known.put(task.getSourceId(), task);
                }
            }
        }
        int added = 0;
        int updated = 0;
        for (Event event : events) {
            TaskItem task = known.get(event.id());
            if (task != null) {
                if (!task.isDone() && !event.dueAt().equals(task.getDueAt())) {
                    task.setDueAt(event.dueAt());
                    updated++;
                }
            } else if (!data.getDismissedIds().contains(event.id()) && event.dueAt().isAfter(LocalDateTime.now())) {
                task = new TaskItem(event.title());
                task.setDueAt(event.dueAt());
                task.setImportant(event.deadline());
                task.setSourceId(event.id());
                listFor(event.course(), data).getTasks().add(task);
                known.put(event.id(), task);
                added++;
            }
        }
        if (added + updated > 0) {
            data.changed();
        }
        return new Result(added, updated);
    }

    private static TaskList listFor(String course, AppData data) {
        for (Sticker sticker : data.getStickers()) {
            TaskList list = sticker.findList(course);
            if (list != null) {
                return list;
            }
        }
        Sticker sticker = data.createSticker(StickerType.TASK);
        data.renameTaskSticker(sticker, course);
        sticker.setArea(kg.ecla.monday.model.ListArea.MOODLE); // courses go to the "Moodle" group
        return sticker.getSelectedList();
    }
}
