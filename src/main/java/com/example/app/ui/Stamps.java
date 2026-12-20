package com.example.app.ui;

import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.Image;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Ellipse;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.Shape;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.transform.Scale;

import java.util.List;
import java.util.function.BiFunction;

/**
 * Whales and sharks to put on a sketch, drawn in the chosen colour. Each one is a few shapes; a stamp is
 * made into a picture first, then it can be moved, resized and turned around like any picture.
 */
final class Stamps {

    record Stamp(String name, BiFunction<Color, Color, Node> draw) {
    }

    static final List<Stamp> ALL = List.of(
            new Stamp("Humpback", Stamps::humpback),
            new Stamp("Orca", Stamps::orca),
            new Stamp("Blue whale", Stamps::blueWhale),
            new Stamp("Sperm whale", Stamps::spermWhale),
            new Stamp("Beluga", Stamps::beluga),
            new Stamp("Narwhal", Stamps::narwhal),
            new Stamp("Baby whale", Stamps::baby),
            new Stamp("Whale tail", Stamps::tail),
            new Stamp("Shark", Stamps::shark),
            new Stamp("Hammerhead", Stamps::hammerhead),
            new Stamp("Whale shark", Stamps::whaleShark),
            new Stamp("Little shark", Stamps::littleShark));

    private Stamps() {
    }

    /** The stamp as a picture, about {@code width} pixels wide. */
    static Image image(Stamp stamp, Color color, double width) {
        Node drawing = stamp.draw().apply(color, detailFor(color));
        double scale = width / drawing.getBoundsInLocal().getWidth();
        Group group = new Group(drawing);
        drawing.getTransforms().add(new Scale(scale, scale));
        SnapshotParameters options = new SnapshotParameters();
        options.setFill(Color.TRANSPARENT);
        return group.snapshot(options, null);
    }

    /** Eyes and lines: light on a dark whale, dark on a light one. */
    private static Color detailFor(Color color) {
        return color.getBrightness() > 0.75 && color.getSaturation() < 0.5 ? Color.web("#12324a") : Color.web("#f4f8fa");
    }

    // ---------------------------------------------------------------------

    private static Node humpback(Color color, Color detail) {
        Whale whale = new Whale();
        whale.makeSolid(color, detail);
        return whale;
    }

    private static Node orca(Color color, Color detail) {
        Shape body = Shape.union(path("M196 58 C192 44 170 36 140 35 C110 34 80 38 55 48 C40 54 28 58 18 60 C12 52 6 46 0 44"
                + " C4 52 6 58 6 62 C6 66 4 72 0 80 C6 78 12 72 18 66 C30 70 45 76 60 80 C95 88 150 84 180 74"
                + " C190 70 196 64 196 58 Z"), path("M88 40 C94 22 99 10 104 0 C106 14 110 28 118 37 Z"));
        body = Shape.union(body, path("M128 80 C126 92 118 102 108 108 C122 104 134 94 140 80 Z"));
        fill(body, color);
        // The white patches are what makes an orca an orca.
        Ellipse eyePatch = new Ellipse(160, 50, 11, 4.5);
        eyePatch.setRotate(-12);
        eyePatch.setFill(detail);
        SVGPath belly = path("M70 80 C100 86 150 82 182 70 C160 72 120 74 70 80 Z");
        belly.setFill(detail);
        SVGPath saddle = path("M80 44 C92 40 108 40 122 42 C110 46 94 47 80 44 Z");
        saddle.setFill(detail.deriveColor(0, 1, 1, 0.45));
        return new Group(body, eyePatch, belly, saddle);
    }

    private static Node blueWhale(Color color, Color detail) {
        Shape body = Shape.union(path("M240 52 C238 44 226 40 205 40 L120 42 C80 44 50 50 30 56 C20 52 10 46 0 46"
                + " C4 54 6 58 6 62 C6 66 4 70 0 78 C10 76 20 70 30 66 C60 72 110 76 160 74 L210 70"
                + " C230 66 240 60 240 52 Z"), path("M58 51 C62 45 66 42 72 41 C70 45 70 48 72 50 Z"));
        body = Shape.union(body, path("M172 72 C170 80 162 87 154 90 C166 88 174 81 180 72 Z"));
        fill(body, color);
        Group whale = new Group(body, eye(214, 52, 1.8, detail), line("M238 58 C226 64 210 66 196 66", detail, 1.4));
        for (int i = 0; i < 3; i++) {
            whale.getChildren().add(line("M" + (232 - i * 4) + " " + (62 + i * 3) + " C212 " + (70 + i * 2) + " 190 "
                    + (72 + i * 2) + " 172 " + (72 + i), detail, 0.9));
        }
        return whale;
    }

    private static Node spermWhale(Color color, Color detail) {
        Shape body = Shape.union(path("M200 50 C200 30 190 22 160 22 L90 24 C60 26 40 36 22 50 C14 46 6 40 0 40"
                + " C4 48 6 54 4 60 C2 66 4 72 0 80 C8 78 16 70 22 62 C40 72 70 80 110 80 L170 78"
                + " C192 76 200 66 200 50 Z"), path("M64 29 C70 22 80 20 88 25 Z"));
        body = Shape.union(body, path("M140 78 C136 88 128 94 120 97 C132 96 142 90 148 78 Z"));
        fill(body, color);
        return new Group(body, eye(158, 46, 2, detail), line("M199 62 C186 68 168 70 150 68", detail, 1.6));
    }

