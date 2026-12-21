package kg.ecla.monday.model;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * All the app's data in one place: every sticker plus the task completion history.
 *
 * How the board stays in sync with the stickers:
 * Whatever changes the data calls changed(). That runs every registered listener
 * (the board registers one to redraw its cards and stats) and marks the data
 * "unsaved" so the next autosave writes it to disk.
 */
public class AppData {

    /** The list a new, empty Task sticker starts with. */
    public static final String DEFAULT_LIST = "To Do";

    private final List<Sticker> stickers = new ArrayList<>();
    private final List<CompletionRecord> history = new ArrayList<>();
    private final List<Runnable> listeners = new ArrayList<>();
    /** Ids of college tasks that were deleted here, so the next sync doesn't bring them back. */
    private final Set<String> dismissedIds = new LinkedHashSet<>();
    private boolean unsaved = false;

    // --- Settings ---
    private boolean lightMode = false;
    private String calendarUrl = "";
    private boolean twelveHours = false;
    private boolean noteToolbarShown = true;
    /** When to remind before a deadline: "3d", "1d" and "1h", joined with commas. */
    public static final String ALL_REMINDER_TIMES = "3d,1d,1h";
    private String reminderTimes = ALL_REMINDER_TIMES;
    private boolean reminderSound = true;
    /** The last colours used in sketches, newest first, as "#rrggbbaa" separated by commas. */
    private String recentColors = "";
    public static final int MAX_FOCUS_MINUTES = 180;
    public static final int MAX_REST_MINUTES = 60;
    private int focusMinutes = 25;
    private TaskSort taskSort = TaskSort.DEADLINE;

    public TaskSort getTaskSort() {
        return taskSort;
    }

    public void setTaskSort(TaskSort taskSort) {
        this.taskSort = taskSort == null ? TaskSort.DEADLINE : taskSort;
        markUnsaved();
    }
    /** Pictures in notes that were stretched by hand: name -> {width, height} in pixels. */
    private final java.util.Map<String, double[]> pictureSizes = new java.util.HashMap<>();

    /** The size a picture was stretched to, or null if it was never stretched. */
    public double[] getPictureSize(String picture) {
        return pictureSizes.get(picture);
    }

    /** null puts the picture back to its own size. */
    public void setPictureSize(String picture, double[] size) {
        if (size == null) {
            pictureSizes.remove(picture);
        } else {
            pictureSizes.put(picture, size);
        }
        markUnsaved();
    }

    /** For saving: "name=width,height;..." */
    public String pictureSizesText() {
        StringBuilder text = new StringBuilder();
        pictureSizes.forEach((name, size) -> text.append(name).append('=')
                .append(Math.round(size[0])).append(',').append(Math.round(size[1])).append(';'));
        return text.toString();
    }

    /** Reads what pictureSizesText() wrote. Anything that does not fit is skipped. */
    public void readPictureSizes(String text) {
        pictureSizes.clear();
        for (String entry : text.split(";")) {
            String[] parts = entry.split("[=,]");
            try {
                if (parts.length == 3) {
                    pictureSizes.put(parts[0], new double[] {Double.parseDouble(parts[1]), Double.parseDouble(parts[2])});
                }
            } catch (NumberFormatException e) {
                // damaged entry: the picture keeps its own size
            }
        }
    }
    private int restMinutes = 5;

    public int getFocusMinutes() {
        return focusMinutes;
    }

    /** Kept between 1 and MAX_FOCUS_MINUTES, whatever is passed. */
    public void setFocusMinutes(int minutes) {
        this.focusMinutes = Math.max(1, Math.min(MAX_FOCUS_MINUTES, minutes));
        markUnsaved();
    }

    public int getRestMinutes() {
        return restMinutes;
    }

    public void setRestMinutes(int minutes) {
        this.restMinutes = Math.max(1, Math.min(MAX_REST_MINUTES, minutes));
        markUnsaved();
    }


    public List<Sticker> getStickers() {
        return stickers;
    }

    public List<CompletionRecord> getHistory() {
        return history;
    }

    public Set<String> getDismissedIds() {
        return dismissedIds;
    }

    public String getReminderTimes() {
        return reminderTimes;
    }

    public void setReminderTimes(String reminderTimes) {
        this.reminderTimes = reminderTimes;
        markUnsaved();
    }

    /** @param time "3d", "1d" or "1h" */
    public boolean remindsAt(String time) {
        return java.util.Arrays.asList(reminderTimes.split(",")).contains(time);
    }

