package com.example.app.storage;

import com.example.app.model.AppData;
import com.example.app.model.CompletionRecord;
import com.example.app.model.DisplayMode;
import com.example.app.model.Repeat;
import com.example.app.model.Sticker;
import com.example.app.model.StickerType;
import com.example.app.model.TaskItem;
import com.example.app.model.TaskList;
import com.example.app.model.TextSize;
import javafx.scene.image.Image;
import javafx.scene.image.PixelReader;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;

/**
 * Saves and loads everything. All files live in one folder in your home directory:
 *
 *   C:\Users\you\.monday\
 *       monday.properties         stickers, task lists, tasks and history (plain key=value text)
 *       drawing-1a2b3c4d.png      one picture per Drawing sticker
 *
 * Example of monday.properties:
 *   sticker.0.type=TASK
 *   sticker.0.displayMode=DESKTOP_WIDGET
 *   sticker.0.windowX=980.0
 *   sticker.0.windowY=20.0
 *   sticker.0.widgetWidth=230.0
 *   sticker.0.widgetHeight=190.0
 *   sticker.0.list.0.name=School
 *   sticker.0.list.0.task.0.text=Review JavaFX notes
 *   sticker.0.list.0.task.0.done=true
 *   sticker.0.list.0.task.0.completedAt=2026-12-03T10:05:00
 *   history.0.time=2026-12-03T10:05:00
 *   history.0.list=School
 */
public final class StickerStorage {

    private static final Path DATA_FOLDER = Path.of(
            System.getProperty("monday.data", System.getProperty("user.home") + "/.monday"));
    private static final Path STATE_FILE = DATA_FOLDER.resolve("monday.properties");

    /** Data of Sticky Notes, the app Monday grew out of. Only read (once), never changed. */
    private static final Path STICKY_NOTES_FOLDER = Path.of(System.getProperty("user.home"), ".sticky-notes");

    /** Save files of earlier versions of this app, read once if STATE_FILE doesn't exist yet. */
    private static final List<Path> OLD_STATE_FILES = List.of(
            STICKY_NOTES_FOLDER.resolve("stickers.properties"),
            Path.of(System.getProperty("user.home"), "sticky-stickers.properties"));

    private StickerStorage() {
    }

    public static Path dataFolder() {
        return DATA_FOLDER;
    }

    /** A picture added to a note. */
    public static Path pictureFile(String name) {
        return DATA_FOLDER.resolve(name);
    }

    /** Copies a picture file into the data folder and returns its new name. */
    public static String addPicture(Path source) throws IOException {
        String name = source.getFileName().toString();
        String extension = name.contains(".") ? name.substring(name.lastIndexOf('.')).toLowerCase() : ".png";
        String newName = "picture-" + AppData.newId() + extension;
        Files.createDirectories(DATA_FOLDER);
        Files.copy(source, pictureFile(newName));
        return newName;
    }

    /** Saves a picture from the clipboard as PNG and returns its name. */
    public static String addPicture(Image image) throws IOException {
        String name = "picture-" + AppData.newId() + ".png";
        Files.createDirectories(DATA_FOLDER);
        writePng(image, pictureFile(name));
        return name;
    }

    /**
     * Removes pictures no note uses any more. Only done right after loading: until the next start a
     * deleted note can still come back with "Undo", pictures included.
     */
    private static void deleteUnusedPictures(AppData data) {
        Set<String> inUse = new HashSet<>();
        data.getStickers().forEach(sticker -> inUse.addAll(sticker.getPictures()));
        try (DirectoryStream<Path> pictures = Files.newDirectoryStream(DATA_FOLDER, "picture-*")) {
            for (Path picture : pictures) {
                if (!inUse.contains(picture.getFileName().toString())) {
                    Files.deleteIfExists(picture);
                }
            }
        } catch (IOException e) {
            System.err.println("Could not tidy up pictures: " + e.getMessage());
        }
    }

    public static Path drawingFile(String stickerId) {
        return DATA_FOLDER.resolve("drawing-" + stickerId + ".png");
    }

    // =====================================================================
    // Loading
    // =====================================================================

    /** Loads the saved data, an older version's data, or (first launch) the sample data. */
    public static AppData load() {
        if (Files.exists(STATE_FILE)) {
            Properties file = readProperties(STATE_FILE);
            if (file != null) {
                AppData data = readData(file);
                deleteUnusedPictures(data);
                return data;
            }
            keepUnreadableFile();
        }
        Path stickyNotes = STICKY_NOTES_FOLDER.resolve("sticky-notes.properties");
        Properties imported = Files.exists(stickyNotes) ? readProperties(stickyNotes) : null;
        if (imported != null) {
            AppData data = readData(imported);
            data.markUnsaved();
            return data;
        }
        for (Path oldFile : OLD_STATE_FILES) {
            if (Files.exists(oldFile)) {
                Properties file = readProperties(oldFile);
                if (file != null) {
                    return readOldVersionData(file);
                }
            }
        }
        return AppData.createSampleData();
    }