    private static Node beluga(Color color, Color detail) {
        Shape body = Shape.union(path("M196 62 C198 44 186 32 168 32 C158 32 152 36 144 38 C110 36 70 40 45 52"
                + " C34 56 24 58 16 58 C10 50 4 46 0 46 C4 54 6 58 6 62 C6 66 4 70 0 78 C6 76 12 70 18 66"
                + " C40 74 80 82 120 80 C160 80 194 76 196 62 Z"),
                path("M128 78 C126 88 120 95 112 99 C124 97 132 90 136 78 Z"));
        fill(body, color);
        return new Group(body, eye(172, 52, 2.4, detail), line("M194 66 C188 69 180 68 176 64", detail, 1.6));
    }

    private static Node narwhal(Color color, Color detail) {
        Shape body = Shape.union(path("M196 62 C198 48 188 38 172 38 C160 38 150 40 140 42 C110 40 70 44 45 54"
                + " C34 58 24 60 16 60 C10 52 4 48 0 48 C4 56 6 60 6 64 C6 68 4 72 0 80 C6 78 12 72 18 68"
                + " C40 76 80 82 120 80 C160 80 194 76 196 62 Z"), path("M193 52 L272 41 L194 58 Z"));
        body = Shape.union(body, path("M130 78 C128 87 122 93 114 97 C126 95 134 89 138 78 Z"));
        fill(body, color);
        Group whale = new Group(body, eye(176, 54, 2.2, detail));
        double[][] spots = {{60, 62}, {78, 56}, {92, 66}, {108, 54}, {124, 64}, {142, 52}, {72, 70}, {150, 66}};
        for (double[] spot : spots) {
            Circle dot = new Circle(spot[0], spot[1], 2.2, detail.deriveColor(0, 1, 1, 0.55));
            whale.getChildren().add(dot);
        }
        return whale;
    }

    private static Node baby(Color color, Color detail) {
        Shape body = path("M30 70 C30 42 58 26 96 26 C134 26 162 44 162 72 C162 94 134 106 98 106 C70 106 50 100 38 92"
                + " C30 98 18 104 4 102 C12 94 16 88 18 82 C10 78 4 72 0 64 C12 64 22 66 30 70 Z");
        fill(body, color);
        Group whale = new Group(body);
        // A happy face and a little fountain.
        whale.getChildren().addAll(eye(130, 64, 4.2, detail), line("M120 80 C126 86 136 86 142 80", detail, 2.4));
        Circle cheek = new Circle(146, 74, 5, Color.web("#ff8fb1", 0.6));
        whale.getChildren().add(cheek);
        for (String drop : new String[] {"M100 0 C96 8 92 12 92 16 C92 21 96 24 100 24 C104 24 108 21 108 16 C108 12 104 8 100 0 Z",
                "M84 8 C81 13 79 16 79 19 C79 22 81 24 84 24 C87 24 89 22 89 19 C89 16 87 13 84 8 Z",
                "M116 8 C113 13 111 16 111 19 C111 22 113 24 116 24 C119 24 121 22 121 19 C121 16 119 13 116 8 Z"}) {
            SVGPath water = path(drop);
            water.setFill(Color.web("#7cc4f0"));
            water.setTranslateY(-6);
            whale.getChildren().add(water);
        }
        return whale;
    }

    private static Node tail(Color color, Color detail) {
        SVGPath tail = path("M128 88 C108 60 66 46 24 54 C40 92 76 116 110 124 C114 152 108 184 92 216 L164 216"
                + " C148 184 142 152 146 124 C180 116 216 92 232 54 C190 46 148 60 128 88 Z");
        fill(tail, color);
        return new Group(tail);
    }

    // ----- Sharks: unlike whales, their tail stands upright and the back fin is tall -----

    /** An upright, moon-shaped shark tail; the body joins it at (34, 57) and (36, 70). */
    private static final String SHARK_TAIL = " C50 55 40 56 34 57 C26 44 14 24 4 6 C14 32 22 50 28 63"
            + " C20 74 12 86 8 98 C20 88 30 78 36 70";

    private static Node shark(Color color, Color detail) {
        Shape body = path("M224 62 C218 50 198 44 170 42 C130 40 92 44 62 52" + SHARK_TAIL
                + " C60 76 100 84 150 82 C190 80 214 74 224 62 Z");
        body = Shape.union(body, path("M112 45 C116 30 118 16 122 2 C134 18 148 34 162 43 Z"));
        body = Shape.union(body, path("M176 78 C168 92 156 104 140 112 C160 108 176 96 188 77 Z"));
        body = Shape.union(body, path("M62 52 L56 41 L72 50 Z"));
        body = Shape.union(body, path("M74 79 L66 90 L84 81 Z"));
        fill(body, color);
        Group shark = new Group(body, eye(200, 56, 2.6, detail), line("M222 67 C214 72 204 73 196 70", detail, 1.4));
        for (int i = 0; i < 3; i++) {
            shark.getChildren().add(line("M" + (184 - i * 5) + " 58 C" + (181 - i * 5) + " 64 " + (181 - i * 5) + " 70 "
                    + (184 - i * 5) + " 74", detail, 1.2));
        }
        return shark;
    }

