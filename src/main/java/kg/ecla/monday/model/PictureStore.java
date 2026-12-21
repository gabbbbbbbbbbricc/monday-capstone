package kg.ecla.monday.model;

import javafx.scene.image.Image;

import java.io.IOException;
import java.nio.file.Path;

/** Where the pictures of notes are kept. The database implements it (PictureDao). */
public interface PictureStore {

    /** Adds a picture file and returns the name to find it by. */
    String add(Path file) throws IOException;

    /** Adds a picture, for example from the clipboard, and returns its name. */
    String add(Image image) throws IOException;

    /** Adds a picture under the name a note already uses. Does nothing if that name is taken. */
    void addAs(String name, Path file) throws IOException;

    /** The picture, made smaller to fit the given size (0 = full size), or null if it is gone. */
    Image load(String name, double maxWidth, double maxHeight);
}