    /** Copies a save file we can't read aside, so the next save doesn't destroy it. */
    private static void keepUnreadableFile() {
        try {
            Files.copy(STATE_FILE, DATA_FOLDER.resolve("monday-unreadable.properties"),
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            System.err.println("Could not keep a copy of " + STATE_FILE + ": " + e.getMessage());
        }
    }

    private static Properties readProperties(Path path) {
        Properties file = new Properties();
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            file.load(reader);
            return file;
        } catch (IOException e) {
            System.err.println("Could not read " + path + ": " + e.getMessage());
            return null;
        }
    }

    private static AppData readData(Properties file) {
        AppData data = new AppData();

        data.setLightMode(Boolean.parseBoolean(file.getProperty("settings.lightMode")));
        data.setCalendarUrl(file.getProperty("settings.calendarUrl", ""));
        data.setTwelveHours(Boolean.parseBoolean(file.getProperty("settings.twelveHours")));
        data.setNoteToolbarShown(!"false".equals(file.getProperty("settings.noteToolbar")));
        data.setReminderTimes(file.getProperty("settings.reminderTimes", AppData.ALL_REMINDER_TIMES));
        data.setReminderSound(!"false".equals(file.getProperty("settings.reminderSound")));
        data.setRecentColors(file.getProperty("settings.recentColors", ""));
        int dismissedCount = readInt(file, "dismissed.count");
        for (int i = 0; i < dismissedCount; i++) {
            data.getDismissedIds().add(file.getProperty("dismissed." + i, ""));
        }

        int historyCount = readInt(file, "history.count");
        for (int i = 0; i < historyCount; i++) {
            try {
                data.getHistory().add(new CompletionRecord(
                        LocalDateTime.parse(file.getProperty("history." + i + ".time")),
                        file.getProperty("history." + i + ".list", "")));
            } catch (RuntimeException e) {
                System.err.println("Skipping damaged history entry #" + i);
            }
        }

        int stickerCount = readInt(file, "sticker.count");
        for (int i = 0; i < stickerCount; i++) {
            try {
                data.getStickers().add(readSticker(file, "sticker." + i + "."));
            } catch (RuntimeException e) {
                // A missing or garbled value: skip just this sticker.
                System.err.println("Skipping damaged sticker #" + i + ": " + e.getMessage());
            }
        }
        data.splitTaskStickers();
        return data;
    }

    private static Sticker readSticker(Properties file, String key) {
        Sticker sticker = new Sticker(file.getProperty(key + "id", AppData.newId()),
                StickerType.valueOf(file.getProperty(key + "type")));
        sticker.setTheme(file.getProperty(key + "theme"));
        sticker.setOpacity(readDouble(file, key + "opacity", Sticker.DEFAULT_OPACITY));
        readWindowSettings(file, key, sticker);
        sticker.setTextSize(TextSize.fromName(file.getProperty(key + "textSize")));
        sticker.setFontFamily(file.getProperty(key + "font", Sticker.DEFAULT_FONT));
        sticker.setCustomTitle(file.getProperty(key + "title", ""));
        sticker.setStudy(Boolean.parseBoolean(file.getProperty(key + "study")));
        sticker.setNoteText(file.getProperty(key + "note", ""));
        sticker.setNoteRich(file.getProperty(key + "rich", ""));
        for (String picture : file.getProperty(key + "pictures", "").split("\\|")) {
            if (!picture.isBlank()) {
                sticker.getPictures().add(picture);
            }
        }
        for (String picture : file.getProperty(key + "pinnedPictures", "").split("\\|")) {
            if (!picture.isBlank() && sticker.getPictures().contains(picture)) {
                sticker.getPinnedPictures().add(picture);
            }
        }

        int listCount = readInt(file, key + "lists");
        for (int j = 0; j < listCount; j++) {
            String listKey = key + "list." + j + ".";
            TaskList list = sticker.addList(file.getProperty(listKey + "name", AppData.DEFAULT_LIST));
            int taskCount = readInt(file, listKey + "tasks");
            for (int k = 0; k < taskCount; k++) {
                String taskKey = listKey + "task." + k + ".";
                String completedAt = file.getProperty(taskKey + "completedAt", "");
                TaskItem task = new TaskItem(
                        file.getProperty(taskKey + "text", ""),
                        Boolean.parseBoolean(file.getProperty(taskKey + "done")),
                        completedAt.isEmpty() ? null : LocalDateTime.parse(completedAt));
                String dueAt = file.getProperty(taskKey + "dueAt", "");
                task.setDueAt(dueAt.isEmpty() ? null : LocalDateTime.parse(dueAt));
                if (file.containsKey(taskKey + "reminderStep")) {
                    task.setRemindersShown(readInt(file, taskKey + "reminderStep"));
                } else {
                    // Saved before the "3 days before" reminder existed: 1 meant a day, 2 an hour.
                    int old = readInt(file, taskKey + "remindersShown");
                    task.setRemindersShown(old == 0 ? 0 : old + 1);
                }
                task.setImportant(Boolean.parseBoolean(file.getProperty(taskKey + "important")));
                task.setUrgent(Boolean.parseBoolean(file.getProperty(taskKey + "urgent")));
                task.setRepeat(Repeat.fromName(file.getProperty(taskKey + "repeat")));
                task.setSourceId(file.getProperty(taskKey + "sourceId", ""));
                list.getTasks().add(task);
            }
        }
        sticker.setSelectedListName(file.getProperty(key + "selectedList"));
        finishLoading(sticker);
        return sticker;
    }

