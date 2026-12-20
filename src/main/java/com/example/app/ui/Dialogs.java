package com.example.app.ui;

import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;

/** Asks "Are you sure?" in Monday's own look. */
final class Dialogs {

    private Dialogs() {
    }

    /** Waits for the answer. Escape and Cancel mean no. */
    static boolean confirm(Window owner, String question, String explanation, String action) {
        boolean[] confirmed = {false};
        Stage stage = new Stage(StageStyle.TRANSPARENT);
        stage.initOwner(owner); // also keeps it in front of a pinned sticker
        stage.initModality(Modality.WINDOW_MODAL);
        stage.setTitle(question);

        Label title = new Label(question);
        title.setWrapText(true);
        title.getStyleClass().add("reminder-title");
        Label text = new Label(explanation);
        text.setWrapText(true);
        text.getStyleClass().add("card-muted");
        Button cancel = new Button("Cancel");
        cancel.setCancelButton(true);
        cancel.setOnAction(event -> stage.close());
        Button yes = new Button(action);
        yes.getStyleClass().add("danger-button");
        yes.setOnAction(event -> {
            confirmed[0] = true;
            stage.close();
        });
        HBox buttons = new HBox(8, cancel, yes);
        buttons.setAlignment(Pos.CENTER_RIGHT);

        VBox box = new VBox(12, title, text, buttons);
        box.setPrefWidth(320);
        box.getStyleClass().addAll("reminder", "theme-lagoon");
        StackPane root = new StackPane(box);
        root.getStyleClass().add("widget-root");
        root.getStylesheets().add(Dialogs.class.getResource("style.css").toExternalForm());
        Look.apply(root);
        Scene scene = new Scene(root);
        Cursors.install(scene);
        scene.setFill(Color.TRANSPARENT);
        stage.setScene(scene);
        stage.setOnShown(event -> {
            stage.setX(owner.getX() + (owner.getWidth() - stage.getWidth()) / 2);
            stage.setY(owner.getY() + (owner.getHeight() - stage.getHeight()) / 2);
        });
        stage.showAndWait();
        return confirmed[0];
    }
}