    public void setRemindsAt(String time, boolean on) {
        java.util.List<String> times = new java.util.ArrayList<>();
        for (String each : ALL_REMINDER_TIMES.split(",")) {
            if (each.equals(time) ? on : remindsAt(each)) {
                times.add(each);
            }
        }
        setReminderTimes(String.join(",", times));
    }

    public boolean isReminderSound() {
        return reminderSound;
    }

    public void setReminderSound(boolean reminderSound) {
        this.reminderSound = reminderSound;
        markUnsaved();
    }

    public boolean isNoteToolbarShown() {
        return noteToolbarShown;
    }

    public void setNoteToolbarShown(boolean shown) {
        this.noteToolbarShown = shown;
        markUnsaved();
    }

    public boolean isTwelveHours() {
        return twelveHours;
    }

    public void setTwelveHours(boolean twelveHours) {
        this.twelveHours = twelveHours;
        markUnsaved();
    }

    public String getRecentColors() {
        return recentColors;
    }

    public void setRecentColors(String recentColors) {
        this.recentColors = recentColors;
        markUnsaved();
    }

    public boolean isLightMode() {
        return lightMode;
    }

    public void setLightMode(boolean lightMode) {
        this.lightMode = lightMode;
        unsaved = true;
    }

    /** The secret calendar link of the college system, or empty. */
    public String getCalendarUrl() {
        return calendarUrl;
    }

    public void setCalendarUrl(String calendarUrl) {
        this.calendarUrl = calendarUrl;
        unsaved = true;
    }

    public void deleteTasks(TaskList list, List<TaskItem> tasks) {
        list.getTasks().removeAll(tasks);
        setDismissed(tasks, true);
        changed();
    }

    /** Undoes deleteTasks(). Anything added in the meantime stays. */
    public void restoreTasks(TaskList list, List<TaskItem> tasks, List<TaskItem> before) {
        List<TaskItem> added = list.getTasks().stream().filter(task -> !before.contains(task)).toList();
        list.getTasks().clear();
        list.getTasks().addAll(before);
        list.getTasks().addAll(added);
        setDismissed(tasks, false);
        changed();
    }

    private void setDismissed(List<TaskItem> tasks, boolean dismissed) {
        for (TaskItem task : tasks) {
            if (task.getSourceId().isEmpty()) {
                continue;
            }
            if (dismissed) {
                dismissedIds.add(task.getSourceId());
            } else {
                dismissedIds.remove(task.getSourceId());
            }
        }
    }

    /** Creates, adds and returns a new empty sticker. */
    public Sticker createSticker(StickerType type) {
        return createSticker(type, ListArea.MY);
    }

    /** @param area for a task list: My, Home, Study or Moodle */
    public Sticker createSticker(StickerType type, ListArea area) {
        Sticker sticker = new Sticker(newId(), type);
        sticker.setArea(area);
        if (type == StickerType.TASK) {
            sticker.addList(DEFAULT_LIST);
            sticker.setTheme(nextTaskTheme());
        }
        stickers.add(sticker);
        changed();
        return sticker;
    }

    /** The colour used by the fewest task stickers, so different areas look different. */
    private String nextTaskTheme() {
        String best = null;
        long bestCount = Long.MAX_VALUE;
        for (String theme : Sticker.THEMES.subList(0, 9)) { // the colourful ones
            long count = stickers.stream()
                    .filter(s -> s.getType() == StickerType.TASK && s.getTheme().equals(theme)).count();
            if (count < bestCount) {
                best = theme;
                bestCount = count;
            }
        }
        return best;
    }

    /**
     * Adds stickers, history and settings from elsewhere. A sticker that is here already (same id)
     * is skipped, so bringing in the same data twice does not double it. Returns how many were added.
     */
    public int addFrom(List<Sticker> others, List<CompletionRecord> otherHistory, Set<String> otherDismissed,
                       String otherCalendarUrl) {
        Set<String> ids = new HashSet<>();
        stickers.forEach(sticker -> ids.add(sticker.getId()));
        int added = 0;
        for (Sticker sticker : others) {
            if (ids.add(sticker.getId())) {
                sticker.setOpen(false);
                stickers.add(sticker);
                added++;
            }
        }
        for (CompletionRecord record : otherHistory) {
            if (!history.contains(record)) {
                history.add(record);
            }
        }
        dismissedIds.addAll(otherDismissed);
        if (calendarUrl.isEmpty() && !otherCalendarUrl.isEmpty()) {
            setCalendarUrl(otherCalendarUrl);
        }
        changed();
        return added;
    }

