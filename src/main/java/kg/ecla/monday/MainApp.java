package kg.ecla.monday;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.stage.Stage;
import javafx.util.Duration;
import kg.ecla.monday.db.AppStore;
import kg.ecla.monday.db.Database;
import kg.ecla.monday.db.UserDao;
import kg.ecla.monday.model.AppData;
import kg.ecla.monday.security.AuthService;
import kg.ecla.monday.security.Session;
import kg.ecla.monday.storage.SingleInstance;
import kg.ecla.monday.ui.LoginController;
import kg.ecla.monday.ui.WindowManager;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.sql.SQLException;
import java.time.Clock;

/**
 * Entry point of Monday: shows the login, and opens the app itself only after it.
 *
 * Project layout:
 *   model     the data: accounts, stickers, task lists, tasks, completion history, statistics
 *   db        the SQLite database: the only place with SQL
 *   security  password hashing, the login rules, and encryption
 *   storage   the data folder, shortcuts, and keeping Monday from running twice
 *   sync      the college calendar from Moodle
 *   ui        the windows: login (login.fxml), the main board (board.fxml), the full sticker
 *             editor (sticker.fxml) and the compact desktop widget (WidgetWindow)
 */
public class MainApp extends Application {

    private Database database;
    private AuthService auth;
    private Stage loginStage;
    /** All three are null while nobody is logged in. */
    private AppStore store;
    private AppData data;
    private WindowManager windows;

    @Override
    public void start(Stage unused) {
        if (!SingleInstance.claim()) {
            // The copy that is already running comes to the front instead.
            System.out.println("Monday is already running, so that one was brought to the front."
                    + " To try out changes, use Quit in it first.");
            Platform.exit();
            return;
        }
        kg.ecla.monday.ui.Links.use(getHostServices());
        try {
            database = Database.open();
            auth = new AuthService(new UserDao(database), Clock.systemUTC());
            showLogin();
        } catch (SQLException | IOException e) {
            stopWith("Monday could not open its database.", e);
            return;
        }
        Timeline showRequests = new Timeline(new KeyFrame(Duration.seconds(1), event -> {
            if (SingleInstance.wasAskedToShow()) {
                comeToFront();
            }
        }));
        showRequests.setCycleCount(Timeline.INDEFINITE);
        showRequests.play();
    }

    private void showLogin() throws IOException, SQLException {
        loginStage = LoginController.open(auth, this::openBoard);
    }

    /** Only called after a right password. */
    private void openBoard(Session session) {
        try {
            store = new AppStore(database, session);
            data = store.load();
            windows = new WindowManager(data, store);
            windows.setOnLogout(this::afterLogout);
            windows.start(new Stage(), false);
            loginStage.close();
            loginStage = null;
        } catch (SQLException | GeneralSecurityException e) {
            stopWith("Monday could not read your data.", e);
        } catch (IOException e) {
            stopWith("Monday could not open its main window.", e);
        }
    }

    /** WindowManager has saved everything. The key and the data are removed from memory here. */
    private void afterLogout() {
        store.close();
        store = null;
        data = null;
        windows = null;
        try {
            showLogin();
        } catch (IOException | SQLException e) {
            stopWith("Monday could not open the login.", e);
        }
    }

    private void comeToFront() {
        if (windows != null) {
            windows.showBoard();
        } else if (loginStage != null) {
            loginStage.setIconified(false);
            loginStage.toFront();
        }
    }

    private static void stopWith(String text, Exception problem) {
        System.err.println(text + " " + problem);
        new Alert(Alert.AlertType.ERROR, text + "\n" + problem.getMessage()).showAndWait();
        Platform.exit();
    }

    /** JavaFX calls stop() once when the app exits normally. Save everything one last time. */
    @Override
    public void stop() {
        if (data != null) {
            store.save(data);
        }
    }

    public static void main(String[] args) {
        launch(args);
        // Pictures are written with ImageIO, which can leave threads of the JDK's window toolkit running.
        // Everything is saved by now (stop() ran), so end the program for sure.
        System.exit(0);
    }
}