    private static void readWindowSettings(Properties file, String key, Sticker sticker) {
        boolean open = Boolean.parseBoolean(file.getProperty(key + "open", "false"));
        String modeName = file.getProperty(key + "displayMode");
        if (modeName == null) {
            // Saved before display modes existed: a sticker on the desktop becomes a widget.
            readOldPosition(file, key, sticker);
            sticker.setDisplayMode(open ? oldDisplayMode(file, key) : DisplayMode.NORMAL);
            return;
        }
        sticker.setDisplayMode(DisplayMode.fromName(modeName, DisplayMode.NORMAL));
        sticker.setOpen(open && sticker.getDisplayMode() == DisplayMode.NORMAL);
        sticker.setWindowPosition(readDouble(file, key + "windowX", Double.NaN),
                readDouble(file, key + "windowY", Double.NaN));
        sticker.setWidgetSize(readDouble(file, key + "widgetWidth", Sticker.DEFAULT_WIDGET_WIDTH),
                readDouble(file, key + "widgetHeight", Sticker.DEFAULT_WIDGET_HEIGHT));
        sticker.setWindowSize(readDouble(file, key + "windowWidth", Sticker.DEFAULT_WINDOW_WIDTH),
                readDouble(file, key + "windowHeight", Sticker.DEFAULT_WINDOW_HEIGHT));
    }

    /** Older versions had a "pinned" setting instead of a mode (pinned = always on top). */
    private static DisplayMode oldDisplayMode(Properties file, String key) {
        boolean pinned = Boolean.parseBoolean(file.getProperty(key + "pinned", "true"));
        return pinned ? DisplayMode.FOCUS_PINNED : DisplayMode.DESKTOP_WIDGET;
    }

    private static void readOldPosition(Properties file, String key, Sticker sticker) {
        sticker.setWindowPosition(readDouble(file, key + "x", Double.NaN), readDouble(file, key + "y", Double.NaN));
    }

    /**
     * Reads the previous version's file. It stored a task sticker's lists as text lines:
     * "> " selected list, "# " list name, "[x] " / "[ ] " task. All its stickers were on the desktop.
     */
    private static AppData readOldVersionData(Properties file) {
        AppData data = new AppData();
        int count = readInt(file, "sticker.count");
        for (int i = 0; i < count; i++) {
            String key = "sticker." + i + ".";
            try {
                Sticker sticker = new Sticker(file.getProperty(key + "id", AppData.newId()),
                        StickerType.valueOf(file.getProperty(key + "type")));
                sticker.setTheme(file.getProperty(key + "theme"));
                sticker.setOpacity(readDouble(file, key + "opacity", Sticker.DEFAULT_OPACITY));
                readOldPosition(file, key, sticker);
                sticker.setDisplayMode(oldDisplayMode(file, key));

                String content = file.getProperty(key + "content", "");
                if (sticker.getType() == StickerType.NOTE) {
                    sticker.setNoteText(content);
                } else if (sticker.getType() == StickerType.TASK) {
                    readOldTaskText(sticker, content);
                }
                finishLoading(sticker);
                data.getStickers().add(sticker);
            } catch (RuntimeException e) {
                System.err.println("Skipping damaged sticker #" + i + ": " + e.getMessage());
            }
        }
        data.splitTaskStickers();
        data.markUnsaved(); // write it in the new format at the next save
        return data;
    }

