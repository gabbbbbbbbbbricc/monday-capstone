package com.example.app.ui;

import com.example.app.model.Sticker;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;

/**
 * How notes store their headings. The text stays plain and readable: a line starting with
 * "# " is a title, "## " a subtitle, and everything else normal text.
 */
final class NoteText {

    enum Style {
        TITLE("# ", 1.6), SUBTITLE("## ", 1.2), TEXT("", 1.0);

        final String prefix;
        /** Size compared to normal text. */
        final double scale;

        Style(String prefix, double scale) {
            this.prefix = prefix;
            this.scale = scale;
        }

        String css(Sticker sticker) {
            return Fonts.style(sticker.getFontFamily(), sticker.getTextSize().getPixels() * scale, this != TEXT);
        }
    }

    /** One line of a note, without its prefix. */
    record Line(Style style, String text) {

        static Line parse(String raw) {
            for (Style style : List.of(Style.TITLE, Style.SUBTITLE)) {
                if (raw.startsWith(style.prefix)) {
                    return new Line(style, raw.substring(style.prefix.length()));
                }
            }
            return new Line(Style.TEXT, raw);
        }

        String raw() {
            return style.prefix + text;
        }
    }

    private NoteText() {
    }

    static List<Line> parse(String note) {
        List<Line> lines = new ArrayList<>();
        for (String raw : note.split("\n", -1)) {
            lines.add(Line.parse(raw));
        }
        return lines;
    }

    static String format(List<Line> lines) {
        return String.join("\n", lines.stream().map(Line::raw).toList());
    }

    /** A read-only view of a note for cards and widgets. */
    static VBox view(Sticker sticker, int maxChars) {
        VBox box = new VBox(2);
        int left = maxChars;
        for (Line line : parse(sticker.getNoteText().strip())) {
            if (left <= 0) {
                break;
            }
            String text = line.text().length() > left ? line.text().substring(0, left) + "..." : line.text();
            left -= Math.max(20, line.text().length()); // empty and short lines take up space as well
            Label label = new Label(text);
            label.setWrapText(true);
            label.setMinHeight(Region.USE_PREF_SIZE);
            label.setStyle(line.style().css(sticker));
            label.getStyleClass().add("card-text");
            box.getChildren().add(label);
        }
        return box;
    }
}