    /** Renames a task sticker's list, and its history too unless another sticker shares the name. */
    public void renameTaskSticker(Sticker sticker, String newName) {
        TaskList list = sticker.getSelectedList();
        String oldName = list.getName();
        list.setName(newName);
        sticker.setSelectedListName(newName);
        if (!allListNames().contains(oldName)) {
            history.replaceAll(r -> r.listName().equals(oldName)
                    ? new CompletionRecord(r.completedAt(), newName) : r);
        }
        changed();
    }

    /** Puts a just-deleted sticker back where it was. */
    public void restoreSticker(Sticker sticker, int index) {
        stickers.add(Math.min(index, stickers.size()), sticker);
        sticker.getTaskLists().forEach(list -> setDismissed(list.getTasks(), false));
        if (sticker.getDrawing() != null) {
            sticker.setDrawing(sticker.getDrawing()); // its PNG may be gone already: write it again
        }
        changed();
    }

    public void deleteSticker(Sticker sticker) {
        stickers.remove(sticker);
        sticker.getTaskLists().forEach(list -> setDismissed(list.getTasks(), true));
        changed();
    }

    /**
     * Ticks or unticks a task. Ticking stores the time on the task and adds a history entry;
     * unticking removes both again, so toggling a box back and forth doesn't inflate the stats.
     */
    public void setTaskDone(TaskList list, TaskItem task, boolean done) {
        if (done && !task.isDone()) {
            LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
            task.markDone(now);
            history.add(new CompletionRecord(now, list.getName()));
            TaskItem next = task.startNext(now);
            if (next != null) {
                list.getTasks().add(next);
            }
        } else if (!done && task.isDone()) {
            removeFromHistory(task.getCompletedAt(), list.getName());
            task.markNotDone();
            list.getTasks().remove(task.takeBackNext());
        }
        changed();
    }

    private void removeFromHistory(LocalDateTime when, String listName) {
        for (int i = 0; i < history.size(); i++) {
            CompletionRecord record = history.get(i);
            if (record.completedAt().equals(when) && record.listName().equals(listName)) {
                history.remove(i);
                return;
            }
        }
    }

    /** Every task list name used on any sticker, in the order they first appear. */
    public List<String> allListNames() {
        Set<String> names = new LinkedHashSet<>();
        for (Sticker sticker : stickers) {
            for (TaskList list : sticker.getTaskLists()) {
                names.add(list.getName());
            }
        }
        return new ArrayList<>(names);
    }

    // ---------------------------------------------------------------------
    // Change notification and save tracking
    // ---------------------------------------------------------------------

    /** Registers code to run after every change (used by the board to redraw itself). */
    public void addListener(Runnable listener) {
        listeners.add(listener);
    }

    /** Call after changing anything the board shows. */
    public void changed() {
        unsaved = true;
        for (Runnable listener : listeners) {
            listener.run();
        }
    }

    /** Call after a change the board doesn't show, such as a sticker window being moved. */
    public void markUnsaved() {
        unsaved = true;
    }

    public boolean isUnsaved() {
        return unsaved;
    }

    public void markSaved() {
        unsaved = false;
    }

    /** A new random sticker id, e.g. "1a2b3c4d". */
    public static String newId() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    // ---------------------------------------------------------------------
    // First-launch sample data
    // ---------------------------------------------------------------------

    public static AppData createSampleData() {
        AppData data = new AppData();

        Sticker welcome = new Sticker(newId(), StickerType.NOTE);
        welcome.setCustomTitle("Welcome aboard");
        welcome.setNoteText("""
                # Every card is a sticker
                Click it to edit.

                The screen icon turns it into a desktop widget, the pin keeps it above other \
                windows, and the drop changes how see-through it is.""");
        data.stickers.add(welcome);

        Sticker java = data.createSticker(StickerType.TASK);
        data.renameTaskSticker(java, "Java");
        TaskItem notes = new TaskItem("Review JavaFX notes");
        notes.setDueAt(LocalDate.now().plusDays(1).atTime(18, 0));
        java.getSelectedList().getTasks().add(notes);
        java.setDisplayMode(DisplayMode.DESKTOP_WIDGET); // show one widget on first launch

        Sticker home = data.createSticker(StickerType.TASK);
        data.renameTaskSticker(home, "Home");
        home.getSelectedList().getTasks().add(new TaskItem("Water the plants"));
        home.getSelectedList().getTasks().add(new TaskItem("Do the laundry"));

        data.markUnsaved();
        return data;
    }
}
