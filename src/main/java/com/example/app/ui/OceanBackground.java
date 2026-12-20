package com.example.app.ui;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.TranslateTransition;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Ellipse;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

import java.util.List;

/**
 * The board's backdrop: the sea at night or in the morning, with mist, a faint whale
 * and slow waves.
 * It is kept dim on purpose, so it never competes with the cards in front of it.
 */
class OceanBackground extends Pane {

    private static final double WAVE_LENGTH = 520;

    private final Ellipse moonlight = new Ellipse();
    private final Ellipse cloudLeft = new Ellipse();
    private final Ellipse cloudRight = new Ellipse();
    private final Whale whale = new Whale();
    private final Path farWave = wave();
    private final Path nearWave = wave();
    private final List<Animation> drift =
            List.of(drift(farWave, 46, true), drift(nearWave, 30, false));

    OceanBackground() {
        getStyleClass().add("ocean");
        setLight(Look.isLight());
        setMouseTransparent(true);
        whale.setRotate(-14);
        getChildren().addAll(moonlight, cloudLeft, cloudRight, whale, farWave, nearWave);

        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(widthProperty());
        clip.heightProperty().bind(heightProperty());
        setClip(clip);
    }

    void setLight(boolean light) {
        if (light) {
            whale.setColors(Color.web("#2f6583"), Color.web("#e3eff5"), 0.23);
            farWave.setFill(Color.web("#a9cfe0", 0.45));
            nearWave.setFill(Color.web("#8fc0d6", 0.45));
            paintMist("#ffffff", 0.95);
        } else {
            whale.setColors(Color.web("#dfe8ec"), Color.web("#08202e"), 0.14);
            farWave.setFill(Color.web("#12344a", 0.55));
            nearWave.setFill(Color.web("#0b2435", 0.85));
            paintMist("#a9c3d2", 0.12);
        }
    }

    private void paintMist(String color, double strength) {
        for (Ellipse cloud : List.of(moonlight, cloudLeft, cloudRight)) {
            cloud.setFill(new RadialGradient(0, 0, 0.5, 0.5, 0.5, true, CycleMethod.NO_CYCLE,
                    new Stop(0, Color.web(color, strength)),
                    new Stop(0.5, Color.web(color, strength * 0.4)),
                    new Stop(1, Color.web(color, 0))));
        }
    }

    /** The waves only move while the board is in use, so an idle app costs no processor time. */
    void setMoving(boolean moving) {
        for (Animation animation : drift) {
            if (moving) {
                animation.play();
            } else {
                animation.pause();
            }
        }
    }

    @Override
    protected void layoutChildren() {
        double w = getWidth();
        double h = getHeight();
        place(moonlight, w * 0.70, h * 0.42, w * 0.34, h * 0.42);
        place(cloudLeft, w * 0.26, h * 0.90, w * 0.42, h * 0.20);
        place(cloudRight, w * 0.92, h * 0.12, w * 0.34, h * 0.18);
        whale.setLayoutX(w - 520);
        whale.setLayoutY(h - 345);
        shape(farWave, w, h, 92, 13);
        shape(nearWave, w, h, 58, 17);
    }

    private static void place(Ellipse ellipse, double x, double y, double radiusX, double radiusY) {
        ellipse.setCenterX(x);
        ellipse.setCenterY(y);
        ellipse.setRadiusX(radiusX);
        ellipse.setRadiusY(radiusY);
    }

    private static Path wave() {
        Path path = new Path();
        path.setStroke(Color.web("#a7d4ff", 0.10));
        return path;
    }

    /** One wave length wider than the window, so it can slide by that much and repeat seamlessly. */
    private static void shape(Path path, double w, double h, double height, double swell) {
        path.getElements().setAll(new MoveTo(-WAVE_LENGTH - 2, h + 4));
        for (double x = -WAVE_LENGTH - 2; x <= w + WAVE_LENGTH; x += 10) {
            double angle = 2 * Math.PI * x / WAVE_LENGTH;
            path.getElements().add(new LineTo(x, h - height + swell * Math.sin(angle)
                    + swell * 0.3 * Math.sin(2 * angle + 1)));
        }
        path.getElements().add(new LineTo(w + WAVE_LENGTH, h + 4));
    }

    private static Animation drift(Path path, double seconds, boolean toRight) {
        TranslateTransition move = new TranslateTransition(Duration.seconds(seconds), path);
        move.setFromX(0);
        move.setToX(toRight ? WAVE_LENGTH : -WAVE_LENGTH);
        move.setInterpolator(Interpolator.LINEAR);
        move.setCycleCount(Animation.INDEFINITE);
        return move;
    }
}
