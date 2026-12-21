package kg.ecla.monday.db;

import kg.ecla.monday.model.CalendarLink;
import kg.ecla.monday.security.Crypto;

import java.security.GeneralSecurityException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/** The calendars Monday reads deadlines from. The link is encrypted: it works without a password. */
class CalendarDao {

    private final Crypto crypto;

    CalendarDao(Crypto crypto) {
        this.crypto = crypto;
    }

    List<CalendarLink> findAll(Connection connection, long userId) throws SQLException, GeneralSecurityException {
        List<CalendarLink> calendars = new ArrayList<>();
        String sql = "SELECT id, name, url, space_id FROM calendars WHERE user_id = ? ORDER BY position";
        try (PreparedStatement query = connection.prepareStatement(sql)) {
            query.setLong(1, userId);
            try (ResultSet row = query.executeQuery()) {
                while (row.next()) {
                    calendars.add(new CalendarLink(row.getString("id"), row.getString("name"),
                            crypto.decryptText(row.getString("url")), row.getString("space_id")));
                }
            }
        }
        return calendars;
    }

    void saveAll(Connection connection, long userId, List<CalendarLink> calendars)
            throws SQLException, GeneralSecurityException {
        String sql = """
                INSERT INTO calendars (id, user_id, space_id, position, name, url) VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT (id) DO UPDATE SET space_id = excluded.space_id, position = excluded.position,
                    name = excluded.name, url = excluded.url""";
        try (PreparedStatement write = connection.prepareStatement(sql)) {
            for (int i = 0; i < calendars.size(); i++) {
                CalendarLink calendar = calendars.get(i);
                write.setString(1, calendar.getId());
                write.setLong(2, userId);
                write.setString(3, calendar.getSpaceId());
                write.setInt(4, i);
                write.setString(5, calendar.getName());
                write.setString(6, crypto.encryptText(calendar.getUrl()));
                write.executeUpdate();
            }
        }
    }

    /** Lists made from a deleted calendar stay; their calendar_id becomes NULL (ON DELETE SET NULL). */
    void deleteMissing(Connection connection, long userId, List<CalendarLink> calendars) throws SQLException {
        DaoHelper.deleteMissing(connection, "calendars", userId, calendars.stream().map(CalendarLink::getId).toList());
    }
}