    private static void readOldTaskText(Sticker sticker, String text) {
        TaskList current = null;
        for (String line : text.split("\\R")) {
            if (line.startsWith("> ")) {
                sticker.setSelectedListName(line.substring(2).trim());
            } else if (line.startsWith("# ")) {
                current = sticker.addList(line.substring(2).trim());
            } else if (line.startsWith("[x] ") || line.startsWith("[ ] ")) {
                if (current == null) {
                    current = sticker.addList(AppData.DEFAULT_LIST);
                }
                current.getTasks().add(new TaskItem(line.substring(4), line.startsWith("[x] "), null));
            }
        }
    }

    /** Things every loaded sticker needs: at least one task list, and its drawing picture. */
    private static void finishLoading(Sticker sticker) {
        if (sticker.getType() == StickerType.TASK && sticker.getTaskLists().isEmpty()) {
            sticker.addList(AppData.DEFAULT_LIST);
        }
        Path png = drawingFile(sticker.getId());
        boolean fromStickyNotes = !Files.exists(png);
        if (fromStickyNotes) {
            png = STICKY_NOTES_FOLDER.resolve(png.getFileName());
        }
        if (sticker.getType() == StickerType.DRAWING && Files.exists(png)) {
            Image picture = new Image(png.toUri().toString()); // JavaFX can read PNG files directly
            if (!picture.isError()) {
                sticker.setDrawing(picture);
                if (!fromStickyNotes) {
                    sticker.markDrawingSaved(); // an imported picture still has to be written here
                }
            }
        }
    }

    // =====================================================================
    // Saving
    // =====================================================================

    public static void save(AppData data) {
        Properties file = new Properties();

        file.setProperty("settings.lightMode", String.valueOf(data.isLightMode()));
        file.setProperty("settings.calendarUrl", data.getCalendarUrl());
        file.setProperty("settings.twelveHours", String.valueOf(data.isTwelveHours()));
        file.setProperty("settings.noteToolbar", String.valueOf(data.isNoteToolbarShown()));
        file.setProperty("settings.reminderTimes", data.getReminderTimes());
        file.setProperty("settings.reminderSound", String.valueOf(data.isReminderSound()));
        file.setProperty("settings.recentColors", data.getRecentColors());
        List<String> dismissed = List.copyOf(data.getDismissedIds());
        file.setProperty("dismissed.count", String.valueOf(dismissed.size()));
        for (int i = 0; i < dismissed.size(); i++) {
            file.setProperty("dismissed." + i, dismissed.get(i));
        }

        List<CompletionRecord> history = data.getHistory();
        file.setProperty("history.count", String.valueOf(history.size()));
        for (int i = 0; i < history.size(); i++) {
            file.setProperty("history." + i + ".time", history.get(i).completedAt().toString());
            file.setProperty("history." + i + ".list", history.get(i).listName());
        }

        List<Sticker> stickers = data.getStickers();
        file.setProperty("sticker.count", String.valueOf(stickers.size()));
        for (int i = 0; i < stickers.size(); i++) {
            writeSticker(file, "sticker." + i + ".", stickers.get(i));
        }

        try {
            Files.createDirectories(DATA_FOLDER);
            Path temp = DATA_FOLDER.resolve("monday.properties.tmp");
            try (Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                file.store(writer, "Monday data");
            }
            replaceFile(temp, STATE_FILE);
            saveDrawings(stickers);
            deleteUnusedDrawings(stickers);
            data.markSaved();
        } catch (IOException e) {
            System.err.println("Could not save: " + e.getMessage());
        }
    }

