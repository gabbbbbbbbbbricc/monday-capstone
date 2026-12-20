package com.example.app.ui;

import javafx.animation.PauseTransition;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.util.Duration;

/** "Deleted ...  Undo": appears after something is deleted and goes away by itself. */
class UndoBar extends HBox {

    private final Label message = new Label();
    private final Button undoButton = new Button("Undo");
    private final PauseTransition timeout = new PauseTransition(Duration.seconds(8));

    UndoBar() {
        super(12);
        setAlignment(Pos.CENTER_LEFT);
        getStyleClass().add("undo-bar");
        message.setMinWidth(0);
        HBox.setHgrow(message, Priority.ALWAYS);
        undoButton.setMinWidth(Region.USE_PREF_SIZE);
        undoButton.getStyleClass().add("undo-button");
        getChildren().addAll(message, undoButton);
        setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        timeout.setOnFinished(event -> setShown(false));
        setShown(false);
    }

    void offer(String text, Runnable undo) {
        message.setText(text);
        undoButton.setOnAction(event -> {
            setShown(false);
            undo.run();
        });
        setShown(true);
        timeout.playFromStart();
    }

    private void setShown(boolean shown) {
        setVisible(shown);
        setManaged(shown);
    }
}
