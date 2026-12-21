package kg.ecla.monday;

import javafx.application.Application;

/**
 * The start of the installed app. The .exe starts Monday from the class path, and there Java
 * refuses to start a class that extends Application directly ("JavaFX runtime components are
 * missing"). This plain class does not extend it, so Java starts it, and it starts MainApp.
 */
public final class Launcher {

    private Launcher() {
    }

    public static void main(String[] args) {
        Application.launch(MainApp.class, args);
    }
}
