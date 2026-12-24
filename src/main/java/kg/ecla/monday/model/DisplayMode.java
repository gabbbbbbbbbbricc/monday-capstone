package kg.ecla.monday.model;

/** How a sticker is shown outside the board. Every sticker is in exactly one mode. */
public enum DisplayMode {

    /** Lives on the board; it can be opened in the full editor window. */
    NORMAL,
    /** A compact widget on the desktop. Other windows may cover it. */
    DESKTOP_WIDGET,
    /** The full editor, kept above all other windows, so it can still be changed while you work. */
    FOCUS_PINNED;

    /** True only for the mode that shows the compact widget window. */
    public boolean isWidget() {
        return this == DESKTOP_WIDGET;
    }

    /** Like valueOf(), but returns the fallback instead of throwing on a missing or unknown name. */
    public static DisplayMode fromName(String name, DisplayMode fallback) {
        for (DisplayMode mode : values()) {
            if (mode.name().equals(name)) {
                return mode;
            }
        }
        return fallback;
    }
}
