package com.example.app.model;

/** The three kinds of sticker. Each one shows only one kind of content. */
public enum StickerType {

    TASK("Tasks", "theme-lagoon"),
    NOTE("Note", "theme-moonlight"),
    DRAWING("Sketch", "theme-seafoam");

    private final String title;
    private final String defaultTheme;

    StickerType(String title, String defaultTheme) {
        this.title = title;
        this.defaultTheme = defaultTheme;
    }

    /** Text shown in the sticker's header and on its board card. */
    public String getTitle() {
        return title;
    }

    /** Colour theme (a CSS class from style.css) a brand-new sticker of this type starts with. */
    public String getDefaultTheme() {
        return defaultTheme;
    }
}