    /** Seen from above, because the hammer is what everyone knows. */
    private static Node hammerhead(Color color, Color detail) {
        Shape body = path("M204 60 C204 52 184 48 150 48 C110 48 70 54 40 57 C30 57 16 55 0 51 C10 58 10 62 0 69"
                + " C16 65 30 63 40 63 C70 66 110 72 150 72 C184 72 204 68 204 60 Z");
        body = Shape.union(body, path("M224 60 C224 42 220 24 210 12 C205 7 198 9 198 16 C200 30 198 44 190 54 L190 66"
                + " C198 76 200 90 198 104 C198 111 205 113 210 108 C220 96 224 78 224 60 Z"));
        body = Shape.union(body, path("M152 50 C142 36 126 26 108 22 C116 32 124 42 130 50 Z"));
        body = Shape.union(body, path("M152 70 C142 84 126 94 108 98 C116 88 124 78 130 70 Z"));
        body = Shape.union(body, path("M80 56 L64 46 L70 56 Z"));
        body = Shape.union(body, path("M80 64 L64 74 L70 64 Z"));
        fill(body, color);
        return new Group(body, eye(204, 15, 2.6, detail), eye(204, 105, 2.6, detail),
                line("M184 60 C150 60 110 60 60 60", detail.deriveColor(0, 1, 1, 0.35), 1.6));
    }

    private static Node whaleShark(Color color, Color detail) {
        Shape body = path("M240 58 C240 46 226 40 200 38 C150 36 100 40 66 48" + SHARK_TAIL
                + " C70 78 120 86 180 84 C220 82 240 72 240 58 Z");
        body = Shape.union(body, path("M116 42 C120 30 124 20 130 12 C140 22 150 32 160 40 Z"));
        body = Shape.union(body, path("M190 82 C182 94 170 104 154 110 C176 108 192 98 202 82 Z"));
        fill(body, color);
        Group shark = new Group(body, eye(222, 52, 2, detail), line("M240 63 C232 66 222 66 212 63", detail, 1.6));
        // The famous white spots and stripes.
        Color spot = detail.deriveColor(0, 1, 1, 0.7);
        for (int x = 60; x < 212; x += 14) {
            for (int y = 46; y < 76; y += 10) {
                double shift = (x / 14 % 2) * 5;
                if (y + shift < 74 && !(x > 196 && y > 60)) {
                    shark.getChildren().add(new Circle(x, y + shift, 1.6, spot));
                }
            }
        }
        shark.getChildren().add(line("M206 50 C160 52 110 54 64 58", spot, 1));
        return shark;
    }

    private static Node littleShark(Color color, Color detail) {
        Shape body = path("M40 70 C40 46 70 34 106 34 C140 34 166 50 166 72 C166 94 140 104 106 104 C80 104 60 98 48 90"
                + " C40 96 26 108 10 112 C16 98 20 88 22 80 C18 72 12 60 6 46 C22 50 34 58 40 70 Z");
        body = Shape.union(body, path("M84 37 C88 25 94 14 102 6 C106 18 114 28 126 36 Z"));
        body = Shape.union(body, path("M118 98 C114 106 106 112 96 115 C110 115 120 108 126 98 Z"));
        fill(body, color);
        Group shark = new Group(body, eye(140, 62, 4.2, detail), line("M128 80 C134 87 146 87 152 80", detail, 2.4));
        SVGPath teeth = path("M133 83.5 L135.5 88 L138 85.6 L140.5 88.6 L143 85.6 L145.5 88 L148 83.5 Z");
        teeth.setFill(Color.WHITE);
        shark.getChildren().addAll(teeth, new Circle(156, 74, 5, Color.web("#ff8fb1", 0.6)));
        for (int i = 0; i < 3; i++) {
            shark.getChildren().add(line("M" + (118 - i * 6) + " 62 C" + (115 - i * 6) + " 68 " + (115 - i * 6) + " 74 "
                    + (118 - i * 6) + " 78", detail, 1.8));
        }
        return shark;
    }

    // ---------------------------------------------------------------------

    private static SVGPath path(String content) {
        SVGPath path = new SVGPath();
        path.setContent(content);
        return path;
    }

    private static void fill(Shape shape, Color color) {
        shape.setFill(color);
        shape.setStroke(null);
    }

    private static Circle eye(double x, double y, double radius, Color color) {
        return new Circle(x, y, radius, color);
    }

    private static SVGPath line(String content, Color color, double width) {
        SVGPath line = path(content);
        line.setFill(null);
        line.setStroke(color);
        line.setStrokeWidth(width);
        line.setStrokeLineCap(StrokeLineCap.ROUND);
        return line;
    }
}
