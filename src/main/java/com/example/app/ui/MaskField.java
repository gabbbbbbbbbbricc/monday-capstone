package com.example.app.ui;

import javafx.geometry.Pos;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;

import java.time.YearMonth;
import java.util.function.Consumer;

/**
 * A text field for digits in a fixed pattern, such as mm/dd/yy or hh:mm. The pattern stays
 * visible behind the text as a draft, and the separators appear by themselves:
 * typing 1200 gives 12:00, typing 121926 gives 12/19/26.
 *
 * Each group of two digits has a range. A digit that would leave it (month 13, day 32,
 * minute 61) is simply not taken, and a first digit that can only mean one thing is
 * completed: 9 as a month becomes 09.
 */
class MaskField extends StackPane {

    /** The highest allowed value of a group, knowing the groups before it. */
    private interface Limit {
        int max(int group, int[] values);
    }

    private final String pattern;
    private final char separator;
    private final int[] lowest;
    private final Limit limit;
    private final TextField field = new TextField();
    private Consumer<Character> onLetter = letter -> { };

    static MaskField date() {
        // Months 1 to 12, days as many as that month can have (29 in February), any year.
        return new MaskField("mm/dd/yy", '/', new int[] {1, 1, 0}, (group, values) -> switch (group) {
            case 0 -> 12;
            case 1 -> values[0] >= 1 && values[0] <= 12 ? YearMonth.of(2024, values[0]).lengthOfMonth() : 31;
            default -> 99;
        });
    }

    static MaskField time(boolean twelveHours) {
        return new MaskField("hh:mm", ':', new int[] {twelveHours ? 1 : 0, 0},
                (group, values) -> group == 0 ? (twelveHours ? 12 : 23) : 59);
    }

    private MaskField(String pattern, char separator, int[] lowest, Limit limit) {
        this.pattern = pattern;
        this.separator = separator;
        this.lowest = lowest;
        this.limit = limit;
        getStyleClass().add("mask-field");
        field.setPrefColumnCount(pattern.length());
        field.setAccessibleText(pattern);
        field.setTextFormatter(new TextFormatter<String>(this::reformat));

        // The draft: an invisible copy of what was typed, then the rest of the pattern.
        Text typed = new Text();
        typed.setVisible(false);
        Text rest = new Text(pattern);
        rest.getStyleClass().add("mask-draft");
        typed.fontProperty().bind(field.fontProperty());
        rest.fontProperty().bind(field.fontProperty());
        typed.textProperty().bind(field.textProperty());
        field.textProperty().addListener((obs, old, text) -> rest.setText(pattern.substring(text.length())));
        HBox draft = new HBox(typed, rest);
        draft.setAlignment(Pos.CENTER_LEFT);
        draft.paddingProperty().bind(field.insetsProperty());
        draft.setMouseTransparent(true);
        getChildren().addAll(field, draft);
    }

    TextField field() {
        return field;
    }

    String getText() {
        return field.getText();
    }

    void setText(String text) {
        field.setText(text);
    }

    boolean isEmpty() {
        return field.getText().isEmpty();
    }

    boolean isComplete() {
        return field.getText().length() == pattern.length();
    }

    /** Called with a typed letter, such as "a" or "p" for AM and PM. */
    void setOnLetter(Consumer<Character> onLetter) {
        this.onLetter = onLetter;
    }

    void setWrong(boolean wrong) {
        field.getStyleClass().remove("wrong");
        if (wrong) {
            field.getStyleClass().add("wrong");
        }
    }

