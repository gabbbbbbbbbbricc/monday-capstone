package kg.ecla.monday.ui;

import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

/**
 * The account picture: any picture is cut to a square and made small (128 px), then kept as PNG
 * text (Base64) in the user's settings, which are stored encrypted. Without a picture the first
 * letter of the name is shown in a coloured circle.
 */
final class Avatar {

    static final int SIZE = 128;

    private Avatar() {
    }

    /** Reads a picture file and returns the small square picture as text. */
    static String fromFile(Path file) throws IOException {
        Image image;
        try (var in = Files.newInputStream(file)) {
            image = new Image(in);
        }
        if (image.isError() || image.getWidth() < 1) {
            throw new IOException("This file is not a picture Monday can read.");
        }
        double side = Math.min(image.getWidth(), image.getHeight());
        ImageView view = new ImageView(image);
        view.setViewport(new Rectangle2D((image.getWidth() - side) / 2, (image.getHeight() - side) / 2, side, side));
        view.setFitWidth(SIZE);
        view.setFitHeight(SIZE);
        view.setSmooth(true);
        SnapshotParameters parameters = new SnapshotParameters();
        parameters.setFill(Color.TRANSPARENT);
        WritableImage small = view.snapshot(parameters, new WritableImage(SIZE, SIZE));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        BufferedImage picture = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                picture.setRGB(x, y, small.getPixelReader().getArgb(x, y));
            }
        }
        ImageIO.write(picture, "png", out);
        return Base64.getEncoder().encodeToString(out.toByteArray());
    }

    /** A round picture of this size, or the first letter of the name. */
    static Node of(String avatar, String name, double size) {
        Circle clip = new Circle(size / 2, size / 2, size / 2);
        if (avatar != null && !avatar.isEmpty()) {
            try {
                Image image = new Image(new ByteArrayInputStream(Base64.getDecoder().decode(avatar)));
                if (!image.isError()) {
                    ImageView view = new ImageView(image);
                    view.setFitWidth(size);
                    view.setFitHeight(size);
                    view.setSmooth(true);
                    view.setClip(clip);
                    view.getStyleClass().add("avatar");
                    return view;
                }
            } catch (IllegalArgumentException e) {
                // a damaged setting: show the letter instead
            }
        }
        Label letter = new Label(name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase());
        letter.getStyleClass().add("avatar-letter");
        letter.setStyle("-fx-font-size: " + Math.round(size * 0.45) + "px;");
        StackPane circle = new StackPane(letter);
        circle.getStyleClass().add("avatar-circle");
        circle.setMinSize(size, size);
        circle.setMaxSize(size, size);
        circle.setClip(clip);
        return circle;
    }
}
