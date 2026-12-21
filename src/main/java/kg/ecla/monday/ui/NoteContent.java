package kg.ecla.monday.ui;

import kg.ecla.monday.model.AppData;
import kg.ecla.monday.model.Sticker;
import kg.ecla.monday.model.PictureStore;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.util.Duration;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.beans.binding.Bindings;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Button;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.stage.FileChooser;
import jfx.incubator.scene.control.richtext.RichTextArea;
import jfx.incubator.scene.control.richtext.SelectionSegment;
import jfx.incubator.scene.control.richtext.TextPos;
import jfx.incubator.scene.control.richtext.model.StyleAttribute;
import jfx.incubator.scene.control.richtext.model.StyleAttributeMap;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Note sticker body:
 *   [Title] [Subtitle] [Text]   [B] [I] [U] [S]
 *   [•] [–] [1.]   [A colour]   [Picture]
 *   [A-] [A+] [Size]
 *   pinned pictures, if any: they stay in view and get smaller when the text is scrolled down
 *   the note (JavaFX's RichTextArea: every piece of text can have its own style); pictures
 *   can stand between its lines
 *
 * Also understood while typing: "- ", "* " and "1. " at the start of a line begin a list,
 * Ctrl+B / Ctrl+I / Ctrl+U, and pasting a picture with Ctrl+V.
 */
public class NoteContent extends StickerContent {

    private final PictureStore pictures;

    private enum Kind {
        TITLE(1.6), SUBTITLE(1.25), TEXT(1.0);

        final double scale;

        Kind(double scale) {
            this.scale = scale;
        }
    }

    static final String BULLET = "•";
    static final String DASH = "–";
    /** How far list items are indented, so the bullet has room. */
    private static final double LIST_INDENT = 18;

    /** {name, colour}; they read well on both dark and light notes. */
    private static final String[][] TEXT_COLORS = {
            {"Coral", "#ff7f6e"}, {"Orange", "#ffa45c"}, {"Sun", "#e8c547"}, {"Kelp", "#6cc070"},
            {"Lagoon", "#3fb8a8"}, {"Sky", "#4ea3e8"}, {"Jellyfish", "#a98bff"}, {"Reef", "#ff8fb1"},
    };

    private final Map<String, Image> pictureCache = new HashMap<>();
    private final RichTextArea area = new RichTextArea(new NoteModel(this::pictureLine));
    private final HBox pictureStrip = new HBox(6);
    private final ScrollPane pictureScroller = new ScrollPane(pictureStrip);
    private final ToggleButton[] kindButtons = new ToggleButton[Kind.values().length];
    private final ToggleButton boldButton = format("B", "Bold (Ctrl+B)", StyleAttributeMap.BOLD);
    private final ToggleButton italicButton = format("I", "Italic (Ctrl+I)", StyleAttributeMap.ITALIC);
    private final ToggleButton underlineButton = format("U", "Underline (Ctrl+U)", StyleAttributeMap.UNDERLINE);
    private final ToggleButton strikeButton = format("S", "Cross out", StyleAttributeMap.STRIKE_THROUGH);
    private final ToggleButton bulletButton = list(BULLET, "List with dots");
    private final ToggleButton dashButton = list(DASH, "List with dashes");
    private final ToggleButton numberButton = list("1.", "Numbered list");

    /** The style for the next typed letter, after a style was chosen with nothing selected. */
    private StyleAttributeMap pending;
    private TextPos pendingAt;
    /** The text size the headings were made for; they grow and shrink with it. */
    private double base;
    private final PauseTransition storeDelay = new PauseTransition(Duration.millis(150));
    /** Text sizes offered for the selection, in pixels. */
    private static final double[] SIZES = {10, 12, 14, 16, 18, 20, 24, 28, 32, 40, 48};
    /** Height of the pinned pictures: full while the text is at its top, small when scrolled. */
    private static final double PINNED_BIG = 120;
    private static final double PINNED_SMALL = 52;
    private boolean pinnedSmall;
    private final boolean compact;

    public NoteContent(Sticker sticker, AppData data, PictureStore pictures) {
        this(sticker, data, pictures, false);
    }

    /**
     * @param compact for widgets and pinned notes: the format buttons start folded away, and
     *                opening them there doesn't change how the full note window looks
     */
    public NoteContent(Sticker sticker, AppData data, PictureStore pictures, boolean compact) {
        super(sticker, data);
        this.pictures = pictures;
        this.compact = compact;
        if (compact) {
            getStyleClass().add("compact-note");
        }
        setSpacing(8);
        base = sticker.getTextSize().getPixels();

        HBox kinds = new HBox(4);
        for (Kind kind : Kind.values()) {
            String name = kind.name().charAt(0) + kind.name().substring(1).toLowerCase();
            ToggleButton button = tool(name, null);
            button.setOnAction(event -> setKind(kind));
            kindButtons[kind.ordinal()] = button;
            kinds.getChildren().add(button);
        }
        boldButton.setStyle("-fx-font-weight: bold;");
        italicButton.setStyle("-fx-font-style: italic;");
        underlineButton.setUnderline(true);
        HBox firstRow = new HBox(10, kinds, new HBox(3, boldButton, italicButton, underlineButton, strikeButton));
        Button pictureButton = new Button("Picture");
        pictureButton.getStyleClass().addAll("soft-button", "small-button");
        pictureButton.setFocusTraversable(false);
        Icons.add(pictureButton, "icon-picture");
        pictureButton.setOnAction(event -> choosePicture());
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Button smaller = sizeButton("A\u2212", "Smaller text (Ctrl+[)", -1);
        Button bigger = sizeButton("A+", "Bigger text (Ctrl+])", 1);
        HBox secondRow = new HBox(10, new HBox(3, bulletButton, dashButton, numberButton), colorMenu(),
                new HBox(3, smaller, bigger, sizeMenu()));
        secondRow.setAlignment(Pos.CENTER_LEFT);
        // The format buttons can be folded away; typing "* ", "- " or "1. " still makes lists.
        VBox toolbar = new VBox(8, firstRow, secondRow);
        toolbar.getStyleClass().add("note-toolbar");
        ToggleButton formatButton = new ToggleButton();
        formatButton.getStyleClass().addAll("soft-button", "small-button", "format-toggle");
        formatButton.setFocusTraversable(false);
        formatButton.setTooltip(new Tooltip("Show or hide the format buttons"));
        formatButton.selectedProperty().addListener((obs, old, shown) -> {
            toolbar.setVisible(shown);
            toolbar.setManaged(shown);
            formatButton.setText(shown ? "Format \u25B4" : "Format \u25BE");
            if (!compact) {
                data.setNoteToolbarShown(shown);
            }
        });
        formatButton.setSelected(!compact && data.isNoteToolbarShown());
        formatButton.setText(formatButton.isSelected() ? "Format \u25B4" : "Format \u25BE");
        toolbar.setVisible(formatButton.isSelected());
        toolbar.setManaged(formatButton.isSelected());
        HBox topRow = new HBox(10, formatButton, spacer, pictureButton);
        topRow.setAlignment(Pos.CENTER_LEFT);

        area.getStyleClass().add("note-editor");
        area.setWrapText(true);
        area.setHighlightCurrentParagraph(false);
        VBox.setVgrow(area, Priority.ALWAYS);
        load();
        applyFontStyle();

        pictureScroller.getStyleClass().add("picture-strip");
        pictureScroller.setFitToHeight(true);
        pictureScroller.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        showPictures();

        getChildren().addAll(topRow, toolbar, pictureScroller, area);
        watchScrolling();

        area.getModel().addListener(change -> {
            if (change.isEdit()) {
                Platform.runLater(() -> {
                    tidyPictureLines();
                    renumber();
                });
            }
            scheduleStore();
        });
        area.caretPositionProperty().addListener((obs, old, caret) -> {
            if (pending != null && (caret == null || pendingAt == null || !caret.isSameInsertionIndex(pendingAt))) {
                pending = null;
            }
            showState();
        });
        area.addEventFilter(KeyEvent.KEY_TYPED, this::onTyped);
        storeDelay.setOnFinished(event -> store());
        // Save at once when the note is closed, so nothing typed in the last moment is lost.
        sceneProperty().addListener((obs, old, scene) -> {
            if (scene == null && storeDelay.getStatus() == javafx.animation.Animation.Status.RUNNING) {
                storeDelay.stop();
                store();
            }
        });
        area.addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);
        setOnDragOver(event -> {
            if (event.getDragboard().hasFiles()) {
                event.acceptTransferModes(TransferMode.COPY);
            }
            event.consume();
        });
        setOnDragDropped(event -> {
            boolean added = false;
            if (event.getDragboard().hasFiles()) {
                for (File file : event.getDragboard().getFiles()) {
                    added |= addPicture(file.toPath());
                }
            }
            event.setDropCompleted(added);
            event.consume();
        });
        if (!compact) { // a widget must not take the keyboard away from other programs when it appears
            Platform.runLater(() -> {
                area.requestFocus();
                area.select(area.getDocumentEnd());
            });
        }
    }

    // ---------------------------------------------------------------------
    // Loading and saving
    // ---------------------------------------------------------------------

    private void load() {
        if (!sticker.getNoteRich().isBlank()) {
            try {
                area.read(new ByteArrayInputStream(sticker.getNoteRich().getBytes(StandardCharsets.UTF_8)));
                addLostPictures();
                area.clearUndoRedo();
                return;
            } catch (IOException | RuntimeException e) {
                System.err.println("Could not read the formatted note, using its plain text: " + e.getMessage());
            }
        }
        // Notes from before the editor had formatting: "# " titles, "## " subtitles, list lines.
        List<String> lines = sticker.getNoteText().lines().toList();
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            Kind kind = line.startsWith("# ") ? Kind.TITLE : line.startsWith("## ") ? Kind.SUBTITLE : Kind.TEXT;
            String text = kind == Kind.TITLE ? line.substring(2) : kind == Kind.SUBTITLE ? line.substring(3) : line;
            String bullet = null;
            for (String marker : List.of(BULLET + " ", DASH + " ", "- ")) {
                if (kind == Kind.TEXT && line.startsWith(marker)) {
                    bullet = marker.startsWith("-") ? DASH : marker.strip();
                    text = line.substring(marker.length());
                }
            }
            if (kind == Kind.TEXT && line.matches("\\d+\\. .*")) {
                bullet = line.substring(0, line.indexOf(' '));
                text = line.substring(line.indexOf(' ') + 1);
            }
            area.appendText(text + (i < lines.size() - 1 ? "\n" : ""), kindStyle(kind));
            if (bullet != null) {
                area.applyStyle(TextPos.ofLeading(i, 0), area.getParagraphEnd(i), listStyle(bullet));
            }
        }
        addLostPictures();
        area.clearUndoRedo();
    }

    /** Pictures from before they could stand in the text go to its end, each on its own line. */
    private void addLostPictures() {
        Set<String> inText = picturesInText();
        for (String picture : sticker.getPictures()) {
            if (!inText.contains(picture) && !sticker.getPinnedPictures().contains(picture)) {
                boolean empty = area.getParagraphCount() == 1 && area.getPlainText(0).isEmpty();
                area.appendText((empty ? "" : "\n") + NoteModel.line(picture), StyleAttributeMap.EMPTY);
            }
        }
    }

    /** Saves once after a burst of changes, not after each one. */
    private void scheduleStore() {
        storeDelay.playFromStart();
    }

    private void store() {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ((NoteModel) area.getModel()).write(area, out);
            String rich = out.toString(StandardCharsets.UTF_8);
            syncPictureList();
            String plain = plainText();
            if (!rich.equals(sticker.getNoteRich()) || !plain.equals(sticker.getNoteText())) {
                sticker.setNoteRich(rich);
                sticker.setNoteText(plain);
                data.changed();
            }
        } catch (IOException e) {
            System.err.println("Could not save the note: " + e.getMessage());
        }
    }

    /** The note as text with "# " headings and list markers: for search, previews and the name. */
    private String plainText() {
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < area.getParagraphCount(); i++) {
            String text = area.getPlainText(i);
            if (NoteModel.pictureOf(text) != null) {
                continue; // a picture
            }
            String bullet = bullet(i);
            Kind kind = kind(i);
            lines.add((kind == Kind.TITLE ? "# " : kind == Kind.SUBTITLE ? "## " : "")
                    + (bullet == null ? "" : bullet + " ") + text);
        }
        return String.join("\n", lines);
    }

    // ---------------------------------------------------------------------
    // Reading the text's styles
    // ---------------------------------------------------------------------

    private StyleAttributeMap styleAt(int paragraph, int offset) {
        StyleAttributeMap map = area.getModel().getStyleAttributeMap(null, TextPos.ofLeading(paragraph, offset));
        return map == null ? StyleAttributeMap.EMPTY : map;
    }

    /** Headings are recognised by their size, so they survive copying and pasting. */
    private Kind kind(int paragraph) {
        if (area.getPlainText(paragraph).isEmpty()) {
            return Kind.TEXT;
        }
        StyleAttributeMap style = styleAt(paragraph, 0);
        return kindOf(style.getFontSize(), Boolean.TRUE.equals(style.get(StyleAttributeMap.BOLD)));
    }

    /** A heading is bold and has the heading size; any other size is just bigger or smaller text. */
    private Kind kindOf(Double size, boolean bold) {
        if (size == null || !bold) {
            return Kind.TEXT;
        }
        for (Kind kind : List.of(Kind.TITLE, Kind.SUBTITLE)) {
            if (Math.abs(size - Math.round(base * kind.scale)) < 0.6) {
                return kind;
            }
        }
        return Kind.TEXT;
    }

    private String bullet(int paragraph) {
        StyleAttributeMap attributes = area.getModel().getParagraph(paragraph).getParagraphAttributes();
        return attributes == null ? null : attributes.getBullet();
    }

    private int[] selectedParagraphs() {
        SelectionSegment selection = area.getSelection();
        if (selection == null) {
            return new int[] {0, 0};
        }
        return new int[] {selection.getMin().index(), selection.getMax().index()};
    }

    // ---------------------------------------------------------------------
    // Changing styles
    // ---------------------------------------------------------------------

    private StyleAttributeMap kindStyle(Kind kind) {
        return StyleAttributeMap.builder()
                .set(StyleAttributeMap.FONT_SIZE, kind == Kind.TEXT ? null : Math.round(base * kind.scale) * 1.0)
                .set(StyleAttributeMap.BOLD, kind == Kind.TEXT ? null : Boolean.TRUE)
                .build();
    }

    private static StyleAttributeMap listStyle(String bullet) {
        return StyleAttributeMap.builder()
                .set(StyleAttributeMap.BULLET, bullet)
                .set(StyleAttributeMap.SPACE_LEFT, bullet == null ? null : LIST_INDENT)
                .build();
    }

    private void setKind(Kind kind) {
        int[] range = selectedParagraphs();
        for (int i = range[0]; i <= range[1]; i++) {
            if (area.getPlainText(i).isEmpty()) {
                startPending(kindStyle(kind));
            } else {
                area.applyStyle(TextPos.ofLeading(i, 0), area.getParagraphEnd(i), kindStyle(kind));
            }
        }
        area.requestFocus();
        showState();
    }

    /** Bold, italic and so on: on the selection, or on what is typed next. */
    private void toggle(StyleAttribute<Boolean> attribute) {
        boolean on = !Boolean.TRUE.equals(currentStyle().get(attribute));
        applyCharacterStyle(StyleAttributeMap.builder().set(attribute, on ? Boolean.TRUE : null).build());
    }

    private void applyCharacterStyle(StyleAttributeMap style) {
        if (area.hasNonEmptySelection()) {
            SelectionSegment selection = area.getSelection();
            area.applyStyle(selection.getMin(), selection.getMax(), style);
        } else {
            startPending(style);
        }
        area.requestFocus();
        showState();
    }

    private void startPending(StyleAttributeMap style) {
        StyleAttributeMap.Builder merged = StyleAttributeMap.builder();
        if (pending != null) {
            merged.merge(pending);
        }
        pending = merged.merge(style).build();
        pendingAt = area.getCaretPosition();
    }

    /** What the next letter will look like. */
    private StyleAttributeMap currentStyle() {
        StyleAttributeMap active = area.getActiveStyleAttributeMap();
        StyleAttributeMap.Builder style = StyleAttributeMap.builder();
        if (active != null) {
            for (var entry : active.getAttributeEntrySet()) {
                if (!entry.getKey().isParagraphAttribute()) {
                    setRaw(style, entry.getKey(), entry.getValue());
                }
            }
        }
        if (pending != null) {
            for (var entry : pending.getAttributeEntrySet()) {
                setRaw(style, entry.getKey(), entry.getValue());
            }
        }
        return style.build();
    }

    @SuppressWarnings("unchecked")
    private static void setRaw(StyleAttributeMap.Builder builder, StyleAttribute<?> attribute, Object value) {
        builder.set((StyleAttribute<Object>) attribute, value);
    }

    private void setList(String bullet) {
        int[] range = selectedParagraphs();
        boolean numbered = "1.".equals(bullet);
        boolean all = true;
        for (int i = range[0]; i <= range[1]; i++) {
            String current = bullet(i);
            all &= current != null && (numbered ? current.matches("\\d+\\.") : current.equals(bullet));
        }
        for (int i = range[0]; i <= range[1]; i++) {
            area.applyStyle(TextPos.ofLeading(i, 0), area.getParagraphEnd(i), listStyle(all ? null : bullet));
        }
        renumber();
        area.requestFocus();
        showState();
    }

    /** Numbered lists count 1, 2, 3 again after every change. */
    private void renumber() {
        int number = 0;
        for (int i = 0; i < area.getParagraphCount(); i++) {
            String bullet = bullet(i);
            if (bullet != null && bullet.matches("\\d+\\.")) {
                String wanted = ++number + ".";
                if (!wanted.equals(bullet)) {
                    area.applyStyle(TextPos.ofLeading(i, 0), area.getParagraphEnd(i), listStyle(wanted));
                }
            } else {
                number = 0;
            }
        }
    }

    // ---------------------------------------------------------------------
    // Keys
    // ---------------------------------------------------------------------

    private void onTyped(KeyEvent event) {
        String typed = event.getCharacter();
        if (typed.isEmpty() || typed.charAt(0) < ' ' || typed.charAt(0) == 127
                || event.isControlDown() && !event.isAltDown() || event.isMetaDown() || !area.isEditable()) {
            return;
        }
        TextPos caret = area.getCaretPosition();
        if (caret == null) {
            return;
        }
        if (onPicture(caret.index()) && !area.hasNonEmptySelection()) {
            event.consume(); // a picture line takes no letters: they go on the line after it
            TextPos after = lineAfterPicture(caret.index());
            area.select(area.insertText(after, typed, StyleAttributeMap.EMPTY));
            return;
        }
        // "- ", "* " or "1. " at the start of a line starts a list.
        if (typed.equals(" ") && pending == null && !area.hasNonEmptySelection() && bullet(caret.index()) == null) {
            String before = area.getPlainText(caret.index()).substring(0, caret.offset());
            String bullet = switch (before) {
                case "-" -> DASH;
                case "*" -> BULLET;
                case "1.", "\u2022" -> before.equals("1.") ? "1." : BULLET;
                default -> null;
            };
            if (bullet != null) {
                event.consume();
                area.replaceText(TextPos.ofLeading(caret.index(), 0), caret, "", true);
                area.applyStyle(TextPos.ofLeading(caret.index(), 0), area.getParagraphEnd(caret.index()),
                        listStyle(bullet));
                renumber();
                showState();
                return;
            }
        }
        if (pending != null) {
            // Type the letter ourselves, in the chosen style.
            event.consume();
            StyleAttributeMap style = currentStyle();
            SelectionSegment selection = area.getSelection();
            TextPos start = selection.getMin();
            if (!selection.isCollapsed()) {
                area.replaceText(start, selection.getMax(), "", true);
            }
            TextPos end = area.insertText(start, typed, style);
            pendingAt = end;
            area.select(end);
        }
    }

    private void onKey(KeyEvent event) {
        TextPos caret = area.getCaretPosition();
        if (caret == null || !area.isEditable()) {
            return;
        }
        if (event.isShortcutDown() && !event.isAltDown()) {
            switch (event.getCode()) {
                case CLOSE_BRACKET -> stepSize(1);
                case OPEN_BRACKET -> stepSize(-1);
                case B -> toggle(StyleAttributeMap.BOLD);
                case I -> toggle(StyleAttributeMap.ITALIC);
                case U -> toggle(StyleAttributeMap.UNDERLINE);
                case V -> {
                    Clipboard clipboard = Clipboard.getSystemClipboard();
                    if (clipboard.hasImage() && !clipboard.hasString()) {
                        addPicture(clipboard.getImage());
                    } else if (clipboard.hasFiles() && !clipboard.hasString()) {
                        clipboard.getFiles().forEach(file -> addPicture(file.toPath()));
                    } else {
                        if (onPicture(caret.index()) && !area.hasNonEmptySelection()) {
                            area.select(lineAfterPicture(caret.index())); // paste after the picture, not into it
                        }
                        return;
                    }
                }
                default -> {
                    return;
                }
            }
            event.consume();
            return;
        }
        int paragraph = caret.index();
        boolean plainCaret = !area.hasNonEmptySelection();
        if (plainCaret && pictureKey(event, caret)) {
            event.consume();
            return;
        }
        if (event.getCode() == KeyCode.ENTER && !event.isShiftDown() && plainCaret) {
            if (bullet(paragraph) != null && area.getPlainText(paragraph).isEmpty()) {
                event.consume(); // Enter on an empty list item ends the list
                area.applyStyle(caret, caret, listStyle(null));
                showState();
            } else if (kind(paragraph) != Kind.TEXT && caret.offset() == area.getPlainText(paragraph).length()) {
                event.consume(); // after a heading comes normal text
                area.insertLineBreak();
                pending = null;
                startPending(kindStyle(Kind.TEXT));
                showState();
            }
        } else if (event.getCode() == KeyCode.BACK_SPACE && plainCaret && caret.offset() == 0
                && bullet(paragraph) != null) {
            event.consume(); // Backspace at the start of a list item removes the bullet first
            area.applyStyle(TextPos.ofLeading(paragraph, 0), area.getParagraphEnd(paragraph), listStyle(null));
            renumber();
            showState();
        }
    }

    /** The buttons show the style where the cursor is. */
    private void showState() {
        TextPos caret = area.getCaretPosition();
        if (caret == null) {
            return;
        }
        StyleAttributeMap style = currentStyle();
        boldButton.setSelected(Boolean.TRUE.equals(style.get(StyleAttributeMap.BOLD)));
        italicButton.setSelected(Boolean.TRUE.equals(style.get(StyleAttributeMap.ITALIC)));
        underlineButton.setSelected(Boolean.TRUE.equals(style.get(StyleAttributeMap.UNDERLINE)));
        strikeButton.setSelected(Boolean.TRUE.equals(style.get(StyleAttributeMap.STRIKE_THROUGH)));
        Double size = style.getFontSize();
        Kind kind = area.getPlainText(caret.index()).isEmpty()
                ? kindOf(size, Boolean.TRUE.equals(style.get(StyleAttributeMap.BOLD)))
                : kind(caret.index());
        for (Kind each : Kind.values()) {
            kindButtons[each.ordinal()].setSelected(each == kind);
        }
        String bullet = bullet(caret.index());
        bulletButton.setSelected(BULLET.equals(bullet));
        dashButton.setSelected(DASH.equals(bullet));
        numberButton.setSelected(bullet != null && bullet.matches("\\d+\\."));
        showSize(size);
    }

    /** The Size button shows the size where the cursor is, and marks it when it is not the normal one. */
    private void showSize(Double size) {
        double shown = size == null ? base : size;
        String text = String.valueOf(Math.round(shown));
        if (!text.equals(sizeMenu.getText())) {
            sizeMenu.setText(text);
        }
        sizeMenu.pseudoClassStateChanged(CHANGED_SIZE, size != null && Math.abs(size - base) > 0.5);
    }

    private static final javafx.css.PseudoClass CHANGED_SIZE = javafx.css.PseudoClass.getPseudoClass("changed");
    private final MenuButton sizeMenu = new MenuButton("Size");

    // ---------------------------------------------------------------------
    // Toolbar pieces
    // ---------------------------------------------------------------------

    private ToggleButton tool(String text, String tip) {
        ToggleButton button = new ToggleButton(text);
        button.getStyleClass().addAll("soft-button", "small-button", "format-button");
        button.setFocusTraversable(false);
        if (tip != null) {
            button.setTooltip(new Tooltip(tip));
        }
        return button;
    }

    private ToggleButton format(String text, String tip, StyleAttribute<Boolean> attribute) {
        ToggleButton button = tool(text, tip);
        button.setOnAction(event -> toggle(attribute));
        return button;
    }

    private ToggleButton list(String text, String tip) {
        ToggleButton button = tool(text, tip);
        button.setOnAction(event -> setList(text));
        return button;
    }

    private MenuButton colorMenu() {
        MenuButton menu = new MenuButton("A");
        menu.getStyleClass().addAll("soft-button", "small-button", "format-button");
        menu.setTooltip(new Tooltip("Text colour"));
        menu.setFocusTraversable(false);
        MenuItem normal = new MenuItem("Normal colour");
        normal.setOnAction(event -> applyCharacterStyle(
                StyleAttributeMap.builder().set(StyleAttributeMap.TEXT_COLOR, null).build()));
        menu.getItems().add(normal);
        for (String[] entry : TEXT_COLORS) {
            MenuItem item = new MenuItem(entry[0], new Circle(6, Color.web(entry[1])));
            item.setOnAction(event -> applyCharacterStyle(StyleAttributeMap.of(StyleAttributeMap.TEXT_COLOR,
                    Color.web(entry[1]))));
            menu.getItems().add(item);
        }
        return menu;
    }

    // ---------------------------------------------------------------------
    // Pictures
    // ---------------------------------------------------------------------

    private void choosePicture() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Add a picture");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Pictures",
                "*.png", "*.jpg", "*.jpeg", "*.gif", "*.bmp"));
        List<File> files = chooser.showOpenMultipleDialog(getScene().getWindow());
        if (files != null) {
            files.forEach(file -> addPicture(file.toPath()));
        }
    }

    boolean addPicture(Path file) {
        String name = file.getFileName().toString().toLowerCase();
        if (!name.matches(".*\\.(png|jpe?g|gif|bmp)")) {
            return false;
        }
        try {
            insertPicture(pictures.add(file));
        } catch (IOException e) {
            System.err.println("Could not add the picture: " + e.getMessage());
            return false;
        }
        return true;
    }

    boolean addPicture(Image image) {
        try {
            insertPicture(pictures.add(image));
        } catch (IOException e) {
            System.err.println("Could not add the picture: " + e.getMessage());
            return false;
        }
        return true;
    }

    // ---------------------------------------------------------------------
    // Pictures in the text
    // ---------------------------------------------------------------------

    private boolean onPicture(int paragraph) {
        return paragraph < area.getParagraphCount() && NoteModel.pictureOf(area.getPlainText(paragraph)) != null;
    }

    private Set<String> picturesInText() {
        Set<String> pictures = new LinkedHashSet<>();
        for (int i = 0; i < area.getParagraphCount(); i++) {
            String picture = NoteModel.pictureOf(area.getPlainText(i));
            if (picture != null) {
                pictures.add(picture);
            }
        }
        return pictures;
    }

    /** The start of the line after a picture; a new empty line is made if the picture is last. */
    private TextPos lineAfterPicture(int paragraph) {
        if (paragraph == area.getParagraphCount() - 1) {
            area.insertText(area.getParagraphEnd(paragraph), "\n", StyleAttributeMap.EMPTY);
            area.applyStyle(TextPos.ofLeading(paragraph + 1, 0), area.getParagraphEnd(paragraph + 1), listStyle(null));
        }
        return TextPos.ofLeading(paragraph + 1, 0);
    }

    /** A new picture goes on its own line under the line with the cursor. */
    private void insertPicture(String picture) {
        sticker.getPictures().add(picture);
        TextPos caret = area.getCaretPosition();
        int paragraph = caret == null ? area.getParagraphCount() - 1 : caret.index();
        int line;
        if (area.getPlainText(paragraph).isEmpty()) {
            area.insertText(TextPos.ofLeading(paragraph, 0), NoteModel.line(picture), StyleAttributeMap.EMPTY);
            line = paragraph;
        } else {
            area.insertText(area.getParagraphEnd(paragraph), "\n" + NoteModel.line(picture), StyleAttributeMap.EMPTY);
            line = paragraph + 1;
        }
        area.applyStyle(TextPos.ofLeading(line, 0), area.getParagraphEnd(line), listStyle(null));
        area.select(lineAfterPicture(line));
        area.requestFocus();
        store();
    }

    /** Removes a picture's line from the text; Ctrl+Z brings it back. */
    private void removePictureLine(int paragraph) {
        if (paragraph > 0) {
            area.replaceText(area.getParagraphEnd(paragraph - 1), area.getParagraphEnd(paragraph), "", true);
        } else if (area.getParagraphCount() > 1) {
            area.replaceText(TextPos.ofLeading(0, 0), TextPos.ofLeading(1, 0), "", true);
        } else {
            area.replaceText(TextPos.ofLeading(0, 0), area.getParagraphEnd(0), "", true);
        }
    }

    private int lineOf(String picture) {
        for (int i = 0; i < area.getParagraphCount(); i++) {
            if (picture.equals(NoteModel.pictureOf(area.getPlainText(i)))) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Keys next to a picture line. The picture is one piece: it can be deleted, but not typed into
     * or merged with the text around it. Returns true if the key was handled here.
     */
    private boolean pictureKey(KeyEvent event, TextPos caret) {
        int paragraph = caret.index();
        KeyCode code = event.getCode();
        if (onPicture(paragraph)) {
            switch (code) {
                case BACK_SPACE, DELETE -> {
                    removePictureLine(paragraph);
                    return true;
                }
                case ENTER -> {
                    area.insertText(area.getParagraphEnd(paragraph), "\n", StyleAttributeMap.EMPTY);
                    area.applyStyle(TextPos.ofLeading(paragraph + 1, 0), area.getParagraphEnd(paragraph + 1), listStyle(null));
                    area.select(TextPos.ofLeading(paragraph + 1, 0));
                    return true;
                }
                default -> {
                    return false;
                }
            }
        }
        // Backspace right after a picture, or Delete right before one, first steps onto it.
        if (code == KeyCode.BACK_SPACE && caret.offset() == 0 && paragraph > 0 && onPicture(paragraph - 1)
                && bullet(paragraph) == null) {
            if (area.getPlainText(paragraph).isEmpty()) {
                area.replaceText(area.getParagraphEnd(paragraph - 1), area.getParagraphEnd(paragraph), "", true);
            }
            area.select(TextPos.ofLeading(paragraph - 1, 0));
            return true;
        }
        if (code == KeyCode.DELETE && caret.offset() == area.getPlainText(paragraph).length() && onPicture(paragraph + 1)) {
            if (area.getPlainText(paragraph).isEmpty()) {
                removeEmptyLine(paragraph);
                area.select(TextPos.ofLeading(paragraph, 0));
            } else {
                area.select(TextPos.ofLeading(paragraph + 1, 0));
            }
            return true;
        }
        return false;
    }

    private void removeEmptyLine(int paragraph) {
        area.replaceText(TextPos.ofLeading(paragraph, 0), TextPos.ofLeading(paragraph + 1, 0), "", true);
    }

    /**
     * After an edit that cut through a picture line (deleting a selection, pasting), puts the
     * picture back on a line of its own, so no text sticks to it.
     */
    private void tidyPictureLines() {
        for (int i = 0; i < area.getParagraphCount(); i++) {
            String text = area.getPlainText(i);
            java.util.regex.Matcher found = NoteModel.PICTURE.matcher(text);
            if (!found.find() || (found.start() == 0 && found.end() == text.length())) {
                if (text.contains(NoteModel.MARK) && !found.reset().find()) {
                    // a marker left without its name: just drop it
                    int at = text.indexOf(NoteModel.MARK);
                    area.replaceText(TextPos.ofLeading(i, at), TextPos.ofLeading(i, at + 1), "", false);
                }
                continue;
            }
            if (found.end() < text.length()) {
                area.insertText(TextPos.ofLeading(i, found.end()), "\n", StyleAttributeMap.EMPTY);
            }
            if (found.start() > 0) {
                area.insertText(TextPos.ofLeading(i, found.start()), "\n", StyleAttributeMap.EMPTY);
            }
            i--; // look at the split lines again
        }
    }

    /** The note's picture list: the pinned ones and the ones in the text, so none is tidied away. */
    private void syncPictureList() {
        Set<String> wanted = new LinkedHashSet<>(sticker.getPinnedPictures());
        wanted.addAll(picturesInText());
        if (!new ArrayList<>(wanted).equals(sticker.getPictures())) {
            sticker.getPictures().clear();
            sticker.getPictures().addAll(wanted);
            data.changed();
        }
    }

    private Image image(String picture) {
        return pictureCache.computeIfAbsent(picture, name -> pictures.load(name, 1000, 1000));
    }

    /** How a picture line looks in the text: the picture, as wide as fits, at most 260 px high. */
    private Region pictureLine(String picture) {
        HBox line = new HBox();
        line.getStyleClass().add("note-picture-line");
        Image image = image(picture);
        if (image == null) {
            Label missing = new Label("Picture not found");
            missing.getStyleClass().add("note-picture-missing");
            line.getChildren().add(missing);
            return line;
        }
        ImageView view = new ImageView(image);
        view.setSmooth(true);
        showPictureSize(view, image, picture);
        StackPane frame = new StackPane(view, stretchGrip(view, image, picture));
        frame.getStyleClass().addAll("note-picture", "clickable");
        Tooltip.install(frame, new Tooltip("Click for options"));
        frame.setOnMouseClicked(event -> {
            int index = lineOf(picture);
            if (index >= 0) {
                area.select(TextPos.ofLeading(index, 0));
            }
            // Shown on the text area, not on the picture: the text area may draw the picture line anew
            // when the cursor moves, and a menu whose owner leaves the screen closes at once.
            pictureMenu(picture, false).show(area, event.getScreenX(), event.getScreenY());
            event.consume();
        });
        frame.setOnMousePressed(javafx.event.Event::consume);
        line.getChildren().add(frame);
        return line;
    }

    /** The size it was stretched to, or else its own size (not wider than the note, not taller than 260). */
    private void showPictureSize(ImageView view, Image image, String picture) {
        view.fitWidthProperty().unbind();
        double[] size = data.getPictureSize(picture);
        if (size != null) {
            view.setPreserveRatio(false);
            view.fitWidthProperty().bind(Bindings.createDoubleBinding(
                    () -> Math.max(MIN_PICTURE, Math.min(size[0], area.getWidth() - 48)), area.widthProperty()));
            view.setFitHeight(size[1]);
            return;
        }
        double ratio = image.getWidth() <= 0 ? 1 : image.getHeight() / image.getWidth();
        view.setPreserveRatio(true);
        view.setFitHeight(0);
        view.fitWidthProperty().bind(Bindings.createDoubleBinding(
                () -> Math.max(40, Math.min(image.getWidth(), Math.min(area.getWidth() - 48, 260 / ratio))),
                area.widthProperty()));
    }

    private static final double MIN_PICTURE = 30;

    /**
     * The little corner at the bottom right of a picture: drag it to make the picture wider,
     * narrower, taller or lower, each on its own. Double-click it for the picture's own size.
     */
    private Region stretchGrip(ImageView view, Image image, String picture) {
        Region grip = new Region();
        grip.getStyleClass().add("picture-stretch");
        grip.setCursor(javafx.scene.Cursor.SE_RESIZE);
        StackPane.setAlignment(grip, Pos.BOTTOM_RIGHT);
        Tooltip.install(grip, new Tooltip("Drag to stretch. Double-click for the picture's own size."));
        double[] start = new double[4]; // mouse x, y and picture width, height when the drag began
        grip.setOnMousePressed(event -> {
            Bounds shown = view.getBoundsInLocal();
            start[0] = event.getScreenX();
            start[1] = event.getScreenY();
            start[2] = shown.getWidth();
            start[3] = shown.getHeight();
            event.consume();
        });
        grip.setOnMouseDragged(event -> {
            double width = Math.max(MIN_PICTURE, Math.min(area.getWidth() - 48, start[2] + event.getScreenX() - start[0]));
            double height = Math.max(MIN_PICTURE, Math.min(2000, start[3] + event.getScreenY() - start[1]));
            view.fitWidthProperty().unbind();
            view.setPreserveRatio(false);
            view.setFitWidth(width);
            view.setFitHeight(height);
            event.consume();
        });
        grip.setOnMouseReleased(event -> {
            if (start[2] > 0) {
                data.setPictureSize(picture, new double[] {view.getFitWidth(), view.getFitHeight()});
                showPictureSize(view, image, picture);
                data.changed();
            }
            event.consume();
        });
        grip.setOnMouseClicked(event -> {
            if (event.getClickCount() == 2) {
                data.setPictureSize(picture, null);
                showPictureSize(view, image, picture);
                data.changed();
            }
            event.consume();
        });
        return grip;
    }

    /** Open / pin or unpin / remove, for a picture in the text or at the top. */
    private ContextMenu pictureMenu(String picture, boolean pinned) {
        MenuItem open = new MenuItem("Open");
        open.setOnAction(event -> {
            Image full = pictures.load(picture, 0, 0);
            if (full != null) {
                PictureWindow.show(getScene().getWindow(), full, () -> removePicture(picture));
            }
        });
        MenuItem pin = new MenuItem(pinned ? "Put into the text" : "Pin to the top");
        pin.setOnAction(event -> {
            if (pinned) {
                sticker.getPinnedPictures().remove(picture);
                area.insertText(TextPos.ofLeading(0, 0), NoteModel.line(picture) + "\n", StyleAttributeMap.EMPTY);
                area.applyStyle(TextPos.ofLeading(0, 0), area.getParagraphEnd(0), listStyle(null));
            } else {
                int index = lineOf(picture);
                if (index >= 0) {
                    removePictureLine(index);
                }
                sticker.getPinnedPictures().add(picture);
            }
            showPictures();
            store();
        });
        MenuItem remove = new MenuItem("Remove");
        remove.setOnAction(event -> removePicture(picture));
        return new ContextMenu(open, pin, new SeparatorMenuItem(), remove);
    }

    private void removePicture(String picture) {
        if (sticker.getPinnedPictures().remove(picture)) {
            showPictures();
        }
        int index = lineOf(picture);
        if (index >= 0) {
            removePictureLine(index);
        }
        store();
    }

    /** The pinned pictures, above the text. */
    private void showPictures() {
        pictureStrip.getChildren().clear();
        for (String picture : sticker.getPinnedPictures()) {
            ImageView view = new ImageView(pictures.load(picture, 0, 240));
            view.setFitHeight(pinnedHeight());
            view.setPreserveRatio(true);
            Button button = new Button(null, view);
            button.getStyleClass().add("picture-thumb");
            button.setTooltip(new Tooltip("Pinned picture: click for options"));
            button.setOnAction(event -> pictureMenu(picture, true).show(button, javafx.geometry.Side.BOTTOM, 0, 0));
            pictureStrip.getChildren().add(button);
        }
        boolean any = !sticker.getPinnedPictures().isEmpty();
        sizePinnedStrip();
        pictureScroller.setVisible(any);
        pictureScroller.setManaged(any);
    }

    /** Pinned pictures get smaller while the text is scrolled down, and big again at the top. */
    private void watchScrolling() {
        area.skinProperty().addListener((obs, old, skin) -> Platform.runLater(this::findScrollBar));
        Platform.runLater(this::findScrollBar);
    }

    private boolean scrollWatched;

    private void findScrollBar() {
        if (scrollWatched) {
            return;
        }
        for (Node node : area.lookupAll(".scroll-bar")) {
            if (node instanceof ScrollBar bar && bar.getOrientation() == Orientation.VERTICAL) {
                scrollWatched = true;
                bar.valueProperty().addListener((obs, old, value) -> {
                    boolean scrolled = value.doubleValue() > bar.getMin() + 0.001;
                    // Only when the text is long enough to stay scrollable with the smaller pictures,
                    // otherwise they would jump between big and small.
                    double gained = (PINNED_BIG - PINNED_SMALL) * (compact ? 0.55 : 1);
                    double shown = bar.getVisibleAmount() / Math.max(0.0001, bar.getMax() - bar.getMin());
                    boolean longText = area.getHeight() > 0 && shown * (area.getHeight() + gained) / area.getHeight() < 0.97;
                    if (!scrolled) {
                        setPinnedSmall(false);
                    } else if (longText || pinnedSmall) {
                        setPinnedSmall(true);
                    }
                });
                return;
            }
        }
    }

    void setPinnedSmall(boolean small) {
        if (small == pinnedSmall) {
            return;
        }
        pinnedSmall = small;
        sizePinnedStrip();
        for (Node node : pictureStrip.getChildren()) {
            if (node instanceof Button button && button.getGraphic() instanceof ImageView view) {
                view.setFitHeight(pinnedHeight());
            }
        }
    }

    /** In a widget the pinned pictures are smaller, so the text keeps its room. */
    private double pinnedHeight() {
        double height = pinnedSmall ? PINNED_SMALL : PINNED_BIG;
        return compact ? height * 0.55 : height;
    }

    private void sizePinnedStrip() {
        double height = pinnedHeight() + 12; // the thumbnail's border and the scroll bar's room
        pictureScroller.setStyle("-fx-min-height: " + height + "px; -fx-pref-height: " + height + "px;");
    }

    boolean pinnedSmall() {
        return pinnedSmall;
    }

    // ---------------------------------------------------------------------
    // Text size of the selection
    // ---------------------------------------------------------------------

    private Button sizeButton(String text, String tip, int direction) {
        Button button = new Button(text);
        button.getStyleClass().addAll("soft-button", "small-button", "format-button", "size-button");
        button.setFocusTraversable(false);
        button.setTooltip(new Tooltip(tip));
        button.setOnAction(event -> stepSize(direction));
        return button;
    }

    private MenuButton sizeMenu() {
        MenuButton menu = sizeMenu;
        menu.getStyleClass().addAll("soft-button", "small-button", "format-button", "size-menu");
        menu.setFocusTraversable(false);
        menu.setTooltip(new Tooltip("Text size of the selected words"));
        MenuItem normal = new MenuItem("Normal (back to the note's size)");
        normal.setOnAction(event -> setSize(null));
        menu.getItems().addAll(normal, new SeparatorMenuItem());
        for (double size : SIZES) {
            MenuItem item = new MenuItem(String.valueOf((int) size));
            item.setOnAction(event -> setSize(size));
            menu.getItems().add(item);
        }
        return menu;
    }

    private double sizeHere() {
        Double size = currentStyle().getFontSize();
        return size == null ? base : size;
    }

    /** One step bigger or smaller: only the selected words (or what is typed next) change. */
    void stepSize(int direction) {
        double now = sizeHere();
        double next = now;
        if (direction > 0) {
            for (double size : SIZES) {
                if (size > now + 0.5) {
                    next = size;
                    break;
                }
            }
        } else {
            for (int i = SIZES.length - 1; i >= 0; i--) {
                if (SIZES[i] < now - 0.5) {
                    next = SIZES[i];
                    break;
                }
            }
        }
        setSize(next);
    }

    private void setSize(Double size) {
        applyCharacterStyle(StyleAttributeMap.builder().set(StyleAttributeMap.FONT_SIZE, size).build());
    }

    // ---------------------------------------------------------------------
    // Font from the "Aa" menu
    // ---------------------------------------------------------------------

    private void applyFontStyle() {
        area.setStyle(Fonts.style(sticker));
    }

    /** A new size keeps headings as much bigger as before. */
    @Override
    void applyFont() {
        double newBase = sticker.getTextSize().getPixels();
        List<Kind> kinds = new ArrayList<>();
        for (int i = 0; i < area.getParagraphCount(); i++) {
            kinds.add(kind(i));
        }
        base = newBase;
        for (int i = 0; i < kinds.size(); i++) {
            if (kinds.get(i) != Kind.TEXT) {
                area.applyStyle(TextPos.ofLeading(i, 0), area.getParagraphEnd(i), kindStyle(kinds.get(i)));
            }
        }
        applyFontStyle();
        store();
    }

    /** For tests: the editor itself. */
    RichTextArea editor() {
        return area;
    }

}
