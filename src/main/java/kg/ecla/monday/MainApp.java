package kg.ecla.monday;

import kg.ecla.monday.model.AppData;
import kg.ecla.monday.storage.SingleInstance;
import kg.ecla.monday.storage.StickerStorage;
import kg.ecla.monday.ui.WindowManager;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.stage.Stage;

import java.io.IOException;

/**
 * Entry point of Monday.
 *
 * Project layout:
 *   model    the data: stickers, task lists, tasks, completion history, statistics
 *   storage  saving and loading that data (a .properties file plus PNG drawings)
 *   ui       the windows: the main board (board.fxml), the full sticker editor (sticker.fxml)
 *            and the compact desktop widget (WidgetWindow)
 */
public class MainApp extends Application {

    private AppData data;

    @Override
    public void start(Stage boardStage) throws IOException {
        if (!SingleInstance.claim()) {
            // The copy that is already running comes to the front instead.
            System.out.println("Monday is already running, so that one was brought to the front."
                    + " To try out changes, use Quit in it first.");
            Platform.exit();
            return;
        }
        data = StickerStorage.load();
        new WindowManager(data).start(boardStage, getParameters().getRaw().contains("--tray"));
    }

    /** JavaFX calls stop() once when the app exits normally. Save everything one last time. */
    @Override
    public void stop() {
        if (data != null) {
            StickerStorage.save(data);
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
