package kg.ecla.monday.ui;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;
import javafx.util.Duration;
import kg.ecla.monday.model.AppData;

import java.time.Instant;

/**
 * The Focus page: a timer of its own, not tied to a task. You choose how long to focus and how
 * long to rest; it counts down, rings softly, and goes on with the break, then with the next
 * round, until it is stopped. It keeps running while other pages are open.
 */
class FocusView extends VBox {

    private static final double RING = 120; // radius of the ring around the time

    private final AppData data;
    private final WindowManager windows;
    private final Timeline clock = new Timeline(new KeyFrame(Duration.millis(250), event -> tick()));

    private final TextField what = new TextField();
    private final Label phaseLabel = new Label();
    private final Label timeLabel = new Label();
    private final Arc progress = new Arc(0, 0, RING, RING, 90, 0);
    private final Label doneToday = new Label();
    private final Button startButton = new Button();
    private final Button stopButton = new Button("Stop");
    private final Button skipButton = new Button("Skip");
    private final Spinner<Integer> focusLength;
    private final Spinner<Integer> restLength;

    private boolean running;
    private boolean working = true;
    /** When the current phase ends; comparing with the clock keeps it exact, even after sleep mode. */
    private Instant end;
    private java.time.Duration phaseLength;
    /** The time left when paused, or null while it runs. */
    private java.time.Duration paused;
    private int roundsToday;
    private long minutesToday;

    FocusView(AppData data, WindowManager windows) {
        super(22);
        this.data = data;
        this.windows = windows;
        getStyleClass().addAll("page", "focus-page");
        setAlignment(Pos.TOP_CENTER);
        setMaxWidth(560);

        what.setId("focusWhat");
        what.setPromptText("What are you working on? (you can leave this empty)");
        what.setMaxWidth(420);

        focusLength = minutes("focusLength", AppData.MAX_FOCUS_MINUTES, data.getFocusMinutes());
        restLength = minutes("restLength", AppData.MAX_REST_MINUTES, data.getRestMinutes());
        focusLength.valueProperty().addListener((obs, old, value) -> lengthChanged());
        restLength.valueProperty().addListener((obs, old, value) -> lengthChanged());

        startButton.setId("focusStart");
        startButton.getStyleClass().add("primary-button");
        startButton.setOnAction(event -> startOrPause());
        stopButton.setId("focusStop");
        stopButton.getStyleClass().add("soft-button");
        stopButton.setOnAction(event -> stop());
        skipButton.setId("focusSkip");
        skipButton.getStyleClass().add("soft-button");
        skipButton.setOnAction(event -> nextPhase(false));
        HBox buttons = new HBox(8, startButton, skipButton, stopButton);
        buttons.setAlignment(Pos.CENTER);

        doneToday.setId("focusToday");
        doneToday.getStyleClass().add("page-subtitle");
        clock.setCycleCount(Timeline.INDEFINITE);
        getChildren().addAll(what, ring(), buttons, lengths(), doneToday);
        stop();
    }

    // ---------------------------------------------------------------------
    // Building the page
    // ---------------------------------------------------------------------

    private StackPane ring() {
        Circle track = new Circle(RING);
        track.getStyleClass().add("focus-track");
        progress.setType(ArcType.OPEN);
        progress.getStyleClass().add("focus-progress");
        timeLabel.setId("focusTime");
        timeLabel.getStyleClass().add("focus-big-time");
        phaseLabel.setId("focusPhase");
        phaseLabel.getStyleClass().add("page-subtitle");
        VBox text = new VBox(2, timeLabel, phaseLabel);
        text.setAlignment(Pos.CENTER);
        // A Group keeps the arc on the circle: both share the centre (0, 0). In the StackPane alone,
        // a short arc was centred by its own small size and drawn inside the ring.
        StackPane ring = new StackPane(new Group(track, progress), text);
        ring.setMinSize(2 * RING + 20, 2 * RING + 20);
        return ring;
    }

    private HBox lengths() {
        HBox row = new HBox(14, labelled("Focus", focusLength), labelled("Break", restLength));
        row.setAlignment(Pos.CENTER);
        return row;
    }

