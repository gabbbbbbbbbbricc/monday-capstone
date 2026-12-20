module kg.ecla.monday {
    // "transitive" also re-exports javafx.graphics (Stage, Scene, ...) to users of this module.
    requires transitive javafx.controls;
    requires javafx.fxml;
    // The rich text editor of notes (bold, italic, lists). Official, but still an "incubator" module.
    requires jfx.incubator.richtext;
    // Part of the JDK itself (not an extra library): ImageIO writes the drawings as PNG files.
    requires java.desktop;
    // Also part of the JDK: downloads the college calendar.
    requires java.net.http;
    // JDBC, and the SQLite driver behind it.
    requires java.sql;
    requires org.xerial.sqlitejdbc;

    // FXML needs reflective access to the @FXML fields and methods of the ui controllers.
    opens kg.ecla.monday.ui to javafx.fxml;
    // JavaFX needs to reach MainApp to start the app.
    exports kg.ecla.monday;
}
