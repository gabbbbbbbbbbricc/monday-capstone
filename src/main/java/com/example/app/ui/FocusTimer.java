package com.example.app.ui;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.util.Duration;

import java.time.Instant;

/** A bar inside a widget that counts 25 minutes of work, then 5 of rest, and so on until stopped. */
class FocusTimer extends HBox {

    private static final java.time.Duration WORK = java.time.Duration.ofMinutes(25);
    private static final java.time.Duration REST = java.time.Duration.ofMinutes(5);

    private final WindowManager windows;
    private final Label phaseLabel = new Label();
    private final Label timeLabel = new Label();
    private final Button pauseButton = new Button();
    private final Timeline clock = new Timeline(new KeyFrame(Duration.millis(250), event -> tick()));

    private boolean working;
    /** When the current phase ends. Comparing with the real time keeps it exact, even after standby. */
    private Instant end;
    /** The time that was left when it was paused, or null while it runs. */
    private java.time.Duration paused;

    FocusTimer(WindowManager windows) {
        super(6);
        this.windows = windows;
        setAlignment(Pos.CENTER_LEFT);
        getStyleClass().add("focus-timer");
        timeLabel.getStyleClass().add("focus-time");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        pauseButton.getStyleClass().add("link-button");
        pauseButton.setOnAction(event -> pauseOrContinue());
        Button stopButton = new Button("Stop");
        stopButton.getStyleClass().add("link-button");
        stopButton.setOnAction(event -> stop());
        getChildren().addAll(timeLabel, phaseLabel, spacer, pauseButton, stopButton);
        clock.setCycleCount(Timeline.INDEFINITE);
        stop();
    }

    /** Starts the timer, or stops it if it is running. */
    void toggle() {
        if (isVisible()) {
            stop();
        } else {
            start(true);
        }
    }

    void stop() {
        clock.stop();
        setVisible(false);
        setManaged(false);
    }

    private void start(boolean working) {
        this.working = working;
        paused = null;
        end = Instant.now().plus(working ? WORK : REST);
        phaseLabel.setText(working ? "Focus" : "Rest");
        pauseButton.setText("Pause");
        setVisible(true);
        setManaged(true);
        clock.play();
        tick();
    }

    private void pauseOrContinue() {
        if (paused == null) {
            paused = java.time.Duration.between(Instant.now(), end);
            clock.pause();
            pauseButton.setText("Continue");
        } else {
            end = Instant.now().plus(paused);
            paused = null;
            clock.play();
            pauseButton.setText("Pause");
        }
    }

    private void tick() {
        long seconds = (java.time.Duration.between(Instant.now(), end).toMillis() + 999) / 1000;
        if (seconds <= 0) {
            boolean finishedWork = working;
            start(!working);
            windows.notify(finishedWork ? "Time to come up for air" : "Back to the deep",
                    finishedWork ? "25 minutes done. Rest for 5." : "The break is over. 25 minutes of focus.");
            return;
        }
        timeLabel.setText(String.format("%02d:%02d", seconds / 60, seconds % 60));
    }
}