    private static HBox labelled(String text, Spinner<Integer> spinner) {
        Label label = new Label(text);
        label.getStyleClass().add("card-muted");
        Label unit = new Label("min");
        unit.getStyleClass().add("card-muted");
        HBox box = new HBox(8, label, spinner, unit);
        box.setAlignment(Pos.CENTER);
        return box;
    }

    /** A number field with arrows. Typing something that is no number puts the old value back. */
    private static Spinner<Integer> minutes(String id, int max, int value) {
        Spinner<Integer> spinner = new Spinner<>(1, max, value);
        spinner.setId(id);
        spinner.setEditable(true);
        spinner.setPrefWidth(90);
        spinner.getEditor().focusedProperty().addListener((obs, was, focused) -> {
            if (!focused) {
                commit(spinner);
            }
        });
        spinner.getEditor().setOnAction(event -> commit(spinner));
        return spinner;
    }

    private static void commit(Spinner<Integer> spinner) {
        try {
            int typed = Integer.parseInt(spinner.getEditor().getText().strip());
            spinner.getValueFactory().setValue(typed); // the factory keeps it between 1 and max
        } catch (NumberFormatException e) {
            // not a number
        }
        spinner.getEditor().setText(String.valueOf(spinner.getValue()));
    }

    // ---------------------------------------------------------------------
    // The timer
    // ---------------------------------------------------------------------

    private void lengthChanged() {
        data.setFocusMinutes(focusLength.getValue());
        data.setRestMinutes(restLength.getValue());
        if (!running) {
            showIdle();
        }
    }

    private void startOrPause() {
        if (!running) {
            running = true;
            startPhase(true);
        } else if (paused == null) {
            paused = java.time.Duration.between(Instant.now(), end);
            clock.pause();
            startButton.setText("Continue");
        } else {
            end = Instant.now().plus(paused);
            paused = null;
            clock.play();
            startButton.setText("Pause");
        }
    }

    private void startPhase(boolean work) {
        working = work;
        paused = null;
        phaseLength = java.time.Duration.ofMinutes(work ? data.getFocusMinutes() : data.getRestMinutes());
        end = Instant.now().plus(phaseLength);
        String task = what.getText().strip();
        phaseLabel.setText(work ? (task.isEmpty() ? "Focus" : task) : "Break");
        startButton.setText("Pause");
        skipButton.setDisable(false);
        stopButton.setDisable(false);
        clock.play();
        tick();
    }

    /** At the end of a phase, or with Skip: counts a finished focus round, then goes on. */
    private void nextPhase(boolean finished) {
        if (working && finished) {
            roundsToday++;
            minutesToday += phaseLength.toMinutes();
            showToday();
        }
        boolean wasWorking = working;
        startPhase(!working);
        if (finished) {
            windows.notify(wasWorking ? "Time to come up for air" : "Back to the deep",
                    wasWorking ? "Focus done. Rest for " + data.getRestMinutes() + " min."
                            : "The break is over. " + data.getFocusMinutes() + " min of focus.");
        }
    }

    /** Also called at logout, so nothing keeps counting. */
    void stop() {
        clock.stop();
        running = false;
        paused = null;
        working = true;
        startButton.setText("Start");
        skipButton.setDisable(true);
        stopButton.setDisable(true);
        showIdle();
        showToday();
    }

    private void showIdle() {
        timeLabel.setText(String.format("%02d:00", data.getFocusMinutes()));
        phaseLabel.setText("Ready when you are");
        progress.setLength(0);
    }

    private void tick() {
        long millisLeft = java.time.Duration.between(Instant.now(), end).toMillis();
        if (millisLeft <= 0) {
            nextPhase(true);
            return;
        }
        long seconds = (millisLeft + 999) / 1000;
        timeLabel.setText(String.format("%02d:%02d", seconds / 60, seconds % 60));
        double done = 1 - (double) millisLeft / phaseLength.toMillis();
        progress.setLength(-360 * done); // clockwise from the top
        progress.getStyleClass().setAll("focus-progress", working ? "working" : "resting");
    }

    private void showToday() {
        doneToday.setText(roundsToday == 0 ? "Each finished focus round is counted here."
                : "Today: " + roundsToday + (roundsToday == 1 ? " round, " : " rounds, ") + minutesToday + " min of focus");
    }

    /** For the board's subtitle. */
    String summary() {
        return running ? (working ? "Focusing" : "On a break") : "One thing at a time";
    }
}
