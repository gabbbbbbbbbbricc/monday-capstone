package com.example.app.ui;

import com.example.app.model.AppData;
import com.example.app.model.Sticker;
import javafx.scene.layout.VBox;

/**
 * The body of a sticker window. TaskContent, NoteContent and DrawingContent all extend this.
 * Each one edits its Sticker object directly and then calls data.changed(), which updates
 * the board and schedules a save.
 */
public abstract class StickerContent extends VBox {

    protected final Sticker sticker;
    protected final AppData data;

    protected StickerContent(Sticker sticker, AppData data) {
        this.sticker = sticker;
        this.data = data;
        setSpacing(6);
    }

    /** Called after the sticker's tasks were changed outside this window. */
    void refresh() {
    }

    /** Called when a size or font is picked from the "Aa" menu. Drawings ignore it. */
    void applyFont() {
    }
}
