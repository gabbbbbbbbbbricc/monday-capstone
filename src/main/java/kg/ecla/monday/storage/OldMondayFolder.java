package kg.ecla.monday.storage;

import javafx.scene.image.Image;
import kg.ecla.monday.model.AppData;
import kg.ecla.monday.model.CompletionRecord;
import kg.ecla.monday.model.DisplayMode;
import kg.ecla.monday.model.Repeat;
import kg.ecla.monday.model.Sticker;
import kg.ecla.monday.model.StickerType;
import kg.ecla.monday.model.TaskItem;
import kg.ecla.monday.model.TaskList;
import kg.ecla.monday.model.TextSize;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;

/**
 * Reads the data of the earlier, everyday version of Monday, which kept everything in a plain
 * text file (monday.properties) plus picture files. Only reads: the old folder is never changed.
 */
public final class OldMondayFolder {

    /** Where the everyday Monday keeps its data. */
    public static final Path DEFAULT = Path.of(System.getProperty("user.home"), ".monday");

    /** What was found. Pictures are files in the folder, named as the notes name them. */
    /** studyIds: the stickers that were in the "Study" group there. */
    public record Contents(List<Sticker> stickers, Set<String> studyIds, List<CompletionRecord> history,
                           Set<String> dismissedIds, String calendarUrl, Path folder) {

        public Path pictureFile(String name) {
            return folder.resolve(name);
        }
    }

    private OldMondayFolder() {
    }

    public static boolean exists(Path folder) {
        return Files.isRegularFile(folder.resolve("monday.properties"));
    }

    public static Contents read(Path folder) throws IOException {
        Properties file = new Properties();
        try (Reader reader = Files.newBufferedReader(folder.resolve("monday.properties"), StandardCharsets.UTF_8)) {
            file.load(reader);
        }
        List<Sticker> stickers = new ArrayList<>();
        Set<String> studyIds = new java.util.HashSet<>();
        for (int i = 0; i < number(file, "sticker.count"); i++) {
            try {
                Sticker sticker = readSticker(file, "sticker." + i + ".", folder);
                stickers.add(sticker);
                if (Boolean.parseBoolean(file.getProperty("sticker." + i + ".study"))) {
                    studyIds.add(sticker.getId());
                }
            } catch (RuntimeException e) {
                System.err.println("Skipping damaged sticker #" + i + ": " + e.getMessage());
            }
        }
        return new Contents(stickers, studyIds, readHistory(file), readDismissed(file),
                file.getProperty("settings.calendarUrl", ""), folder);
    }

    private static List<CompletionRecord> readHistory(Properties file) {
        List<CompletionRecord> history = new ArrayList<>();
        for (int i = 0; i < number(file, "history.count"); i++) {
            try {
                history.add(new CompletionRecord(LocalDateTime.parse(file.getProperty("history." + i + ".time")),
                        file.getProperty("history." + i + ".list", "")));
            } catch (RuntimeException e) {
                System.err.println("Skipping damaged history entry #" + i);
            }
        }
        return history;
    }

    private static Set<String> readDismissed(Properties file) {
        Set<String> dismissed = new LinkedHashSet<>();
        for (int i = 0; i < number(file, "dismissed.count"); i++) {
            dismissed.add(file.getProperty("dismissed." + i, ""));
        }
        return dismissed;
    }

    private static Sticker readSticker(Properties file, String key, Path folder) {
        Sticker sticker = new Sticker(file.getProperty(key + "id", AppData.newId()),
                StickerType.valueOf(file.getProperty(key + "type")));
        sticker.setTheme(file.getProperty(key + "theme"));
        sticker.setOpacity(decimal(file, key + "opacity", Sticker.DEFAULT_OPACITY));
        sticker.setDisplayMode(DisplayMode.fromName(file.getProperty(key + "displayMode"), DisplayMode.NORMAL));
        sticker.setWindowPosition(decimal(file, key + "windowX", Double.NaN), decimal(file, key + "windowY", Double.NaN));
        sticker.setWidgetSize(decimal(file, key + "widgetWidth", Sticker.DEFAULT_WIDGET_WIDTH),
                decimal(file, key + "widgetHeight", Sticker.DEFAULT_WIDGET_HEIGHT));
        sticker.setWindowSize(decimal(file, key + "windowWidth", Sticker.DEFAULT_WINDOW_WIDTH),
                decimal(file, key + "windowHeight", Sticker.DEFAULT_WINDOW_HEIGHT));
        sticker.setTextSize(TextSize.fromName(file.getProperty(key + "textSize")));
        sticker.setFontFamily(file.getProperty(key + "font", Sticker.DEFAULT_FONT));
        sticker.setCustomTitle(file.getProperty(key + "title", ""));
        sticker.setNoteText(file.getProperty(key + "note", ""));
        sticker.setNoteRich(file.getProperty(key + "rich", ""));
        for (String picture : file.getProperty(key + "pictures", "").split("\\|")) {
            if (!picture.isBlank() && Files.exists(folder.resolve(picture))) {
                sticker.getPictures().add(picture);
            }
        }
        for (String picture : file.getProperty(key + "pinnedPictures", "").split("\\|")) {
            if (sticker.getPictures().contains(picture)) {
                sticker.getPinnedPictures().add(picture);
            }
        }
        for (int j = 0; j < number(file, key + "lists"); j++) {
            readList(file, key + "list." + j + ".", sticker);
        }
        if (sticker.getType() == StickerType.TASK && sticker.getTaskLists().isEmpty()) {
            sticker.addList(AppData.DEFAULT_LIST);
        }
        sticker.setSelectedListName(file.getProperty(key + "selectedList"));
        Path drawing = folder.resolve("drawing-" + sticker.getId() + ".png");
        if (sticker.getType() == StickerType.DRAWING && Files.exists(drawing)) {
            Image picture = new Image(drawing.toUri().toString());
            if (!picture.isError()) {
                sticker.setDrawing(picture); // marked unsaved, so it goes into the database
            }
        }
        return sticker;
    }

    private static void readList(Properties file, String key, Sticker sticker) {
        TaskList list = sticker.addList(file.getProperty(key + "name", AppData.DEFAULT_LIST));
        for (int k = 0; k < number(file, key + "tasks"); k++) {
            String taskKey = key + "task." + k + ".";
            TaskItem task = new TaskItem(file.getProperty(taskKey + "text", ""));
            task.setDueAt(time(file.getProperty(taskKey + "dueAt", "")));
            task.setRemindersShown(number(file, taskKey + "reminderStep"));
            task.setImportant(Boolean.parseBoolean(file.getProperty(taskKey + "important")));
            task.setUrgent(Boolean.parseBoolean(file.getProperty(taskKey + "urgent")));
            task.setRepeat(Repeat.fromName(file.getProperty(taskKey + "repeat")));
            task.setSourceId(file.getProperty(taskKey + "sourceId", ""));
            boolean done = Boolean.parseBoolean(file.getProperty(taskKey + "done"));
            LocalDateTime completedAt = time(file.getProperty(taskKey + "completedAt", ""));
            list.getTasks().add(done ? TaskItem.finished(task, completedAt) : task);
        }
    }

    private static LocalDateTime time(String text) {
        return text.isEmpty() ? null : LocalDateTime.parse(text);
    }

    private static int number(Properties file, String key) {
        try {
            return Integer.parseInt(file.getProperty(key, "0"));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static double decimal(Properties file, String key, double fallback) {
        try {
            return Double.parseDouble(file.getProperty(key));
        } catch (NullPointerException | NumberFormatException e) {
            return fallback;
        }
    }
}
