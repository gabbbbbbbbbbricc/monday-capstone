package kg.ecla.monday.db;

import kg.ecla.monday.model.DisplayMode;
import kg.ecla.monday.model.Sticker;
import kg.ecla.monday.model.StickerType;
import kg.ecla.monday.model.TaskList;
import kg.ecla.monday.model.TextSize;
import kg.ecla.monday.security.Crypto;

import java.security.GeneralSecurityException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Notes, sketches and task lists with their window settings. Titles and note texts are encrypted. */
class StickerDao {

    private final Crypto crypto;
    private final TaskDao tasks;

    StickerDao(Crypto crypto) {
        this.crypto = crypto;
        this.tasks = new TaskDao(crypto);
    }

    // ---------------------------------------------------------------------
    // Reading
    // ---------------------------------------------------------------------

    List<Sticker> findAll(Connection connection, long userId) throws SQLException, GeneralSecurityException {
        Map<String, Sticker> stickers = new LinkedHashMap<>(); // by id, in the order of the board
        String sql = "SELECT * FROM stickers WHERE user_id = ? ORDER BY position";
        try (PreparedStatement query = connection.prepareStatement(sql)) {
            query.setLong(1, userId);
            try (ResultSet row = query.executeQuery()) {
                while (row.next()) {
                    Sticker sticker = read(row);
                    stickers.put(sticker.getId(), sticker);
                }
            }
        }
        tasks.loadInto(connection, userId, loadLists(connection, userId, stickers));
        return new ArrayList<>(stickers.values());
    }

    private Sticker read(ResultSet row) throws SQLException, GeneralSecurityException {
        Sticker sticker = new Sticker(row.getString("id"), StickerType.valueOf(row.getString("type")));
        sticker.setTheme(row.getString("theme"));
        sticker.setSpaceId(row.getString("space_id"));
        sticker.setCalendarId(row.getString("calendar_id"));
        sticker.setOpacity(row.getDouble("opacity"));
        sticker.setDisplayMode(DisplayMode.fromName(row.getString("display_mode"), DisplayMode.NORMAL));
        sticker.setOpen(row.getBoolean("is_open") && sticker.getDisplayMode() == DisplayMode.NORMAL);
        sticker.setWindowPosition(position(row, "window_x"), position(row, "window_y"));
        sticker.setWindowSize(row.getDouble("window_width"), row.getDouble("window_height"));
        sticker.setWidgetSize(row.getDouble("widget_width"), row.getDouble("widget_height"));
        sticker.setTextSize(TextSize.fromName(row.getString("text_size")));
        sticker.setFontFamily(row.getString("font"));
        sticker.setCustomTitle(crypto.decryptText(row.getString("title")));
        sticker.setNoteText(crypto.decryptText(row.getString("note_text")));
        sticker.setNoteRich(crypto.decryptText(row.getString("note_rich")));
        sticker.getPictures().addAll(names(row.getString("pictures")));
        sticker.getPinnedPictures().addAll(names(row.getString("pinned_pictures")));
        return sticker;
    }

    /** A sticker that was never on the screen has no position: NULL here, NaN in the app. */
    private static double position(ResultSet row, String column) throws SQLException {
        double value = row.getDouble(column);
        return row.wasNull() ? Double.NaN : value;
    }

    private static List<String> names(String joined) {
        return joined.isEmpty() ? List.of() : List.of(joined.split("\\|"));
    }

    private static Map<String, TaskList> loadLists(Connection connection, long userId,
                                                   Map<String, Sticker> stickers) throws SQLException {
        Map<String, TaskList> lists = new HashMap<>();
        String sql = """
                SELECT task_lists.id, task_lists.sticker_id, task_lists.name, task_lists.full_name
                FROM task_lists
                JOIN stickers ON stickers.id = task_lists.sticker_id
                WHERE stickers.user_id = ?""";
        try (PreparedStatement query = connection.prepareStatement(sql)) {
            query.setLong(1, userId);
            try (ResultSet row = query.executeQuery()) {
                while (row.next()) {
                    TaskList list = new TaskList(row.getString("id"), row.getString("name"));
                    list.setFullName(row.getString("full_name"));
                    stickers.get(row.getString("sticker_id")).getTaskLists().add(list);
                    lists.put(list.getId(), list);
                }
            }
        }
        return lists;
    }

    // ---------------------------------------------------------------------
    // Writing
    // ---------------------------------------------------------------------

