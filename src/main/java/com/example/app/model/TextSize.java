package com.example.app.model;

/** Text sizes for note and task stickers, chosen from the "Aa" menu. */
public enum TextSize {

    SMALL(12),
    MEDIUM(14),
    LARGE(17),
    EXTRA_LARGE(21);

    private final int pixels;

    TextSize(int pixels) {
        this.pixels = pixels;
    }

    public int getPixels() {
        return pixels;
    }

    /** Like valueOf(), but falls back to MEDIUM instead of throwing on an unknown name. */
    public static TextSize fromName(String name) {
        for (TextSize size : values()) {
            if (size.name().equals(name)) {
                return size;
            }
        }
        return MEDIUM;
    }
}
