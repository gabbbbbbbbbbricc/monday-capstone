package kg.ecla.monday.db;

import kg.ecla.monday.model.AppData;
import kg.ecla.monday.model.ListReport;
import kg.ecla.monday.model.PictureStore;
import kg.ecla.monday.model.Sticker;
import kg.ecla.monday.model.TaskRecord;
import kg.ecla.monday.security.Session;

import java.io.IOException;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Loads and saves everything of the logged-in user. Each DAO class does the SQL of its own
 * tables; this class puts them together in one transaction, so a save happens completely or
 * not at all, even if the computer switches off in the middle.
 */
public class AppStore {

    private final Database database;
    private final Session session;
    private final SettingsDao settings;
    private final HistoryDao history = new HistoryDao();
    private final StickerDao stickers;
    private final SpaceDao spaces = new SpaceDao();
    private final CalendarDao calendars;
    private final PictureDao pictures;
    private final ReportDao reports;

    /** Step 1 of a new password, beside the window: checks and makes the new key. */
    public kg.ecla.monday.security.AuthService.PasswordChange preparePasswordChange(char[] current, char[] fresh, char[] repeated)
            throws kg.ecla.monday.security.AuthService.AuthException, SQLException, GeneralSecurityException {
        return auth().preparePasswordChange(username(), current, fresh, repeated);
    }

    /**
     * Step 2, on the JavaFX thread so no save can come in between: everything is encrypted again.
     * After this the data in memory must not be saved with this store any more: log out.
     */
    public void applyPasswordChange(kg.ecla.monday.security.AuthService.PasswordChange change)
            throws SQLException, GeneralSecurityException {
        auth().applyPasswordChange(change, session.crypto());
    }

    private kg.ecla.monday.security.AuthService auth() {
        return new kg.ecla.monday.security.AuthService(new UserDao(database), java.time.Clock.systemUTC());
    }

    /** The name of the account that is logged in. */
    public String username() {
        return session.user().username();
    }

    public AppStore(Database database, Session session) {
        this.database = database;
        this.session = session;
        settings = new SettingsDao(session.crypto());
        stickers = new StickerDao(session.crypto());
        calendars = new CalendarDao(session.crypto());
        reports = new ReportDao(session.crypto());
        pictures = new PictureDao(database, session.user().id(), session.crypto());
    }

    public PictureStore pictures() {
        return pictures;
    }

    /** Everything that was saved, or the examples for a new account. */
    public AppData load() throws SQLException, GeneralSecurityException {
        long userId = session.user().id();
        try (Connection connection = database.connect()) {
            Map<String, String> saved = settings.findAll(connection, userId);
            if (saved.isEmpty()) {
                return AppData.createSampleData(); // every save writes the settings, so there was none yet
            }
            AppData data = new AppData();
            readSettings(saved, data);
            data.getHistory().addAll(history.findAll(connection, userId));
            data.getSpaces().addAll(spaces.findAll(connection, userId));
            data.getCalendars().addAll(calendars.findAll(connection, userId));
            data.getStickers().addAll(stickers.findAll(connection, userId));
            data.ensureSpaces();
            data.moveOldCalendarLink(); // from the time there was only one calendar
            pictures.loadDrawings(connection, data.getStickers());
            pictures.deleteUnused(connection, data.getStickers());
            data.markSaved();
            return data;
        }
    }

