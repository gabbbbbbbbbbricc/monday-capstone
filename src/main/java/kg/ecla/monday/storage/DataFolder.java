package kg.ecla.monday.storage;

import java.nio.file.Path;

/** Where Monday keeps its files: in the user's home, because an installed program folder is read-only. */
public final class DataFolder {

    private static final Path PATH = Path.of(
            System.getProperty("monday.data", System.getProperty("user.home") + "/.monday-capstone"));

    private DataFolder() {
    }

    public static Path path() {
        return PATH;
    }
}
