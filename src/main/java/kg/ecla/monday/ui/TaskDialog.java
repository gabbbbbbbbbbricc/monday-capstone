package kg.ecla.monday.ui;

import javafx.collections.FXCollections;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import kg.ecla.monday.model.Sticker;
import kg.ecla.monday.model.TaskItem;
import kg.ecla.monday.model.TaskList;
import javafx.util.StringConverter;

import java.util.List;

/** The window to add or edit one task from the task table: its list, and the usual task form. */
final class TaskDialog {

    /** A task list and the sticker it is on. */
    record Place(Sticker sticker, TaskList list) {
    }

    private TaskDialog() {
    }

    /** Waits until the window is closed. Returns the chosen list, or null if it was cancelled. */
    static Place show(Window owner, String title, TaskItem task, List<Place> places, Place current) {
        Place[] chosen = {null};
        Stage stage = new Stage();
        stage.initOwner(owner);
        stage.initModality(Modality.WINDOW_MODAL);
        stage.setTitle(title);
        stage.getIcons().add(AppIcon.image());

        ComboBox<Place> listBox = new ComboBox<>(FXCollections.observableArrayList(places));
        listBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(Place place) {
                return place == null ? "" : place.list().getName();
            }

            @Override
            public Place fromString(String text) {
                return null; // only for boxes one can type in
            }
        });
        listBox.setValue(current);
        listBox.setMaxWidth(Double.MAX_VALUE);
        listBox.setDisable(task.isDone()); // the history remembers in which list it was finished

        TaskForm form = TaskForm.forEditing(task, () -> {
            chosen[0] = listBox.getValue();
            stage.close();
        }, stage::close);
        Label listLabel = new Label("List");
        listLabel.getStyleClass().add("card-muted");
        VBox root = new VBox(10, listLabel, listBox, form);
        root.setPrefWidth(400);
        root.getStyleClass().addAll("picture-window", "theme-lagoon");
        root.getStylesheets().add(TaskDialog.class.getResource("style.css").toExternalForm());
        Look.apply(root);
        stage.setScene(new Scene(root));
        Cursors.install(stage.getScene());
        form.onHeightChange(stage::sizeToScene);
        stage.setOnShown(event -> form.start());
        stage.showAndWait();
        return chosen[0];
    }
}
