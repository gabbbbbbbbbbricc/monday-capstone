package kg.ecla.monday;


/**
 * The start of the installed app. The .exe starts Monday from the class path, and there Java
 * refuses to start a class that extends Application directly ("JavaFX runtime components are
 * missing"). This plain class does not extend it, so Java starts it, and it starts MainApp.
 */
public final class Launcher {

    private Launcher() {
    }

    public static void main(String[] args) {
        MainApp.main(args); // also ends the program when Monday is closed
    }
}