    /** Returns false if it didn't work. The data then stays "unsaved", so it is tried again. */
    public boolean save(AppData data) {
        try (Connection connection = database.connect()) {
            connection.setAutoCommit(false); // closing without commit() undoes everything
            long userId = session.user().id();
            settings.save(connection, userId, writeSettings(data));
            history.replaceAll(connection, userId, data.getHistory());
            // Order matters for the foreign keys: a space before what is in it, and deleting last.
            spaces.saveAll(connection, userId, data.getSpaces());
            calendars.saveAll(connection, userId, data.getCalendars());
            stickers.saveAll(connection, userId, data.getStickers());
            calendars.deleteMissing(connection, userId, data.getCalendars());
            spaces.deleteMissing(connection, userId, data.getSpaces());
            pictures.saveDrawings(connection, data.getStickers());
            connection.commit();
        } catch (SQLException | GeneralSecurityException | IOException e) {
            System.err.println("Could not save: " + e.getMessage());
            return false;
        }
        data.getStickers().forEach(Sticker::markDrawingSaved);
        data.markSaved();
        return true;
    }

    /** The rows of the task table, as they are in the database now. */
    public List<TaskRecord> findTasks() throws SQLException, GeneralSecurityException {
        try (Connection connection = database.connect()) {
            return reports.findTasks(connection, session.user().id());
        }
    }

    /** The report: how many tasks of each list are open, overdue and done. */
    public List<ListReport> countByList() throws SQLException {
        try (Connection connection = database.connect()) {
            return reports.countByList(connection, session.user().id(), LocalDateTime.now());
        }
    }

    /** Saves the latest changes, then copies the whole database into the file. */
    public void backUp(AppData data, Path target) throws Backup.BackupException {
        if (!save(data)) {
            throw new Backup.BackupException("Your latest changes could not be saved, so no backup was made.", null);
        }
        database.backup().saveTo(target);
    }

    /** Replaces everything with the backup. The data in memory is outdated afterwards: log out. */
    public void restore(Path source) throws Backup.BackupException {
        database.backup().restoreFrom(source);
    }

    /** At logout: throws the key away. */
    public void close() {
        session.crypto().forget();
    }

    private static int number(String text, int fallback) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return fallback; // missing (saved by an older version) or damaged
        }
    }

    private static Map<String, String> writeSettings(AppData data) {
        Map<String, String> values = new HashMap<>();
        values.put("lightMode", String.valueOf(data.isLightMode()));
        values.put("twelveHours", String.valueOf(data.isTwelveHours()));
        values.put("noteToolbar", String.valueOf(data.isNoteToolbarShown()));
        values.put("reminderTimes", data.getReminderTimes());
        values.put("reminderSound", String.valueOf(data.isReminderSound()));
        values.put("recentColors", data.getRecentColors());
        values.put("calendarUrl", ""); // calendars have their own table now
        values.put("focusMinutes", String.valueOf(data.getFocusMinutes()));
        values.put("pictureSizes", data.pictureSizesText());
        values.put("taskSort", data.getTaskSort().name());
        values.put("avatar", data.getAvatar());
        values.put("restMinutes", String.valueOf(data.getRestMinutes()));
        values.put("dismissedIds", String.join("\n", data.getDismissedIds()));
        return values;
    }

    private static void readSettings(Map<String, String> values, AppData data) {
        data.setLightMode(Boolean.parseBoolean(values.get("lightMode")));
        data.setTwelveHours(Boolean.parseBoolean(values.get("twelveHours")));
        data.setNoteToolbarShown(!"false".equals(values.get("noteToolbar")));
        data.setReminderTimes(values.getOrDefault("reminderTimes", AppData.ALL_REMINDER_TIMES));
        data.setReminderSound(!"false".equals(values.get("reminderSound")));
        data.setRecentColors(values.getOrDefault("recentColors", ""));
        data.setCalendarUrl(values.getOrDefault("calendarUrl", ""));
        data.setFocusMinutes(number(values.get("focusMinutes"), 25));
        data.readPictureSizes(values.getOrDefault("pictureSizes", ""));
        data.setTaskSort(kg.ecla.monday.model.TaskSort.of(values.get("taskSort")));
        data.setAvatar(values.getOrDefault("avatar", ""));
        data.setRestMinutes(number(values.get("restMinutes"), 5));
        values.getOrDefault("dismissedIds", "").lines().forEach(data.getDismissedIds()::add);
    }
}
