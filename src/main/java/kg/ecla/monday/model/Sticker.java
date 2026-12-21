package kg.ecla.monday.model;

import javafx.scene.image.Image;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Everything about one sticker: its window settings and its content.
 * The board and the sticker's desktop window both read this same object, which is
 * what keeps them in sync.
 *
 * Only the fields that match the sticker's type are used: task lists for TASK,
 * noteText for NOTE, drawing for DRAWING.
 */
public class Sticker {

    /** CSS class names of the colour themes, defined in style.css. */
    public static final List<String> THEMES = List.of(
            "theme-lagoon", "theme-coral", "theme-kelp", "theme-jellyfish", "theme-starfish", "theme-anemone",
            "theme-seafoam", "theme-moonlight", "theme-urchin", "theme-storm", "theme-orca", "theme-abyss",
            "theme-cloud", "theme-shell",
            // added later
            "theme-clownfish", "theme-reef", "theme-seaglass", "theme-turtle", "theme-manta", "theme-nudibranch",
            "theme-lantern", "theme-squid", "theme-pearl", "theme-sand");

    /** Theme names of the Sticky Notes version and what they became. */
    private static final Map<String, String> OLD_THEMES = Map.of(
            "theme-yellow", "theme-starfish", "theme-blue", "theme-lagoon", "theme-green", "theme-kelp",
            "theme-lavender", "theme-jellyfish", "theme-dark", "theme-orca");

    public static final String DEFAULT_FONT = "Segoe UI";
    public static final double DEFAULT_OPACITY = 0.92;
    public static final double MIN_OPACITY = 0.2;

    public static final double DEFAULT_WIDGET_WIDTH = 270;
    public static final double DEFAULT_WIDGET_HEIGHT = 220;
    public static final double MIN_WIDGET_WIDTH = 210;
    public static final double MIN_WIDGET_HEIGHT = 90;
    public static final double DEFAULT_WINDOW_WIDTH = 360;
    public static final double DEFAULT_WINDOW_HEIGHT = 560;
    public static final double MIN_WINDOW_WIDTH = 330;
    public static final double MIN_WINDOW_HEIGHT = 300;

    private final String id;
    private final StickerType type;

    // --- Desktop window settings ---
    private String theme;
    private double opacity = DEFAULT_OPACITY;
    private DisplayMode displayMode = DisplayMode.NORMAL;
    private double windowX = Double.NaN; // NaN means "never placed yet"
    private double windowY = Double.NaN;
    private double widgetWidth = DEFAULT_WIDGET_WIDTH;
    private double widgetHeight = DEFAULT_WIDGET_HEIGHT;
    private double windowWidth = DEFAULT_WINDOW_WIDTH;
    private double windowHeight = DEFAULT_WINDOW_HEIGHT;
    private boolean open = false;  // true while its full editor window is open (NORMAL mode only)
    /** The space (Study, Home, ...) this sticker is in. */
    private String spaceId;
    /** For a task list made from a calendar: that calendar, else null. */
    private String calendarId;

    // --- Content ---
    private TextSize textSize = TextSize.MEDIUM;
    private String title = ""; // custom name of a note or sketch; task stickers use their list name
    private String fontFamily = DEFAULT_FONT;
    private String noteText = "";
    /** The note with all its formatting, in the format of the rich text editor. Empty for old notes. */
    private String noteRich = "";
    /** File names of the pictures added to a note (in the data folder). */
    private final List<String> pictures = new ArrayList<>();
    /** The pictures kept at the top of the note instead of in the text (also in {@link #pictures}). */
    private final List<String> pinnedPictures = new ArrayList<>();
    private final List<TaskList> taskLists = new ArrayList<>();
    private String selectedListName;
    private Image drawing;
    private boolean drawingUnsaved = false;

    public Sticker(String id, StickerType type) {
        this.id = id;
        this.type = type;
        this.theme = type.getDefaultTheme();
    }

    public String getId() {
        return id;
    }

    public StickerType getType() {
        return type;
    }

    public String getTheme() {
        return theme;
    }

    public void setTheme(String theme) {
        theme = theme == null ? null : OLD_THEMES.getOrDefault(theme, theme);
        this.theme = theme != null && THEMES.contains(theme) ? theme : type.getDefaultTheme();
    }

    public double getOpacity() {
        return opacity;
    }

    public void setOpacity(double opacity) {
        this.opacity = Math.max(MIN_OPACITY, Math.min(1.0, opacity));
    }

    public DisplayMode getDisplayMode() {
        return displayMode;
    }

    public void setDisplayMode(DisplayMode displayMode) {
        this.displayMode = displayMode;
    }

    public double getWindowX() {
        return windowX;
    }

    public double getWindowY() {
        return windowY;
    }

    /** False until the sticker has been on the screen for the first time. */
    public boolean hasWindowPosition() {
        return !Double.isNaN(windowX) && !Double.isNaN(windowY);
    }

    public void setWindowPosition(double x, double y) {
        this.windowX = x;
        this.windowY = y;
    }

    public double getWidgetWidth() {
        return widgetWidth;
    }

    public double getWidgetHeight() {
        return widgetHeight;
    }

