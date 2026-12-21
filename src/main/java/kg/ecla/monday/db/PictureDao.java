package kg.ecla.monday.db;

import javafx.scene.image.Image;
import javafx.scene.image.PixelReader;
import kg.ecla.monday.model.AppData;
import kg.ecla.monday.model.PictureStore;
import kg.ecla.monday.model.Sticker;
import kg.ecla.monday.security.Crypto;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The pictures of notes and the sketches, encrypted, inside the database. So a backup is one file. */
class PictureDao implements PictureStore {

    private final Database database;
    private final long userId;
    private final Crypto crypto;
    /** The board redraws its cards often; this saves reading and decrypting the same picture again. */
    private final Map<String, Image> loaded = new HashMap<>();

    PictureDao(Database database, long userId, Crypto crypto) {
        this.database = database;
        this.userId = userId;
        this.crypto = crypto;
    }

    // ---------------------------------------------------------------------
    // Pictures of notes
    // ---------------------------------------------------------------------

    @Override
    public String add(Path file) throws IOException {
        String name = file.getFileName().toString().toLowerCase();
        return add(Files.readAllBytes(file), name.substring(name.lastIndexOf('.')));
    }

    @Override
    public String add(Image image) throws IOException {
        return add(png(image), ".png");
    }

    /** The text of a note points to the picture with this name (see NoteModel.PICTURE). */
    private String add(byte[] content, String extension) throws IOException {
        String name = "picture-" + AppData.newId() + extension;
        try (Connection connection = database.connect()) {
            save(connection, name, content);
        } catch (SQLException | GeneralSecurityException e) {
            throw new IOException("Could not store the picture", e);
        }
        return name;
    }

    @Override
    public void addAs(String name, Path file) throws IOException {
        try (Connection connection = database.connect()) {
            if (find(connection, name) == null) {
                save(connection, name, Files.readAllBytes(file));
            }
        } catch (SQLException | GeneralSecurityException e) {
            throw new IOException("Could not store the picture", e);
        }
    }

    @Override
    public Image load(String name, double maxWidth, double maxHeight) {
        String key = name + " " + maxWidth + " " + maxHeight;
        Image image = loaded.get(key);
        if (image == null) {
            try (Connection connection = database.connect()) {
                byte[] content = find(connection, name);
                if (content == null) {
                    return null;
                }
                image = new Image(new ByteArrayInputStream(content), maxWidth, maxHeight, true, true);
            } catch (SQLException | GeneralSecurityException e) {
                System.err.println("Could not read a picture: " + e.getMessage());
                return null;
            }
            if (maxWidth > 0 || maxHeight > 0) { // full-size pictures take a lot of memory and are rarely opened twice
                loaded.put(key, image);
            }
        }
        return image;
    }

    // ---------------------------------------------------------------------
    // Sketches
    // ---------------------------------------------------------------------

    void loadDrawings(Connection connection, List<Sticker> stickers) throws SQLException, GeneralSecurityException {
        for (Sticker sticker : stickers) {
            byte[] content = find(connection, drawingName(sticker));
            if (content != null) {
                sticker.setDrawing(new Image(new ByteArrayInputStream(content)));
                sticker.markDrawingSaved();
            }
        }
    }

    /** Writes the sketches that changed. The caller marks them as saved once everything went through. */
    void saveDrawings(Connection connection, List<Sticker> stickers)
            throws SQLException, GeneralSecurityException, IOException {
        for (Sticker sticker : stickers) {
            if (sticker.isDrawingUnsaved() && sticker.getDrawing() != null) {
                save(connection, drawingName(sticker), png(sticker.getDrawing()));
            }
        }
    }

    private static String drawingName(Sticker sticker) {
        return "drawing-" + sticker.getId();
    }

    // ---------------------------------------------------------------------
    // The table
    // ---------------------------------------------------------------------

    /**
     * Removes pictures that no sticker uses. Only called right after login: until then a deleted
     * note could still come back with "Undo", and it needs its pictures.
     */
    void deleteUnused(Connection connection, List<Sticker> stickers) throws SQLException {
        Set<String> unused = new HashSet<>();
        try (PreparedStatement query = connection.prepareStatement("SELECT name FROM pictures WHERE user_id = ?")) {
            query.setLong(1, userId);
            try (ResultSet row = query.executeQuery()) {
                while (row.next()) {
                    unused.add(row.getString("name"));
                }
            }
        }
        for (Sticker sticker : stickers) {
            unused.remove(drawingName(sticker));
            sticker.getPictures().forEach(unused::remove);
        }
        try (PreparedStatement delete = connection.prepareStatement("DELETE FROM pictures WHERE name = ?")) {
            for (String name : unused) {
                delete.setString(1, name);
                delete.executeUpdate();
            }
        }
    }

    private byte[] find(Connection connection, String name) throws SQLException, GeneralSecurityException {
        String sql = "SELECT content FROM pictures WHERE name = ? AND user_id = ?";
        try (PreparedStatement query = connection.prepareStatement(sql)) {
            query.setString(1, name);
            query.setLong(2, userId);
            try (ResultSet row = query.executeQuery()) {
                return row.next() ? crypto.decrypt(row.getBytes("content")) : null;
            }
        }
    }

    private void save(Connection connection, String name, byte[] content)
            throws SQLException, GeneralSecurityException {
        String sql = """
                INSERT INTO pictures (name, user_id, content) VALUES (?, ?, ?)
                ON CONFLICT (name) DO UPDATE SET content = excluded.content""";
        try (PreparedStatement write = connection.prepareStatement(sql)) {
            write.setString(1, name);
            write.setLong(2, userId);
            write.setBytes(3, crypto.encrypt(content));
            write.executeUpdate();
        }
    }

    /** JavaFX can read pictures but not write them, so the pixels go through ImageIO of the JDK. */
    private static byte[] png(Image image) throws IOException {
        int width = (int) image.getWidth();
        int height = (int) image.getHeight();
        if (width < 1 || height < 1) {
            throw new IOException("The picture is empty");
        }
        BufferedImage picture = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        PixelReader pixels = image.getPixelReader();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                picture.setRGB(x, y, pixels.getArgb(x, y));
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(picture, "png", out);
        return out.toByteArray();
    }
}
