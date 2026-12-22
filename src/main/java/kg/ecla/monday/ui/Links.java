package kg.ecla.monday.ui;

import javafx.application.HostServices;

/** Opens web pages in the usual browser. MainApp hands over the JavaFX host services at the start. */
public final class Links {

    public static final String GITHUB = "https://github.com/gabbbbbbbbbbricc/monday-capstone";

    private static HostServices hosts;

    private Links() {
    }

    public static void use(HostServices hostServices) {
        hosts = hostServices;
    }

    static void open(String url) {
        if (hosts != null) {
            hosts.showDocument(url);
        }
    }
}