    /** Sets the size of the compact widget, but never smaller than its buttons need. */
    public void setWidgetSize(double width, double height) {
        this.widgetWidth = Math.max(MIN_WIDGET_WIDTH, width);
        this.widgetHeight = Math.max(MIN_WIDGET_HEIGHT, height);
    }

    public double getWindowWidth() {
        return windowWidth;
    }

    public double getWindowHeight() {
        return windowHeight;
    }

    /** The size of the full editor window. */
    public void setWindowSize(double width, double height) {
        this.windowWidth = Math.max(MIN_WINDOW_WIDTH, width);
        this.windowHeight = Math.max(MIN_WINDOW_HEIGHT, height);
    }

    public String getSpaceId() {
        return spaceId;
    }

    public void setSpaceId(String spaceId) {
        this.spaceId = spaceId;
    }

    public String getCalendarId() {
        return calendarId;
    }

    public void setCalendarId(String calendarId) {
        this.calendarId = calendarId;
    }

    public boolean isOpen() {
        return open;
    }

    public void setOpen(boolean open) {
        this.open = open;
    }

    public TextSize getTextSize() {
        return textSize;
    }

    public void setTextSize(TextSize textSize) {
        this.textSize = textSize;
    }

    /** What the sticker is called everywhere: its list name, its own title, or just "Note" / "Sketch". */
    public String getTitle() {
        TaskList list = getSelectedList();
        if (list != null) {
            return list.getName();
        }
        if (!title.isBlank()) {
            return title;
        }
        // An unnamed note that starts with a heading is called like that heading.
        String firstLine = noteText.strip().lines().findFirst().orElse("");
        String heading = firstLine.startsWith("# ") ? firstLine.substring(2).strip() : "";
        return heading.isEmpty() ? type.getTitle() : heading;
    }

    /** The custom title only; empty if the sticker was never named. */
    public String getCustomTitle() {
        return title;
    }

    public void setCustomTitle(String title) {
        this.title = title;
    }

    public String getFontFamily() {
        return fontFamily;
    }

    public void setFontFamily(String fontFamily) {
        this.fontFamily = fontFamily;
    }

    /**
     * The note as plain text, for search and previews. A line starting with "# " is a title, one with
     * "## " a subtitle, and list items start with "\u2022 ", "\u2013 " or "1. ".
     */
    public String getNoteText() {
        return noteText;
    }

    public void setNoteText(String noteText) {
        this.noteText = noteText;
    }

    public String getNoteRich() {
        return noteRich;
    }

    public void setNoteRich(String noteRich) {
        this.noteRich = noteRich;
    }

    public List<String> getPictures() {
        return pictures;
    }

    public List<String> getPinnedPictures() {
        return pinnedPictures;
    }

    // ---------------------------------------------------------------------
    // Task lists
    // ---------------------------------------------------------------------

    public List<TaskList> getTaskLists() {
        return taskLists;
    }

    /** Returns the list with this name, or null if there is none. */
    public TaskList findList(String name) {
        for (TaskList list : taskLists) {
            if (list.getName().equals(name)) {
                return list;
            }
        }
        return null;
    }

    /** Adds a list with this name, or returns the existing one if the name is taken. */
    public TaskList addList(String name) {
        TaskList list = findList(name);
        if (list == null) {
            list = new TaskList(name);
            taskLists.add(list);
        }
        return list;
    }

    /** The list currently shown on the sticker (the first list if none was chosen). */
    public TaskList getSelectedList() {
        TaskList list = findList(selectedListName);
        if (list == null && !taskLists.isEmpty()) {
            list = taskLists.get(0);
        }
        return list;
    }

    public void setSelectedListName(String name) {
        this.selectedListName = name;
    }

    // ---------------------------------------------------------------------
    // Drawing
    // ---------------------------------------------------------------------

    public Image getDrawing() {
        return drawing;
    }

    /** Stores a new picture; it will be written to its PNG file at the next save. */
    public void setDrawing(Image drawing) {
        this.drawing = drawing;
        this.drawingUnsaved = true;
    }

    public boolean isDrawingUnsaved() {
        return drawingUnsaved;
    }

    public void markDrawingSaved() {
        drawingUnsaved = false;
    }

    // ---------------------------------------------------------------------
    // Search
    // ---------------------------------------------------------------------

    /** True if the search text appears in this sticker's type, note text, list names or tasks. */
    /**
     * Search: big and small letters don't matter, and neither does the order of the words.
     * Every word has to be somewhere in the sticker: its name, note, list names or tasks.
     */
    public boolean matches(String search) {
        if (search == null || search.isBlank()) {
            return true;
        }
        StringBuilder all = new StringBuilder(getTitle()).append('\n').append(noteText);
        for (TaskList list : taskLists) {
            all.append('\n').append(list.getName());
            for (TaskItem task : list.getTasks()) {
                all.append('\n').append(task.getText());
            }
        }
        String text = all.toString().toLowerCase(java.util.Locale.ROOT);
        for (String word : search.toLowerCase(java.util.Locale.ROOT).strip().split("\\s+")) {
            if (!text.contains(word)) {
                return false;
            }
        }
        return true;
    }
}
