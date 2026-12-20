package com.example.app.ui;

import com.example.app.model.Sticker;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;

import java.util.function.DoubleConsumer;

/**
 * Transparency that works like a volume control: click the drop for a slider, or just
 * scroll the mouse wheel over it.
 */
class OpacityButton extends Button {

    private static final double WHEEL_STEP = 5;

    private final Slider slider = new Slider(Sticker.MIN_OPACITY * 100, 100, 100);

    /** @param onChange receives the new opacity (0.2 to 1.0) while the slider moves */
    OpacityButton(double opacity, DoubleConsumer onChange) {
        getStyleClass().add("header-button");
        setMinWidth(Region.USE_PREF_SIZE);
        Icons.apply(this, "icon-drop", "Transparency (click, or scroll here)");

        Label percent = new Label();
        percent.getStyleClass().add("volume-percent");
        slider.getStyleClass().add("volume-slider");
        slider.setPrefWidth(150);
        slider.setValue(opacity * 100); // before listening, so opening a window changes nothing
        slider.valueProperty().addListener((obs, oldValue, value) -> {
            percent.setText(Math.round(value.doubleValue()) + "%");
            paintTrack();
            onChange.accept(value.doubleValue() / 100);
        });
        // The track only exists after the popup was shown once.
        slider.skinProperty().addListener((obs, oldSkin, skin) -> javafx.application.Platform.runLater(this::paintTrack));
        percent.setText(Math.round(opacity * 100) + "%");

        HBox box = new HBox(8, slider, percent);
        box.setAlignment(Pos.CENTER_LEFT);
        CustomMenuItem item = new CustomMenuItem(box, false); // false = stay open while dragging
        item.getStyleClass().add("volume-item");
        ContextMenu popup = new ContextMenu(item);

        setOnAction(event -> popup.show(this, Side.BOTTOM, 0, 4));
        setOnScroll(event -> {
            slider.setValue(slider.getValue() + Math.signum(event.getDeltaY()) * WHEEL_STEP);
            event.consume();
        });
    }

    /** Fills the track up to the thumb, like a volume bar. */
    private void paintTrack() {
        Region track = (Region) slider.lookup(".track");
        if (track != null) {
            double filled = 100 * (slider.getValue() - slider.getMin()) / (slider.getMax() - slider.getMin());
            track.setStyle(String.format(java.util.Locale.ROOT, "-fx-background-color: linear-gradient(to right, "
                    + "-fx-accent %.1f%%, derive(-note-border, 10%%) %.1f%%);", filled, filled));
        }
    }
}
