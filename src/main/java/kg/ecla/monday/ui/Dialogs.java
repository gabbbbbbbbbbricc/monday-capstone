package kg.ecla.monday.ui;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;

import java.util.List;
import java.util.function.Function;

/** Small questions in Monday's own look: "Are you sure?", "What name?", "Where to?". */
final class Dialogs {

    private Dialogs() {
    }

    /** Waits for the answer. Escape and Cancel mean no. */
    static boolean confirm(Window owner, String question, String explanation, String action) {
        boolean[] confirmed = {false};
        Stage stage = stage(owner, question);
        Button yes = new Button(action);
        yes.getStyleClass().add("danger-button");
        yes.setOnAction(event -> {
            confirmed[0] = true;
            stage.close();
        });
        show(stage, owner, question, explanation, List.of(), cancel(stage, "Cancel"), yes);
        return confirmed[0];
    }

    /** Like confirm(), but "no" is a choice of its own (such as "Keep") and nothing looks dangerous. */
    static boolean choose(Window owner, String question, String explanation, String no, String yes) {
        boolean[] chosen = {false};
        Stage stage = stage(owner, question);
        Button yesButton = new Button(yes);
        yesButton.setId("dialogOk");
        yesButton.getStyleClass().add("primary-button");
        yesButton.setOnAction(event -> {
            chosen[0] = true;
            stage.close();
        });
        show(stage, owner, question, explanation, List.of(), cancel(stage, no), yesButton);
        return chosen[0];
    }

    /**
     * Asks for a name. check returns a problem to show (the dialog then stays open) or null if
     * the name is fine. Returns the name, or null if cancelled.
     */
    static String ask(Window owner, String question, String explanation, String initial, String action,
                      Function<String, String> check) {
        String[] answer = {null};
        Stage stage = stage(owner, question);
        TextField field = new TextField(initial);
        field.setId("dialogField");
        Label problem = new Label();
        problem.setId("dialogProblem");
        problem.setWrapText(true);
        problem.getStyleClass().add("form-problem");
        problem.setManaged(false);
        Button ok = new Button(action);
        ok.setId("dialogOk");
        ok.getStyleClass().add("primary-button");
        ok.setDefaultButton(true);
        ok.setOnAction(event -> {
            String text = field.getText().strip();
            String trouble = check.apply(text);
            if (trouble == null) {
                answer[0] = text;
                stage.close();
            } else {
                problem.setText(trouble);
                problem.setManaged(true);
                stage.sizeToScene();
            }
        });
        show(stage, owner, question, explanation, List.of(field, problem), cancel(stage, "Cancel"), ok);
        return answer[0];
    }

    /** Just tells something; one button. */
    static void inform(Window owner, String title, String explanation, String action) {
        Stage stage = stage(owner, title);
        Button ok = new Button(action);
        ok.setId("dialogOk");
        ok.getStyleClass().add("primary-button");
        ok.setDefaultButton(true);
        ok.setOnAction(event -> stage.close());
        Button none = cancel(stage, "");
        none.setVisible(false);
        none.setManaged(false);
        show(stage, owner, title, explanation, List.of(), none, ok);
    }

    /** The version, what Monday is, where the data is kept, and the link to the code. */
    static void about(Window owner) {
        Stage stage = stage(owner, "About Monday");
        javafx.scene.image.ImageView icon = new javafx.scene.image.ImageView(AppIcon.image());
        icon.setFitWidth(52);
        icon.setFitHeight(52);
        Label name = new Label("Monday " + VERSION);
        name.setId("aboutVersion");
        name.getStyleClass().add("about-name");
        Label made = new Label("Java " + System.getProperty("java.version") + " · JavaFX "
                + System.getProperty("javafx.runtime.version", "25"));
        made.getStyleClass().add("card-muted");
        HBox top = new HBox(14, icon, new VBox(2, name, made));
        top.setAlignment(Pos.CENTER_LEFT);
        Label course = new Label("Capstone project for Java Programming Language, EC LA, Fall 2026.");
        course.setWrapText(true);
        course.getStyleClass().add("card-muted");
        Label folder = new Label("Your data stays on this computer, encrypted, in this folder:");
        Label path = new Label(kg.ecla.monday.storage.DataFolder.path().toString());
        path.setWrapText(true);
        path.getStyleClass().add("card-muted");
        path.setStyle("-fx-font-size: 11px;");
        folder.setWrapText(true);
        folder.getStyleClass().add("card-muted");
        javafx.scene.control.Hyperlink code = new javafx.scene.control.Hyperlink("The code on GitHub");
        code.setId("aboutLink");
        code.setOnAction(event -> Links.open(Links.GITHUB));
        Button ok = new Button("Close");
        ok.setId("dialogOk");
        ok.getStyleClass().add("primary-button");
        ok.setDefaultButton(true);
        ok.setOnAction(event -> stage.close());
        Button none = cancel(stage, "");
        none.setVisible(false);
        none.setManaged(false);
        show(stage, owner, "About Monday", "A calm planner for tasks, notes and sketches.",
                List.of(top, course, folder, path, code), none, ok);
    }

    /** The version of this build; the same as in pom.xml and the installer. */
    static final String VERSION = "1.0.0";

    /** Asks to pick one of the options. Returns it, or null if cancelled. */
    static <T> T pick(Window owner, String question, String explanation, List<T> options, String action) {
        List<T> chosen = new java.util.ArrayList<>();
        Stage stage = stage(owner, question);
        ComboBox<T> box = new ComboBox<>();
        box.setId("dialogChoice");
        box.getItems().setAll(options);
        box.getSelectionModel().selectFirst();
        box.setMaxWidth(Double.MAX_VALUE);
        Button ok = new Button(action);
        ok.setId("dialogOk");
        ok.getStyleClass().add("primary-button");
        ok.setOnAction(event -> {
            chosen.add(box.getValue());
            stage.close();
        });
        show(stage, owner, question, explanation, List.of(box), cancel(stage, "Cancel"), ok);
        return chosen.isEmpty() ? null : chosen.get(0);
    }

    // ---------------------------------------------------------------------

    private static Stage stage(Window owner, String question) {
        Stage stage = new Stage(StageStyle.TRANSPARENT);
        stage.initOwner(owner); // also keeps it in front of a pinned sticker
        stage.initModality(Modality.WINDOW_MODAL);
        stage.setTitle(question);
        return stage;
    }

    private static Button cancel(Stage stage, String text) {
        Button cancel = new Button(text);
        cancel.setId("dialogCancel");
        cancel.setCancelButton(true);
        cancel.setOnAction(event -> stage.close());
        return cancel;
    }

    private static void show(Stage stage, Window owner, String question, String explanation, List<Node> middle,
                             Button no, Button yes) {
        Label title = new Label(question);
        title.setWrapText(true);
        title.getStyleClass().add("reminder-title");
        Label text = new Label(explanation);
        text.setWrapText(true);
        text.getStyleClass().add("card-muted");
        HBox buttons = new HBox(8, no, yes);
        buttons.setAlignment(Pos.CENTER_RIGHT);

        VBox box = new VBox(12, title, text);
        box.getChildren().addAll(middle);
        box.getChildren().add(buttons);
        box.setPrefWidth(340);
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
            if (!middle.isEmpty()) {
                middle.get(0).requestFocus();
            }
        });
        stage.showAndWait();
    }
}