    /** Makes the tables the same as the app: deletes removed stickers, inserts or updates the others. */
    void saveAll(Connection connection, long userId, List<Sticker> stickers)
            throws SQLException, GeneralSecurityException {
        deleteMissing(connection, userId, stickers);
        for (int i = 0; i < stickers.size(); i++) {
            Sticker sticker = stickers.get(i);
            save(connection, userId, i, sticker);
            for (TaskList list : sticker.getTaskLists()) {
                saveList(connection, sticker.getId(), list);
                tasks.saveList(connection, list);
            }
        }
    }

    /** The list and the tasks of a deleted sticker go with it (ON DELETE CASCADE). */
    private static void deleteMissing(Connection connection, long userId, List<Sticker> stickers)
            throws SQLException {
        Set<String> gone = new HashSet<>();
        try (PreparedStatement query = connection.prepareStatement("SELECT id FROM stickers WHERE user_id = ?")) {
            query.setLong(1, userId);
            try (ResultSet row = query.executeQuery()) {
                while (row.next()) {
                    gone.add(row.getString("id"));
                }
            }
        }
        stickers.forEach(sticker -> gone.remove(sticker.getId()));
        try (PreparedStatement delete = connection.prepareStatement("DELETE FROM stickers WHERE id = ?")) {
            for (String id : gone) {
                delete.setString(1, id);
                delete.executeUpdate();
            }
        }
    }

    private void save(Connection connection, long userId, int position, Sticker sticker)
            throws SQLException, GeneralSecurityException {
        String sql = """
                INSERT INTO stickers (id, user_id, position, type, theme, space_id, opacity, display_mode, is_open,
                    window_x, window_y, window_width, window_height, widget_width, widget_height,
                    text_size, font, title, note_text, note_rich, pictures, pinned_pictures, calendar_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (id) DO UPDATE SET
                    position = excluded.position, theme = excluded.theme, space_id = excluded.space_id,
                    calendar_id = excluded.calendar_id,
                    opacity = excluded.opacity, display_mode = excluded.display_mode, is_open = excluded.is_open,
                    window_x = excluded.window_x, window_y = excluded.window_y,
                    window_width = excluded.window_width, window_height = excluded.window_height,
                    widget_width = excluded.widget_width, widget_height = excluded.widget_height,
                    text_size = excluded.text_size, font = excluded.font, title = excluded.title,
                    note_text = excluded.note_text, note_rich = excluded.note_rich,
                    pictures = excluded.pictures, pinned_pictures = excluded.pinned_pictures""";
        try (PreparedStatement write = connection.prepareStatement(sql)) {
            write.setString(1, sticker.getId());
            write.setLong(2, userId);
            write.setInt(3, position);
            write.setString(4, sticker.getType().name());
            write.setString(5, sticker.getTheme());
            write.setString(6, sticker.getSpaceId());
            write.setDouble(7, sticker.getOpacity());
            write.setString(8, sticker.getDisplayMode().name());
            write.setBoolean(9, sticker.isOpen());
            write.setObject(10, sticker.hasWindowPosition() ? sticker.getWindowX() : null);
            write.setObject(11, sticker.hasWindowPosition() ? sticker.getWindowY() : null);
            write.setDouble(12, sticker.getWindowWidth());
            write.setDouble(13, sticker.getWindowHeight());
            write.setDouble(14, sticker.getWidgetWidth());
            write.setDouble(15, sticker.getWidgetHeight());
            write.setString(16, sticker.getTextSize().name());
            write.setString(17, sticker.getFontFamily());
            write.setString(18, crypto.encryptText(sticker.getCustomTitle()));
            write.setString(19, crypto.encryptText(sticker.getNoteText()));
            write.setString(20, crypto.encryptText(sticker.getNoteRich()));
            write.setString(21, String.join("|", sticker.getPictures()));
            write.setString(22, String.join("|", sticker.getPinnedPictures()));
            write.setString(23, sticker.getCalendarId());
            write.executeUpdate();
        }
    }

    private static void saveList(Connection connection, String stickerId, TaskList list) throws SQLException {
        String sql = """
                INSERT INTO task_lists (id, sticker_id, name, full_name) VALUES (?, ?, ?, ?)
                ON CONFLICT (id) DO UPDATE SET sticker_id = excluded.sticker_id, name = excluded.name,
                    full_name = excluded.full_name""";
        try (PreparedStatement write = connection.prepareStatement(sql)) {
            write.setString(1, list.getId());
            write.setString(2, stickerId);
            write.setString(3, list.getName());
            write.setString(4, list.getCalendarName());
            write.executeUpdate();
        }
    }
}
