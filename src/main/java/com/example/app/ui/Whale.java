package com.example.app.ui;

import javafx.scene.Group;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.Shape;
import javafx.scene.shape.StrokeLineCap;

/** A distant humpback whale drawn as a silhouette: long knobbly flipper, throat grooves and broad flukes. */
class Whale extends Group {

    private static final String BODY = "M470 101 C468 94 460 89 450 86 C446 83 441 84 438 82 C434 79 429 80 426 77"
            + " C422 74 417 75 413 72 C404 67 396 62 388 61 C383 57 376 57 371 60 C340 50 300 45 262 49"
            + " C236 52 214 58 196 65 C190 60 182 56 173 55 C176 61 175 68 169 75 C140 86 112 99 84 112"
            + " C72 106 62 92 50 78 C38 65 20 58 2 60 C10 70 16 80 24 90 C32 101 42 110 54 118"
            + " C44 124 35 133 31 144 C27 155 27 166 32 178 C42 170 52 162 62 152 C72 143 80 135 90 130"
            + " C122 130 154 136 188 145 C226 157 268 169 312 172 C356 174 398 164 430 146 C452 133 468 118 470 101 Z";
    private static final String FLIPPER = "M338 146 C332 160 320 174 306 186 C300 188 298 193 292 195 C286 198 284 203 277 205"
            + " C271 207 268 212 261 214 C254 215 250 220 243 221 C232 224 220 226 208 225"
            + " C220 217 230 208 241 197 C256 182 272 166 292 150 C306 140 330 136 338 146 Z";
    private static final String[] GROOVES = {
            "M462 113 C440 126 412 131 384 131 C364 131 350 133 340 138",
            "M456 121 C434 135 408 141 380 141 C364 141 352 143 342 147",
            "M446 131 C424 145 398 151 372 151 C358 152 348 154 338 158",
            "M432 142 C408 155 384 161 358 161 C346 161 336 162 326 163",
            "M270 160 C256 157 240 152 224 147", "M286 152 C268 150 250 145 232 139"};
    private static final String MOUTH = "M469 103 C448 112 424 114 402 111 C392 110 384 113 378 120";

    private final Shape body;

    Whale() {
        body = Shape.union(svg(BODY), svg(FLIPPER));
        SVGPath eye = svg("M373 108 a3.6 3 0 1 0 7.2 0 a3.6 3 0 1 0 -7.2 0");
        getChildren().addAll(body, eye, line(MOUTH, 2.2), line("M338 146 C322 137 304 141 292 150", 1.8));
        for (String groove : GROOVES) {
            getChildren().add(line(groove, 1.5));
        }
        // Far away: smaller, and softened by all the water in between.
        setScaleX(0.74);
        setScaleY(0.74);
        setEffect(new GaussianBlur(6));
        setCache(true); // blur it once, not on every frame of the waves
    }

    /** @param detail the colour of the eye, mouth and grooves; normally that of the water behind */
    void setColors(Color fill, Color detail, double strength) {
        for (var node : getChildren()) {
            Shape shape = (Shape) node;
            if (shape == body) {
                // Light comes from above; towards the belly and the tail it dissolves in the water.
                shape.setFill(new LinearGradient(0.75, 0, 0.35, 1, true, CycleMethod.NO_CYCLE,
                        new Stop(0, fill), new Stop(1, fill.deriveColor(0, 1, 1, 0.45))));
            } else if (shape.getStrokeWidth() > 1) {
                shape.setStroke(detail);
            } else {
                shape.setFill(detail);
            }
        }
        setOpacity(strength);
    }

    /** For a stamp on a sketch: near, sharp and in one solid colour. */
    void makeSolid(Color fill, Color detail) {
        setScaleX(1);
        setScaleY(1);
        setEffect(null);
        setCache(false);
        setColors(fill, detail, 1);
        body.setFill(fill);
    }

    private static SVGPath svg(String content) {
        SVGPath path = new SVGPath();
        path.setContent(content);
        return path;
    }

    private static SVGPath line(String content, double width) {
        SVGPath path = svg(content);
        path.setFill(null);
        path.setStrokeWidth(width);
        path.setStrokeLineCap(StrokeLineCap.ROUND);
        return path;
    }
}