    private static void writeSticker(Properties file, String key, Sticker sticker) {
        file.setProperty(key + "id", sticker.getId());
        file.setProperty(key + "type", sticker.getType().name());
        file.setProperty(key + "theme", sticker.getTheme());
        file.setProperty(key + "study", String.valueOf(sticker.isStudy()));
        file.setProperty(key + "opacity", String.valueOf(sticker.getOpacity()));
        file.setProperty(key + "displayMode", sticker.getDisplayMode().name());
        file.setProperty(key + "windowX", String.valueOf(sticker.getWindowX()));
        file.setProperty(key + "windowY", String.valueOf(sticker.getWindowY()));
        file.setProperty(key + "widgetWidth", String.valueOf(sticker.getWidgetWidth()));
        file.setProperty(key + "widgetHeight", String.valueOf(sticker.getWidgetHeight()));
        file.setProperty(key + "windowWidth", String.valueOf(sticker.getWindowWidth()));
        file.setProperty(key + "windowHeight", String.valueOf(sticker.getWindowHeight()));
        file.setProperty(key + "open", String.valueOf(sticker.isOpen()));
        file.setProperty(key + "textSize", sticker.getTextSize().name());
        file.setProperty(key + "font", sticker.getFontFamily());
        file.setProperty(key + "title", sticker.getCustomTitle());
        file.setProperty(key + "note", sticker.getNoteText());
        file.setProperty(key + "rich", sticker.getNoteRich());
        file.setProperty(key + "pictures", String.join("|", sticker.getPictures()));
        file.setProperty(key + "pinnedPictures", String.join("|", sticker.getPinnedPictures()));
        if (sticker.getSelectedList() != null) {
            file.setProperty(key + "selectedList", sticker.getSelectedList().getName());
        }

        List<TaskList> lists = sticker.getTaskLists();
        file.setProperty(key + "lists", String.valueOf(lists.size()));
        for (int j = 0; j < lists.size(); j++) {
            String listKey = key + "list." + j + ".";
            List<TaskItem> tasks = lists.get(j).getTasks();
            file.setProperty(listKey + "name", lists.get(j).getName());
            file.setProperty(listKey + "tasks", String.valueOf(tasks.size()));
            for (int k = 0; k < tasks.size(); k++) {
                String taskKey = listKey + "task." + k + ".";
                TaskItem task = tasks.get(k);
                file.setProperty(taskKey + "text", task.getText());
                file.setProperty(taskKey + "dueAt", task.getDueAt() == null ? "" : task.getDueAt().toString());
                file.setProperty(taskKey + "reminderStep", String.valueOf(task.getRemindersShown()));
                file.setProperty(taskKey + "urgent", String.valueOf(task.isUrgent()));
                file.setProperty(taskKey + "repeat", task.getRepeat().name());
                file.setProperty(taskKey + "sourceId", task.getSourceId());
                file.setProperty(taskKey + "important", String.valueOf(task.isImportant()));
                file.setProperty(taskKey + "done", String.valueOf(task.isDone()));
                file.setProperty(taskKey + "completedAt",
                        task.getCompletedAt() == null ? "" : task.getCompletedAt().toString());
            }
        }
    }

    /** Writes the PNG of every drawing that changed since the last save. */
    private static void saveDrawings(List<Sticker> stickers) throws IOException {
        for (Sticker sticker : stickers) {
            if (sticker.isDrawingUnsaved() && sticker.getDrawing() != null) {
                writePng(sticker.getDrawing(), drawingFile(sticker.getId()));
                sticker.markDrawingSaved();
            }
        }
    }

    /**
     * JavaFX can read images but not write them, so we copy the pixels into a
     * BufferedImage and let ImageIO (built into the JDK) write the PNG file.
     */
    private static void writePng(Image image, Path target) throws IOException {
        int width = (int) image.getWidth();
        int height = (int) image.getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        BufferedImage picture = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        PixelReader pixels = image.getPixelReader();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                picture.setRGB(x, y, pixels.getArgb(x, y));
            }
        }
        Path temp = target.resolveSibling(target.getFileName() + ".tmp");
        ImageIO.write(picture, "png", temp.toFile());
        replaceFile(temp, target);
    }

    /** Removes the PNG files of Drawing stickers that were deleted. */
    private static void deleteUnusedDrawings(List<Sticker> stickers) throws IOException {
        Set<Path> inUse = new HashSet<>();
        for (Sticker sticker : stickers) {
            inUse.add(drawingFile(sticker.getId()));
        }
        try (DirectoryStream<Path> drawings = Files.newDirectoryStream(DATA_FOLDER, "drawing-*.png")) {
            for (Path drawing : drawings) {
                if (!inUse.contains(drawing)) {
                    Files.deleteIfExists(drawing);
                }
            }
        }
    }

    /**
     * Saving safely: we first write a temporary file, then swap it into place in one step.
     * If the app is killed half-way through writing, the previous file is still intact.
     */
    private static void replaceFile(Path temp, Path target) throws IOException {
        try {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    // =====================================================================
    // Small helpers
    // =====================================================================

    private static int readInt(Properties file, String key) {
        try {
            return Integer.parseInt(file.getProperty(key, "0"));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static double readDouble(Properties file, String key, double fallback) {
        try {
            return Double.parseDouble(file.getProperty(key));
        } catch (NullPointerException | NumberFormatException e) {
            return fallback;
        }
    }
}
