package kg.ecla.monday.ui;

import kg.ecla.monday.model.Sticker;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.input.MouseEvent;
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
 * scroll the mouse wheel over it. On the slider, a click puts the value right where it was.
 */
class OpacityButton extends Button {

    private static final double WHEEL_STEP = 5;

    /** True while the knob itself is dragged, so the slider moves it as usual. */
    private boolean draggingThumb;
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
        // A click anywhere on the bar puts the value right there, and dragging goes on from it.
        slider.addEventFilter(MouseEvent.MOUSE_PRESSED, this::jumpTo);
        slider.addEventFilter(MouseEvent.MOUSE_DRAGGED, this::jumpTo);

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

    /** Sets the value under the mouse. A drag that started on the round knob is left to the slider. */
    private void jumpTo(MouseEvent event) {
        Region track = (Region) slider.lookup(".track");
        if (track == null || event.getEventType() == MouseEvent.MOUSE_PRESSED && onThumb(event)) {
            draggingThumb = true;
            return;
        }
        if (event.getEventType() == MouseEvent.MOUSE_PRESSED) {
            draggingThumb = false;
        }
        if (draggingThumb) {
            return;
        }
        Bounds bar = track.getBoundsInParent();
        double share = (event.getX() - bar.getMinX()) / bar.getWidth();
        slider.setValue(slider.getMin() + Math.max(0, Math.min(1, share)) * (slider.getMax() - slider.getMin()));
        event.consume();
    }

    private boolean onThumb(MouseEvent event) {
        Node thumb = slider.lookup(".thumb");
        return thumb != null && thumb.getBoundsInParent().contains(event.getX(), event.getY());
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
