package com.example.app.ui;

import com.example.app.storage.StickerStorage;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;

/** A picture of a note, big, with a button to remove it from the note. */
final class PictureWindow {

    private PictureWindow() {
    }

    static void show(Window owner, String picture, Runnable onRemove) {
        Image image = new Image(StickerStorage.pictureFile(picture).toUri().toString());
        Rectangle2D screen = Screen.getPrimary().getVisualBounds();
        ImageView view = new ImageView(image);
        view.setPreserveRatio(true);
        view.setFitWidth(Math.min(image.getWidth(), screen.getWidth() * 0.7));
        view.setFitHeight(Math.min(image.getHeight(), screen.getHeight() * 0.7));

        Stage stage = new Stage();
        stage.initOwner(owner);
        stage.initModality(Modality.WINDOW_MODAL);
        stage.setTitle("Picture");
        stage.getIcons().add(AppIcon.image());

        Button remove = new Button("Remove from the note");
        remove.getStyleClass().add("soft-button");
        remove.setOnAction(event -> {
            if (Dialogs.confirm(stage, "Remove this picture?", "It will be gone from the note.", "Remove")) {
                stage.close();
                onRemove.run();
            }
        });
        Button close = new Button("Close");
        close.getStyleClass().add("primary-button");
        close.setOnAction(event -> stage.close());
        HBox buttons = new HBox(8, remove, close);
        buttons.setAlignment(Pos.CENTER_RIGHT);

        VBox root = new VBox(12, new StackPane(view), buttons);
        root.getStyleClass().addAll("picture-window", "theme-lagoon");
        root.getStylesheets().add(PictureWindow.class.getResource("style.css").toExternalForm());
        Look.apply(root);
        Scene scene = new Scene(root);
        Cursors.install(scene);
        scene.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                stage.close();
            }
        });
        stage.setScene(scene);
        stage.show();
    }
}
