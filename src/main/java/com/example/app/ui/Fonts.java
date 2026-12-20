package com.example.app.ui;

import com.example.app.model.Sticker;
import javafx.scene.text.Font;

import java.util.List;

/** The fonts offered in the "Aa" menu. All of them can also write Russian. */
final class Fonts {

    private static final List<String> CHOICES = List.of("Segoe UI", "Segoe UI Light", "Georgia", "Cambria",
            "Trebuchet MS", "Comic Sans MS", "Segoe Print", "Segoe Script", "Consolas");

    private Fonts() {
    }

    /** Only the fonts this computer really has. */
    static List<String> available() {
        List<String> installed = Font.getFamilies();
        return CHOICES.stream().filter(installed::contains).toList();
    }

    static String style(Sticker sticker) {
        return style(sticker.getFontFamily(), sticker.getTextSize().getPixels(), false);
    }

    static String style(String family, double pixels, boolean bold) {
        return "-fx-font-family: \"" + family + "\"; -fx-font-size: " + Math.round(pixels) + "px;"
                + " -fx-font-weight: " + (bold ? "bold" : "normal") + ";";
    }
}
