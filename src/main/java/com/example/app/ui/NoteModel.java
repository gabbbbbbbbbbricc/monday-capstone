package com.example.app.ui;

import javafx.scene.layout.Region;
import jfx.incubator.scene.control.richtext.RichTextArea;
import jfx.incubator.scene.control.richtext.model.RichParagraph;
import jfx.incubator.scene.control.richtext.model.RichTextModel;

import java.io.IOException;
import java.io.OutputStream;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The text of a note, where a picture can stand on its own line between the paragraphs.
 *
 * The editor keeps such a line as a short piece of text: a marker character and the picture's
 * file name. On screen that line is shown as the picture itself; when the note is saved it is
 * written as the text, so the picture comes back in the same place.
 */
final class NoteModel extends RichTextModel {

    static final String MARK = "\uFFFC";
    /** The marker and a picture name, such as "picture-1a2b3c.png". */
    static final Pattern PICTURE = Pattern.compile(MARK + "(picture-[A-Za-z0-9_-]+\\.(?:png|jpe?g|gif|bmp))");

    private final Function<String, Region> pictureView;
    /** True while saving: picture lines are written as their text. */
    private boolean raw;

    NoteModel(Function<String, Region> pictureView) {
        this.pictureView = pictureView;
    }

    /** The picture of a line, or null for a line of text. */
    static String pictureOf(String paragraphText) {
        Matcher matcher = PICTURE.matcher(paragraphText);
        return matcher.matches() ? matcher.group(1) : null;
    }

    static String line(String picture) {
        return MARK + picture;
    }

    @Override
    public RichParagraph getParagraph(int index) {
        if (!raw) {
            String picture = pictureOf(getPlainText(index));
            if (picture != null) {
                return RichParagraph.of(() -> pictureView.apply(picture));
            }
        }
        return super.getParagraph(index);
    }

    void write(RichTextArea area, OutputStream out) throws IOException {
        raw = true;
        try {
            area.write(out);
        } finally {
            raw = false;
        }
    }
}