    /** Runs on every edit: keeps only the digits and puts the separators back where they belong. */
    private TextFormatter.Change reformat(TextFormatter.Change change) {
        if (!change.isContentChange()) {
            return change;
        }
        for (char c : change.getText().toCharArray()) {
            if (Character.isLetter(c)) {
                onLetter.accept(Character.toLowerCase(c));
            }
        }
        int groups = lowest.length;
        String oldText = change.getControlText();
        String newText = change.getControlNewText();
        String digits = newText.replaceAll("\\D", "");
        if (digits.length() == groups * 2 + 2 && groups == 3) {
            digits = digits.substring(0, 4) + digits.substring(6); // pasted with a full year: 12/19/2026
        } else if (groups == 3 && change.isAdded() && change.getCaretPosition() >= newText.length() && digits.length() > 6 && digits.startsWith("20", 4)) {
            digits = digits.substring(0, 4) + digits.substring(6); // typing a full year: 2026 becomes 26
        }
        boolean atEnd = change.getCaretPosition() >= newText.length();
        boolean adding = change.isAdded() && atEnd;
        boolean wholeText = change.getRangeStart() == 0 && change.getRangeEnd() == oldText.length();
        if (!atEnd && !wholeText) {
            return editInside(change, oldText);
        }

        StringBuilder result = new StringBuilder();
        int[] values = new int[groups];
        int group = 0;
        int inGroup = 0;
        for (char digit : digits.toCharArray()) {
            if (group == groups) {
                break;
            }
            int value = digit - '0';
            int max = limit.max(group, values);
            if (inGroup == 0 && group > 0 && result.charAt(result.length() - 1) != separator) {
                result.append(separator);
            }
            if (inGroup == 0 && value > max / 10) {
                if (!adding) {
                    // Deleting may move digits into other groups; the check before saving finds that.
                    result.append(digit);
                    inGroup = 1;
                    continue;
                }
                if (value < lowest[group]) {
                    return null; // can't be the start of this group at all
                }
                result.append('0'); // 9 as a month can only be 09
                inGroup = 1;
            }
            if (inGroup == 1) {
                int whole = (result.charAt(result.length() - 1) - '0') * 10 + value;
                if (adding && (whole > max || whole < lowest[group])) {
                    return null; // such as month 13 or day 32: the key does nothing
                }
                values[group] = whole;
            }
            result.append(digit);
            if (++inGroup == 2) {
                inGroup = 0;
                group++;
            }
        }
        boolean typedSeparator = adding && !change.getText().isEmpty()
                && !Character.isLetterOrDigit(change.getText().charAt(change.getText().length() - 1));
        if (typedSeparator && inGroup == 1) { // "9/" means 09/
            int value = result.charAt(result.length() - 1) - '0';
            if (value < lowest[group]) {
                return null;
            }
            result.insert(result.length() - 1, '0');
            values[group] = value;
            inGroup = 0;
            group++;
        }
        if (adding && inGroup == 0 && group > 0 && group < groups) {
            result.append(separator);
        }

        int caret = result.length();
        change.setRange(0, oldText.length());
        change.setText(result.toString());
        change.selectRange(caret, caret);
        return change;
    }

    /**
     * Typing or deleting in the middle, not at the end. A typed digit replaces the one after
     * the cursor (12:00, cursor before the first 0, typing 3 gives 12:30), so nothing shifts
     * into the wrong place. An edit that would make an impossible value (43:12, 12:78, month 45)
     * does nothing; a deletion that would, removes everything after it instead.
     */
    private TextFormatter.Change editInside(TextFormatter.Change change, String oldText) {
        String before = digitsOf(oldText.substring(0, change.getRangeStart()));
        String selected = digitsOf(oldText.substring(change.getRangeStart(), change.getRangeEnd()));
        String after = digitsOf(oldText.substring(change.getRangeEnd()));
        String typed = digitsOf(change.getText());
        String digits;
        int caretDigit;
        if (change.isAdded()) {
            if (typed.isEmpty()) {
                return null; // a separator or a letter inside: nothing to change
            }
            int overwritten = Math.max(0, typed.length() - selected.length());
            digits = before + typed + after.substring(Math.min(after.length(), overwritten));
            caretDigit = before.length() + typed.length();
            if (!fits(digits)) {
                return null;
            }
        } else {
            digits = before + after;
            caretDigit = before.length();
            if (!fits(digits)) {
                digits = before;
            }
        }
        digits = digits.substring(0, Math.min(digits.length(), lowest.length * 2));
        String result = withSeparators(digits);
        int caret = Math.min(result.length(), caretDigit + Math.min(caretDigit / 2, lowest.length - 1));
        change.setRange(0, oldText.length());
        change.setText(result);
        change.selectRange(caret, caret);
        return change;
    }

    /** Whether every finished group is in its range, and a half-typed one can still become so. */
    private boolean fits(String digits) {
        int[] values = new int[lowest.length];
        for (int group = 0; group < lowest.length && group * 2 < digits.length(); group++) {
            int max = limit.max(group, values);
            int first = digits.charAt(group * 2) - '0';
            if (group * 2 + 1 >= digits.length()) {
                return first <= max / 10;
            }
            int value = first * 10 + (digits.charAt(group * 2 + 1) - '0');
            if (value > max || value < lowest[group]) {
                return false;
            }
            values[group] = value;
        }
        return true;
    }

    private String withSeparators(String digits) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < digits.length(); i++) {
            if (i > 0 && i % 2 == 0) {
                result.append(separator);
            }
            result.append(digits.charAt(i));
        }
        return result.toString();
    }

    private static String digitsOf(String text) {
        return text.replaceAll("\\D", "");
    }
}
