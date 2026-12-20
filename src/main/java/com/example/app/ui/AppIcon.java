package com.example.app.ui;

import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;

/** Monday's icon, drawn in code: a whale's tail going down into the sea. */
public final class AppIcon {

    private static Image image;

    private AppIcon() {
    }

    /** For window title bars and the taskbar. */
    static Image image() {
        if (image == null) {
            BufferedImage picture = draw(64);
            WritableImage copy = new WritableImage(64, 64);
            for (int y = 0; y < 64; y++) {
                for (int x = 0; x < 64; x++) {
                    copy.getPixelWriter().setArgb(x, y, picture.getRGB(x, y));
                }
            }
            image = copy;
        }
        return image;
    }

    public static BufferedImage draw(int size) {
        BufferedImage picture = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D pen = picture.createGraphics();
        pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        pen.scale(size / 256.0, size / 256.0); // everything below is drawn on a 256 x 256 grid
        RoundRectangle2D tile = new RoundRectangle2D.Double(0, 0, 256, 256, 64, 64);
        pen.setPaint(new GradientPaint(0, 0, new Color(0x1b4d69), 0, 256, new Color(0x04141f)));
        pen.fill(tile);
        pen.setClip(tile);

        Path2D tail = new Path2D.Double();
        tail.moveTo(128, 88);
        tail.curveTo(108, 60, 66, 46, 24, 54);
        tail.curveTo(40, 92, 76, 116, 110, 124);
        tail.curveTo(114, 152, 108, 184, 92, 216);
        tail.lineTo(164, 216);
        tail.curveTo(148, 184, 142, 152, 146, 124);
        tail.curveTo(180, 116, 216, 92, 232, 54);
        tail.curveTo(190, 46, 148, 60, 128, 88);
        pen.setPaint(new Color(0xeaf2f5));
        pen.fill(tail);

        Path2D wave = new Path2D.Double();
        wave.moveTo(0, 190);
        wave.curveTo(44, 164, 84, 164, 128, 186);
        wave.curveTo(172, 208, 212, 208, 256, 182);
        wave.lineTo(256, 256);
        wave.lineTo(0, 256);
        pen.setPaint(new Color(0x7cc4f0));
        pen.fill(wave);
        pen.dispose();
        return picture;
    }
}
