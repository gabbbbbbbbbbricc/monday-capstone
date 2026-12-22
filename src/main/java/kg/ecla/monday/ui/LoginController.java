package kg.ecla.monday.ui;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.util.Duration;
import kg.ecla.monday.security.AuthService;
import kg.ecla.monday.security.AuthService.AuthException;
import kg.ecla.monday.security.Session;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.function.Consumer;

/**
 * The login window, or "Create account" on the first start. Nothing else of Monday is loaded
 * until the login was right.
 */
public class LoginController {

    @FXML private StackPane root;
    @FXML private Label explanation;
    @FXML private TextField usernameField;
    @FXML private PasswordField passwordField;
    @FXML private PasswordField repeatField;
    @FXML private Label message;
    @FXML private Button submitButton;
    @FXML private Button switchButton;
    private boolean hasAccounts;

    private AuthService auth;
    private Consumer<Session> onLogin;
    private boolean creating;
    private Timeline countdown;

    /** Opens the window; onLogin runs after a right password, with the window still open. */
    public static Stage open(AuthService auth, Consumer<Session> onLogin) throws IOException, SQLException {
        FXMLLoader loader = new FXMLLoader(LoginController.class.getResource("login.fxml"));
        StackPane root = loader.load();
        Look.apply(root);
        LoginController controller = loader.getController();
        controller.init(auth, onLogin);

        Stage stage = new Stage();
        stage.setTitle("Monday");
        stage.getIcons().add(AppIcon.image());
        stage.setScene(new Scene(root, 620, Math.min(560, javafx.stage.Screen.getPrimary().getVisualBounds().getHeight() - 40)));
        Cursors.install(stage.getScene());
        stage.setMinWidth(420);
        stage.setMinHeight(480);
        stage.setOnCloseRequest(event -> Platform.exit());
        stage.setOnHidden(event -> controller.stop());
        stage.show();
        controller.usernameField.requestFocus();
        return stage;
    }

    private void init(AuthService auth, Consumer<Session> onLogin) throws SQLException {
        this.auth = auth;
        this.onLogin = onLogin;
        root.getChildren().add(0, new OceanBackground());
        creating = auth.needsAccount();
        hasAccounts = !creating;
        showMode();
        showLockout();
    }

    /** Log in, or make one more account: every account has its own tasks, notes, picture and settings. */
    @FXML
    private void onSwitch() {
        creating = !creating;
        passwordField.clear();
        repeatField.clear();
        showMode();
        usernameField.requestFocus();
    }

    private void showMode() {
        explanation.setText(creating
                ? (hasAccounts ? "A new account has its own tasks, notes and settings. " : "Create your account. ")
                        + "The password needs at least " + AuthService.MIN_PASSWORD_LENGTH
                        + " characters. Remember it well: nobody can recover it."
                : "Welcome back. Log in to see your tasks and notes.");
        submitButton.setText(creating ? "Create account" : "Log in");
        repeatField.setVisible(creating);
        repeatField.setManaged(creating);
        switchButton.setText(creating ? "I have an account: log in" : "New account");
        switchButton.setVisible(hasAccounts);
        switchButton.setManaged(hasAccounts);
        showMessage("");
    }

    @FXML
    private void onSubmit() {
        String username = usernameField.getText();
        char[] password = passwordField.getText().toCharArray();
        char[] repeated = repeatField.getText().toCharArray();
        // Hashing takes a moment on purpose, so it runs beside the window, not in it.
        Task<Session> work = new Task<>() {
            @Override
            protected Session call() throws Exception {
                try {
                    return creating ? auth.createAccount(username, password, repeated)
                            : auth.login(username, password);
                } finally {
                    Arrays.fill(password, ' ');
                    Arrays.fill(repeated, ' ');
                }
            }
        };
        work.setOnSucceeded(event -> {
            passwordField.clear();
            repeatField.clear();
            onLogin.accept(work.getValue());
        });
        work.setOnFailed(event -> {
            setBusy(false);
            refuse(work.getException());
        });
        showMessage("");
        setBusy(true);
        Thread thread = new Thread(work, "login");
        thread.setDaemon(true);
        thread.start();
    }

    private void refuse(Throwable problem) {
        if (problem instanceof AuthException) {
            showMessage(problem.getMessage());
        } else {
            System.err.println("Login problem: " + problem.getMessage());
            showMessage("Something went wrong with the database. Please try again.");
        }
        if (!creating) {
            passwordField.clear();
        }
        passwordField.requestFocus();
        showLockout();
    }

    /** After too many wrong tries, counts down the seconds until the button works again. */
    private void showLockout() {
        stop();
        if (updateLockout()) {
            countdown = new Timeline(new KeyFrame(Duration.millis(250), event -> {
                if (!updateLockout()) {
                    stop();
                    showMessage("");
                    passwordField.requestFocus();
                }
            }));
            countdown.setCycleCount(Timeline.INDEFINITE);
            countdown.play();
        }
    }

    private boolean updateLockout() {
        long seconds;
        try {
            seconds = auth.secondsLocked();
        } catch (SQLException e) {
            System.err.println("Could not read the lockout: " + e.getMessage());
            seconds = 0; // login() checks again and refuses by itself
        }
        setBusy(seconds > 0);
        if (seconds > 0) {
            showMessage("Too many wrong tries. Try again in " + seconds + " s.");
        }
        return seconds > 0;
    }

    private void setBusy(boolean busy) {
        submitButton.setDisable(busy);
        passwordField.setDisable(busy);
        repeatField.setDisable(busy);
        usernameField.setDisable(busy);
        switchButton.setDisable(busy);
    }

    private void showMessage(String text) {
        message.setText(text);
        message.setVisible(!text.isEmpty());
        message.setManaged(!text.isEmpty());
    }

    private void stop() {
        if (countdown != null) {
            countdown.stop();
            countdown = null;
        }
    }
}
